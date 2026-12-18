package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.ticketmanager.exception.TicketException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Оповещения ИИ-ассистента по условиям правил: активные правила портала проверяются моделью по данным заявки, и при
 * ответе TRIGGERED пользователи портала получают оповещение {@code AI_CONDITION_TRIGGERED}. Каждая проверка фиксируется
 * в журнале взаимодействий; ошибка провайдера не отменяет остальные правила.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiConditionNotificationService {

    private static final String NOT_TRIGGERED_MARKER = "NOT_TRIGGERED";
    private static final String TRIGGERED_MARKER = "TRIGGERED";

    private final AiAssistantDomainService assistantDomainService;
    private final AiNotificationRuleRepository ruleRepository;
    private final AiLimitService limitService;
    private final AiProviderClient providerClient;
    private final AiPromptBuilder promptBuilder;
    private final KnowledgeBaseContextService knowledgeBaseContextService;
    private final MessageDomainService messageDomainService;
    private final TicketDomainService ticketDomainService;
    private final AiActivityLogService activityLogService;
    private final AiNotificationHelper notificationHelper;

    public void evaluate(Long portalId, Long ticketId, Long actorId) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.findActiveByPortalId(portalId).orElse(null);
        if (assistant == null || !assistant.isEnabled()) {
            return;
        }
        List<AiNotificationRuleModel> rules = ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(portalId)
                .stream()
                .filter(AiNotificationRuleModel::isEnabled)
                .toList();
        if (rules.isEmpty()) {
            return;
        }
        TicketModel ticket = loadTicket(portalId, ticketId);
        if (ticket == null) {
            return;
        }
        for (AiNotificationRuleModel rule : rules) {
            limitService.checkBeforeCall(assistant, AiActivityOperation.NOTIFICATION, actorId);
            evaluateRule(assistant, ticket, rule, actorId);
        }
    }

    private void evaluateRule(AiAssistantModel assistant, TicketModel ticket, AiNotificationRuleModel rule,
            Long actorId) throws AiAssistantException {
        List<MessageModel> messages = messageDomainService.getMessagesByTicketId(ticket.getId());
        List<KnowledgeBaseContextEntry> articles = knowledgeBaseContextService.findContext(assistant.getPortalId(),
                ticket.getTitle() + " " + ticket.getBody(),
                assistant.getKnowledgeScope() == AiKnowledgeScope.PORTAL_AND_GLOBAL, assistant.getMaxArticles(),
                assistant.getMaxKnowledgeChars());
        String systemPrompt = promptBuilder.buildSystemPrompt(assistant);
        String userPrompt = promptBuilder.buildNotificationPrompt(assistant, ticket, messages, articles,
                rule.getConditionPrompt());
        AiProviderClient.AiCallResult result;
        try {
            result = providerClient.call(assistant, systemPrompt, userPrompt, AiActivityOperation.NOTIFICATION,
                    ticket.getId());
        } catch (AiAssistantException e) {
            recordFailure(assistant, actorId, ticket.getId(), userPrompt, e.getMessage());
            notificationHelper.publish(assistant, NotificationEvent.AI_ERROR, actorId, ticket.getId(),
                    "Ошибка ИИ-ассистента при проверке условия «" + rule.getName() + "»");
            throw e;
        }
        Long activityLogId = activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(AiActivityOperation.NOTIFICATION)
                .status(AiActivityStatus.SUCCESS)
                .ticketId(ticket.getId())
                .model(assistant.getModel())
                .prompt(userPrompt)
                .response(result.content())
                .promptTokens(result.promptTokens())
                .completionTokens(result.completionTokens())
                .totalTokens(result.totalTokens())
                .durationMs(result.durationMs())
                .build()).getId();
        logger.debug("Правило «{}» портала {} проверено по заявке {} (журнал {})", rule.getName(),
                assistant.getPortalId(), ticket.getId(), activityLogId);
        if (isTriggered(result.content())) {
            notificationHelper.publish(assistant, NotificationEvent.AI_CONDITION_TRIGGERED, actorId, ticket.getId(),
                    "Условие «" + rule.getName() + "» сработало для заявки #" + ticket.getId());
        }
    }

    private boolean isTriggered(String content) {
        if (content == null) {
            return false;
        }
        String normalized = content.toUpperCase(Locale.ROOT);
        if (normalized.contains(NOT_TRIGGERED_MARKER)) {
            return false;
        }
        return normalized.contains(TRIGGERED_MARKER);
    }

    private void recordFailure(AiAssistantModel assistant, Long actorId, Long ticketId, String prompt,
            String errorMessage) {
        activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(AiActivityOperation.NOTIFICATION)
                .status(AiActivityStatus.FAILED)
                .ticketId(ticketId)
                .model(assistant.getModel())
                .prompt(prompt)
                .errorMessage(errorMessage)
                .build());
    }

    private TicketModel loadTicket(Long portalId, Long ticketId) {
        try {
            TicketModel ticket = ticketDomainService.findTicketById(ticketId);
            if (ticket.getPortal() == null || !portalId.equals(ticket.getPortal().getId())) {
                return null;
            }
            return ticket;
        } catch (TicketException e) {
            return null;
        }
    }
}
