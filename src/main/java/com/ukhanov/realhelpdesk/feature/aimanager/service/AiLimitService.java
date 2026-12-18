package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.ai.metrics.AiMetrics;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Лимиты ИИ-ассистента на портал: дневные запросы к модели, дневные/месячные токены, отдельные лимиты на чат и пакетный
 * анализ. Проверка идёт до вызова провайдера; при превышении генерация отменяется, пишется журнал и уведомляются
 * пользователи портала, вызывающему возвращается 403.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiLimitService {

    private static final Set<AiActivityOperation> MODEL_OPERATIONS = EnumSet.of(AiActivityOperation.ANALYSIS,
            AiActivityOperation.BATCH_ANALYSIS, AiActivityOperation.REPLY_GENERATED, AiActivityOperation.CHAT,
            AiActivityOperation.NOTIFICATION);

    private final AiActivityLogRepository activityLogRepository;
    private final AiActivityLogService activityLogService;
    private final AiNotificationHelper notificationHelper;
    private final AiMetrics metrics;

    public void checkBeforeCall(AiAssistantModel assistant, AiActivityOperation operation, Long actorId)
            throws AiAssistantException {
        Instant now = Instant.now();
        Instant startOfDay = startOfDay(now);
        Instant startOfMonth = startOfMonth(now);
        Long portalId = assistant.getPortalId();

        long dailyRequests = activityLogRepository.countByPortalIdAndOperationsSince(portalId, startOfDay,
                MODEL_OPERATIONS);
        if (dailyRequests >= assistant.getDailyRequests()) {
            reject(assistant, operation, actorId, "исчерпан дневной лимит запросов");
        }
        if (operation == AiActivityOperation.CHAT && activityLogRepository
                .countByPortalIdAndOperationSince(portalId, startOfDay, AiActivityOperation.CHAT) >= assistant
                        .getChatDailyRequests()) {
            reject(assistant, operation, actorId, "исчерпан дневной лимит запросов чата");
        }
        if (operation == AiActivityOperation.BATCH_ANALYSIS && activityLogRepository
                .countByPortalIdAndOperationSince(portalId, startOfDay, AiActivityOperation.BATCH_ANALYSIS) >= assistant
                        .getBatchDailyRequests()) {
            reject(assistant, operation, actorId, "исчерпан дневной лимит пакетного анализа");
        }
        if (activityLogRepository.sumTokensSince(portalId, startOfDay) >= assistant.getDailyTokens()) {
            reject(assistant, operation, actorId, "исчерпан дневной лимит токенов");
        }
        if (activityLogRepository.sumTokensSince(portalId, startOfMonth) >= assistant.getMonthlyTokens()) {
            reject(assistant, operation, actorId, "исчерпан месячный лимит токенов");
        }
    }

    private void reject(AiAssistantModel assistant, AiActivityOperation operation, Long actorId, String reason)
            throws AiAssistantException {
        String message = "Превышен лимит ИИ-ассистента: " + reason;
        metrics.limitExceeded(operation);
        activityLogService.record(AiActivityRecordCommand.limitExceeded(assistant.getId(), assistant.getPortalId(),
                actorId, message));
        notificationHelper.publish(assistant, NotificationEvent.AI_LIMIT_REACHED, actorId, null, message);
        logger.warn("ИИ-ассистент портала {}: {}", assistant.getPortalId(), message);
        throw AiAssistantException.forbidden(message);
    }

    private Instant startOfDay(Instant now) {
        return now.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant startOfMonth(Instant now) {
        return now.atZone(ZoneOffset.UTC).withDayOfMonth(1).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
