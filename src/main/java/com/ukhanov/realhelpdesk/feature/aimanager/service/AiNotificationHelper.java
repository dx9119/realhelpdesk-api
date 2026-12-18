package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.util.HashSet;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.ukhanov.realhelpdesk.core.ai.metrics.AiMetrics;
import com.ukhanov.realhelpdesk.core.exception.SafeSideEffectExecutor;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.portal.model.PortalModel;
import com.ukhanov.realhelpdesk.domain.portal.service.PortalDomainService;
import com.ukhanov.realhelpdesk.feature.notificationmanager.service.NotificationPublisher;
import com.ukhanov.realhelpdesk.feature.notificationmanager.service.PublishNotificationCommand;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Публикация in-app оповещений ИИ-ассистента получателям портала (владелец + доверенные). Провал загрузки портала не
 * роняет основную операцию: уведомление — best-effort, ошибка только логируется.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AiNotificationHelper {

    private final PortalDomainService portalDomainService;
    private final NotificationPublisher notificationPublisher;
    private final AiMetrics metrics;

    public void publish(AiAssistantModel assistant, NotificationEvent event, Long actorId, Long ticketId,
            String title) {
        PortalModel portal = SafeSideEffectExecutor.callSafely(
                () -> portalDomainService.getPortalById(assistant.getPortalId()), e -> {
                    logger.warn("Не удалось загрузить портал {} для оповещения ИИ {}: {}", assistant.getPortalId(),
                            event, e.getMessage());
                    return null;
                });
        if (portal == null) {
            return;
        }
        notificationPublisher.publishToUsers(new PublishNotificationCommand(recipients(portal), event, actorId,
                ticketId, portal.getId(), title));
        metrics.notificationTriggered(event);
    }

    private Set<Long> recipients(PortalModel portal) {
        Set<Long> recipients = new HashSet<>();
        if (portal.getOwner() != null && portal.getOwner().getId() != null) {
            recipients.add(portal.getOwner().getId());
        }
        if (portal.getAllowedUserIds() != null) {
            recipients.addAll(portal.getAllowedUserIds());
        }
        return recipients;
    }
}
