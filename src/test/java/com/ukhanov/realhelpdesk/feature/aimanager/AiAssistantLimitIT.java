package com.ukhanov.realhelpdesk.feature.aimanager;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.PageRequest;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.core.security.user.repository.UserRepository;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;
import com.ukhanov.realhelpdesk.domain.notification.repository.NotificationRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AbstractAiAssistantIT;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiIntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Лимиты ИИ-ассистента по реальному HTTP: второй вызов модели сверх дневного лимита возвращает 403, пишет запись
 * LIMIT_REACHED/CANCELLED в журнал, оповещает владельца и не блокирует обычные операции заявки.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=test", "email.notify=admin@example.com",
                "email.from=noreply@example.com", "email.domain=example.com"})
@DisplayName("ИИ-ассистент: лимиты (HTTP)")
class AiAssistantLimitIT extends AbstractAiAssistantIT {

    private static final String OWNER_EMAIL = "ai-limit-owner@example.com";
    private static final String TRUSTED_EMAIL = "ai-limit-trusted@example.com";

    @LocalServerPort
    private int serverPort;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AiActivityLogRepository activityLogRepository;

    private AiIntegrationTestSupport support;
    private long portalId;
    private long ticketId;
    private String ownerToken;
    private String trustedToken;

    @BeforeEach
    void setUp() throws Exception {
        support = new AiIntegrationTestSupport(serverPort, userRepository);
        support.ensureUser(OWNER_EMAIL, UserRole.ROLE_USER);
        UserModel trusted = support.ensureUser(TRUSTED_EMAIL, UserRole.ROLE_USER);
        ownerToken = support.token(OWNER_EMAIL);
        trustedToken = support.token(TRUSTED_EMAIL);
        portalId = support.createPortal(ownerToken, "Портал лимита " + System.nanoTime());
        support.addPortalUsers(ownerToken, portalId, Set.of(trusted.getId()));
        ticketId = support.createTicket(ownerToken, portalId, "Заявка для анализа");
        Map<String, Object> settings = AiIntegrationTestSupport.assistantSettings();
        settings.put("dailyRequests", 1);
        support.configureAssistant(ownerToken, portalId, settings);
        support.enableAssistant(ownerToken, portalId);
    }

    @Test
    @DisplayName("Второй анализ сверх дневного лимита → 403, журнал LIMIT_REACHED и оповещение AI_LIMIT_REACHED")
    void analyze_secondCallExceedsLimit_returnsForbiddenAndRecordsLimit() throws Exception {

        // given
        String analyzePath = "/api/v1/portals/" + portalId + "/ai-assistant/analyze/tickets/" + ticketId;
        HttpResponse<String> first = support.post(analyzePath, Map.of(), trustedToken);
        assertThat(first.statusCode()).as("первый анализ: %s", first.body()).isEqualTo(200);

        // when
        HttpResponse<String> second = support.post(analyzePath, Map.of(), trustedToken);

        // then
        assertThat(second.statusCode()).isEqualTo(403);
        assertThat(activityLogRepository.findByPortalId(portalId, PageRequest.of(0, 100)).getContent())
                .anyMatch(log -> log.getOperation() == AiActivityOperation.LIMIT_REACHED
                        && log.getStatus() == AiActivityStatus.CANCELLED);
        Long ownerId = userRepository.findByEmailIgnoreCase(OWNER_EMAIL).orElseThrow().getId();
        assertThat(notificationRepository.findAll())
                .anyMatch(notification -> notification.getEvent() == NotificationEvent.AI_LIMIT_REACHED
                        && Long.valueOf(portalId).equals(notification.getPortalId())
                        && ownerId.equals(notification.getRecipientId()));
    }

    @Test
    @DisplayName("После исчерпания лимита обычное сообщение в заявке создаётся → 201")
    void createMessage_afterLimitExceeded_stillWorks() throws Exception {

        // given
        String analyzePath = "/api/v1/portals/" + portalId + "/ai-assistant/analyze/tickets/" + ticketId;
        assertThat(support.post(analyzePath, Map.of(), trustedToken).statusCode()).isEqualTo(200);
        assertThat(support.post(analyzePath, Map.of(), trustedToken).statusCode()).isEqualTo(403);

        // when
        HttpResponse<String> message = support.post(
                "/api/v1/portals/" + portalId + "/tickets/" + ticketId + "/messages",
                Map.of("messageText", "Обычный ответ пользователя"), ownerToken);

        // then
        assertThat(message.statusCode()).as(message.body()).isEqualTo(201);
    }
}
