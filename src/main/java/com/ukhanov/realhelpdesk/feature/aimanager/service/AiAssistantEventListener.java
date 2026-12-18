package com.ukhanov.realhelpdesk.feature.aimanager.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.ukhanov.realhelpdesk.core.ai.config.AiConfig;
import com.ukhanov.realhelpdesk.core.exception.SafeSideEffectExecutor;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;
import com.ukhanov.realhelpdesk.domain.ticket.event.MessageCreatedEvent;
import com.ukhanov.realhelpdesk.domain.ticket.event.TicketCreatedEvent;
import com.ukhanov.realhelpdesk.domain.ticket.event.TicketUpdatedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Фоновые реакции ИИ-ассистента на доменные события заявок. Обработка идёт после коммита транзакции и в отдельном пуле
 * потоков; сообщения самого ассистента игнорируются, чтобы не запускать цикл автоответа. Любая ошибка только логируется
 * — основная операция с заявкой уже завершена.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AiAssistantEventListener {

    private final AiAssistantDomainService assistantDomainService;
    private final AiAnalysisService analysisService;
    private final AiConditionNotificationService conditionNotificationService;

    @Async(AiConfig.AI_TASK_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketCreated(TicketCreatedEvent event) {
        handle(event.portalId(), event.ticketId(), event.authorId(), true, true);
    }

    @Async(AiConfig.AI_TASK_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMessageCreated(MessageCreatedEvent event) {
        if (event.senderType() == MessageSenderType.AI) {
            return;
        }
        handle(event.portalId(), event.ticketId(), event.authorId(), false, true);
    }

    @Async(AiConfig.AI_TASK_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketUpdated(TicketUpdatedEvent event) {
        handle(event.portalId(), event.ticketId(), event.actorId(), false, false);
    }

    private void handle(Long portalId, Long ticketId, Long actorId, boolean created, boolean allowAutoAnalysis) {
        SafeSideEffectExecutor.runSafely(() -> {
            AiAssistantModel assistant = assistantDomainService.findActiveByPortalId(portalId).orElse(null);
            if (assistant == null || !assistant.isEnabled()) {
                return null;
            }
            boolean autoAnalyze = allowAutoAnalysis
                    && (created ? assistant.isAutoAnalyzeOnCreate() : assistant.isAutoAnalyzeOnMessage());
            if (autoAnalyze) {
                runAnalysis(portalId, ticketId, actorId);
            }
            conditionNotificationService.evaluate(portalId, ticketId, actorId);
            return null;
        }, e -> logger.warn("Фоновая обработка ИИ-ассистента портала {} по заявке {} не выполнена: {}", portalId,
                ticketId, e.getMessage()));
    }

    private void runAnalysis(Long portalId, Long ticketId, Long actorId) {
        SafeSideEffectExecutor.runSafely(() -> {
            analysisService.analyzeTicket(portalId, ticketId, actorId);
            return null;
        }, e -> logger.warn("Автоанализ ИИ-ассистента портала {} по заявке {} не выполнен: {}", portalId, ticketId,
                e.getMessage()));
    }
}
