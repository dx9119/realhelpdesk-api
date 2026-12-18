package com.ukhanov.realhelpdesk.feature.aimanager;

import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.PageRequest;

import com.ukhanov.realhelpdesk.core.ai.secret.AiSecretStore;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.core.security.user.repository.UserRepository;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiSettingsHistoryRepository;
import com.ukhanov.realhelpdesk.domain.notification.repository.NotificationRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AbstractAiAssistantIT;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiIntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Передача владения порталом по реальному HTTP: API-ключ ИИ-ассистента очищается из хранилища, в настройках остаётся
 * только флаг {@code apiKeySet=false}, пишутся история настроек и журнал, новый владелец получает
 * {@code AI_KEY_CLEARED}, остальные настройки передаются, прежний владелец теряет управление ассистентом.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=test", "email.notify=admin@example.com",
                "email.from=noreply@example.com", "email.domain=example.com"})
@DisplayName("ИИ-ассистент: передача владения порталом (HTTP)")
class AiAssistantOwnerTransferIT extends AbstractAiAssistantIT {

    private static final String OLD_OWNER_EMAIL = "ai-transfer-old@example.com";
    private static final String NEW_OWNER_EMAIL = "ai-transfer-new@example.com";

    @LocalServerPort
    private int serverPort;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AiSecretStore secretStore;

    @Autowired
    private AiSettingsHistoryRepository settingsHistoryRepository;

    @Autowired
    private AiActivityLogRepository activityLogRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private AiIntegrationTestSupport support;
    private String oldOwnerToken;
    private String newOwnerToken;
    private UserModel newOwner;

    @BeforeEach
    void setUp() {
        support = new AiIntegrationTestSupport(serverPort, userRepository);
        support.ensureUser(OLD_OWNER_EMAIL, UserRole.ROLE_USER);
        newOwner = support.ensureUser(NEW_OWNER_EMAIL, UserRole.ROLE_USER);
        oldOwnerToken = support.token(OLD_OWNER_EMAIL);
        newOwnerToken = support.token(NEW_OWNER_EMAIL);
    }

    @Test
    @DisplayName("Подтверждение передачи: ключ очищен, apiKeySet=false, история, журнал и AI_KEY_CLEARED")
    void confirmTransfer_withApiKey_clearsKeyAndNotifiesNewOwner() throws Exception {

        // given
        long portalId = support.createPortal(oldOwnerToken, "Портал передачи " + System.nanoTime());
        support.configureAssistant(oldOwnerToken, portalId, AiIntegrationTestSupport.assistantSettings());
        HttpResponse<String> before = support.get(assistantPath(portalId), oldOwnerToken);
        assertThat(before.statusCode()).isEqualTo(200);
        assertThat(support.body(before).get("apiKeySet").asBoolean()).isTrue();
        assertThat(secretStore.findApiKey(portalId)).isPresent();
        HttpResponse<String> initiate = support.post("/api/v1/portals/" + portalId + "/owner-transfer",
                Map.of("email", NEW_OWNER_EMAIL, "reason", "Передача владения", "keepOldOwnerAsMember", false),
                oldOwnerToken);
        assertThat(initiate.statusCode()).as(initiate.body()).isEqualTo(201);

        // when
        HttpResponse<String> confirm = support.post("/api/v1/portals/" + portalId + "/owner-transfer/confirm",
                Map.of("reason", "Принимаю"), newOwnerToken);

        // then
        assertThat(confirm.statusCode()).as(confirm.body()).isEqualTo(200);
        assertThat(secretStore.findApiKey(portalId)).isEmpty();
        HttpResponse<String> after = support.get(assistantPath(portalId), newOwnerToken);
        assertThat(after.statusCode()).as(after.body()).isEqualTo(200);
        assertThat(support.body(after).get("apiKeySet").asBoolean()).isFalse();
        assertThat(support.body(after).get("displayName").asString()).isEqualTo("Ассистент портала");
        assertThat(settingsHistoryRepository.findByPortalId(portalId, PageRequest.of(0, 100)).getContent())
                .anyMatch(history -> "apiKey".equals(history.getFieldName()) && "***".equals(history.getOldValue())
                        && history.getNewValue() == null);
        assertThat(activityLogRepository.findByPortalId(portalId, PageRequest.of(0, 100)).getContent())
                .anyMatch(log -> log.getOperation() == AiActivityOperation.KEY_CLEARED);
        assertThat(notificationRepository.findAll())
                .anyMatch(notification -> notification.getEvent() == NotificationEvent.AI_KEY_CLEARED
                        && Long.valueOf(portalId).equals(notification.getPortalId())
                        && newOwner.getId().equals(notification.getRecipientId()));
        assertThat(support.get(assistantPath(portalId), oldOwnerToken).statusCode()).isEqualTo(403);
    }

    private String assistantPath(long portalId) {
        return "/api/v1/portals/" + portalId + "/ai-assistant";
    }
}
