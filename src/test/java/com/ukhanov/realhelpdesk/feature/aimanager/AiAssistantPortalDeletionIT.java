package com.ukhanov.realhelpdesk.feature.aimanager;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.PageRequest;

import com.ukhanov.realhelpdesk.core.ai.secret.AiSecretStore;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.core.security.user.repository.UserRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiAssistantRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiChatMessageRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiReplyDraftRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiSettingsHistoryRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.TicketAiAnalysisRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.UserAiNotificationPreferencesRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AbstractAiAssistantIT;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiIntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Удаление портала по реальному HTTP: ассистент и его данные (анализы, черновики, чат, правила, персональные настройки)
 * каскадно скрываются мягко, ключ удаляется из хранилища, журналы настроек и работы остаются бессрочно.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=test", "email.notify=admin@example.com",
                "email.from=noreply@example.com", "email.domain=example.com"})
@DisplayName("ИИ-ассистент: удаление портала (HTTP)")
class AiAssistantPortalDeletionIT extends AbstractAiAssistantIT {

    private static final String OWNER_EMAIL = "ai-delete-owner@example.com";

    @LocalServerPort
    private int serverPort;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AiSecretStore secretStore;

    @Autowired
    private AiAssistantRepository assistantRepository;

    @Autowired
    private TicketAiAnalysisRepository analysisRepository;

    @Autowired
    private AiReplyDraftRepository draftRepository;

    @Autowired
    private AiChatMessageRepository chatMessageRepository;

    @Autowired
    private AiNotificationRuleRepository ruleRepository;

    @Autowired
    private UserAiNotificationPreferencesRepository preferencesRepository;

    @Autowired
    private AiSettingsHistoryRepository settingsHistoryRepository;

    @Autowired
    private AiActivityLogRepository activityLogRepository;

    private AiIntegrationTestSupport support;
    private String ownerToken;

    @BeforeEach
    void setUp() {
        support = new AiIntegrationTestSupport(serverPort, userRepository);
        support.ensureUser(OWNER_EMAIL, UserRole.ROLE_USER);
        ownerToken = support.token(OWNER_EMAIL);
    }

    @Test
    @DisplayName("Массовое удаление портала: каскадно скрывает данные ИИ, ключ удаляется, журналы остаются")
    void bulkDeletePortal_withAiData_softDeletesAiDataAndKeepsLogs() throws Exception {

        // given
        long portalId = support.createPortal(ownerToken, "Портал удаления " + System.nanoTime());
        long ticketId = support.createTicket(ownerToken, portalId, "Заявка для ИИ");
        support.configureAssistant(ownerToken, portalId, AiIntegrationTestSupport.assistantSettings());
        support.enableAssistant(ownerToken, portalId);
        String ai = "/api/v1/portals/" + portalId + "/ai-assistant";
        assertThat(support.post(ai + "/analyze/tickets/" + ticketId, Map.of(), ownerToken).statusCode())
                .isEqualTo(200);
        assertThat(support.post(ai + "/tickets/" + ticketId + "/reply-drafts", Map.of(), ownerToken).statusCode())
                .isEqualTo(200);
        assertThat(support.post(ai + "/chat", Map.of("message", "Вопрос ассистенту"), ownerToken).statusCode())
                .isEqualTo(200);
        assertThat(support.put(ai + "/notification-rules",
                Map.of("rules", List.of(Map.of("name", "Срочное", "conditionPrompt", "Клиент раздражён",
                        "enabled", true))),
                ownerToken).statusCode()).isEqualTo(200);
        assertThat(support.put(ai + "/notification-preferences",
                Map.of("preferences", List.of(Map.of("event", "AI_ERROR", "inAppEnabled", false,
                        "emailEnabled", false))),
                ownerToken).statusCode()).isEqualTo(200);

        // when
        HttpResponse<String> deleted = support.post("/api/v1/portals/bulk-delete", Map.of("ids", List.of(portalId)),
                ownerToken);

        // then
        assertThat(deleted.statusCode()).as(deleted.body()).isEqualTo(200);
        assertThat(support.body(deleted).get("count").asInt()).isEqualTo(1);
        assertThat(assistantRepository.findByPortalId(portalId)).hasValueSatisfying(assistant -> {
            assertThat(assistant.isDeleted()).isTrue();
            assertThat(assistant.isEnabled()).isFalse();
            assertThat(assistant.isApiKeySet()).isFalse();
        });
        assertThat(secretStore.findApiKey(portalId)).isEmpty();
        assertThat(analysisRepository.findAll()).filteredOn(item -> Long.valueOf(portalId).equals(item.getPortalId()))
                .hasSize(1)
                .allMatch(item -> item.isDeleted());
        assertThat(draftRepository.findAll()).filteredOn(item -> Long.valueOf(portalId).equals(item.getPortalId()))
                .hasSize(1)
                .allMatch(item -> item.isDeleted());
        assertThat(chatMessageRepository.findAll())
                .filteredOn(item -> Long.valueOf(portalId).equals(item.getPortalId()))
                .isNotEmpty()
                .allMatch(item -> item.isDeleted());
        assertThat(ruleRepository.findAll()).filteredOn(item -> Long.valueOf(portalId).equals(item.getPortalId()))
                .hasSize(1)
                .allMatch(item -> item.isDeleted());
        assertThat(preferencesRepository.findAll())
                .filteredOn(item -> Long.valueOf(portalId).equals(item.getPortalId()))
                .isNotEmpty()
                .allMatch(item -> item.isDeleted());
        assertThat(settingsHistoryRepository.findByPortalId(portalId, PageRequest.of(0, 100)).getContent())
                .isNotEmpty();
        assertThat(activityLogRepository.findByPortalId(portalId, PageRequest.of(0, 100)).getContent()).isNotEmpty();
    }
}
