package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatMessageModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatRole;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiChatMessageRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatMessageResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.ticketmanager.exception.TicketException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Чат с ИИ-ассистентом двух уровней: портал и заявка. История хранится в БД; вопрос пользователя и ответ модели
 * фиксируются в журнале работы. Чат заявки дополнительно получает сообщения заявки и базу знаний портала.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiChatService {

    private final AiAssistantDomainService assistantDomainService;
    private final AiChatMessageRepository chatMessageRepository;
    private final AiLimitService limitService;
    private final AiProviderClient providerClient;
    private final AiPromptBuilder promptBuilder;
    private final KnowledgeBaseContextService knowledgeBaseContextService;
    private final MessageDomainService messageDomainService;
    private final TicketDomainService ticketDomainService;
    private final AiActivityLogService activityLogService;
    private final AiNotificationHelper notificationHelper;

    public AiChatResponse chat(Long portalId, AiChatRequest request, Long actorId) throws AiAssistantException {
        Objects.requireNonNull(request, "AiChatRequest не должен быть null");
        AiAssistantModel assistant = requireChatAssistant(portalId);
        limitService.checkBeforeCall(assistant, AiActivityOperation.CHAT, actorId);
        List<AiChatMessageModel> history = chatMessageRepository
                .findByPortalIdAndTicketIdIsNullAndIsDeletedFalseOrderByCreatedAtAsc(portalId);
        return exchange(assistant, new ChatExchange(null, null, history, request.message(), actorId));
    }

    public AiChatResponse chatTicket(Long portalId, Long ticketId, AiChatRequest request, Long actorId)
            throws AiAssistantException {
        Objects.requireNonNull(request, "AiChatRequest не должен быть null");
        Objects.requireNonNull(ticketId, "ticketId не должен быть null");
        AiAssistantModel assistant = requireChatAssistant(portalId);
        TicketModel ticket = loadTicket(portalId, ticketId);
        limitService.checkBeforeCall(assistant, AiActivityOperation.CHAT, actorId);
        List<AiChatMessageModel> history = chatMessageRepository
                .findByTicketIdAndIsDeletedFalseOrderByCreatedAtAsc(ticketId);
        List<MessageModel> messages = messageDomainService.getMessagesByTicketId(ticketId);
        return exchange(assistant, new ChatExchange(ticket, messages, history, request.message(), actorId));
    }

    public List<AiChatMessageResponse> getHistory(Long portalId, Long ticketId) {
        List<AiChatMessageModel> messages = ticketId == null
                ? chatMessageRepository.findByPortalIdAndTicketIdIsNullAndIsDeletedFalseOrderByCreatedAtAsc(portalId)
                : chatMessageRepository.findByTicketIdAndIsDeletedFalseOrderByCreatedAtAsc(ticketId);
        return messages.stream().map(this::toResponse).toList();
    }

    private AiChatResponse exchange(AiAssistantModel assistant, ChatExchange exchange) throws AiAssistantException {
        Long ticketId = exchange.ticket() == null ? null : exchange.ticket().getId();
        Long actorId = exchange.actorId();
        AiChatMessageModel savedUser = saveMessage(assistant,
                new ChatMessageDraft(ticketId, AiChatRole.USER, exchange.question(), actorId, null));
        String userPrompt = buildPrompt(assistant, exchange);
        AiProviderClient.AiCallResult result = callModel(assistant, ticketId, actorId, userPrompt);
        Long activityLogId = recordSuccess(assistant, ticketId, actorId, userPrompt, result);
        AiChatMessageModel savedAssistant = saveMessage(assistant,
                new ChatMessageDraft(ticketId, AiChatRole.ASSISTANT, result.content(), null, activityLogId));
        logger.debug("Чат портала {}: вопрос {} и ответ {} сохранены", assistant.getPortalId(), savedUser.getId(),
                savedAssistant.getId());
        return new AiChatResponse(savedUser.getId(), savedAssistant.getId(), result.content(), Instant.now());
    }

    private String buildPrompt(AiAssistantModel assistant, ChatExchange exchange) {
        List<KnowledgeBaseContextEntry> articles = knowledgeBaseContextService.findContext(assistant.getPortalId(),
                exchange.question(), assistant.getKnowledgeScope() == AiKnowledgeScope.PORTAL_AND_GLOBAL,
                assistant.getMaxArticles(), assistant.getMaxKnowledgeChars());
        AiPromptBuilder.ChatTurn turn = new AiPromptBuilder.ChatTurn(exchange.history(), exchange.question());
        return promptBuilder.buildChatPrompt(assistant, exchange.ticket(), exchange.ticketMessages(), articles, turn);
    }

    private AiProviderClient.AiCallResult callModel(AiAssistantModel assistant, Long ticketId, Long actorId,
            String userPrompt) throws AiAssistantException {
        try {
            return providerClient.call(assistant, promptBuilder.buildSystemPrompt(assistant), userPrompt,
                    AiActivityOperation.CHAT, ticketId);
        } catch (AiAssistantException e) {
            recordFailure(assistant, ticketId, actorId, userPrompt, e.getMessage());
            notificationHelper.publish(assistant, NotificationEvent.AI_ERROR, actorId, ticketId,
                    "Ошибка ИИ-ассистента в чате");
            throw e;
        }
    }

    private Long recordSuccess(AiAssistantModel assistant, Long ticketId, Long actorId, String userPrompt,
            AiProviderClient.AiCallResult result) {
        return activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(AiActivityOperation.CHAT)
                .status(AiActivityStatus.SUCCESS)
                .ticketId(ticketId)
                .model(assistant.getModel())
                .prompt(userPrompt)
                .response(result.content())
                .promptTokens(result.promptTokens())
                .completionTokens(result.completionTokens())
                .totalTokens(result.totalTokens())
                .durationMs(result.durationMs())
                .build()).getId();
    }

    private void recordFailure(AiAssistantModel assistant, Long ticketId, Long actorId, String userPrompt,
            String errorMessage) {
        activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(AiActivityOperation.CHAT)
                .status(AiActivityStatus.FAILED)
                .ticketId(ticketId)
                .model(assistant.getModel())
                .prompt(userPrompt)
                .errorMessage(errorMessage)
                .build());
    }

    private AiChatMessageModel saveMessage(AiAssistantModel assistant, ChatMessageDraft draft) {
        AiChatMessageModel message = new AiChatMessageModel();
        message.setAssistantId(assistant.getId());
        message.setPortalId(assistant.getPortalId());
        message.setTicketId(draft.ticketId());
        message.setRole(draft.role());
        message.setAuthorUserId(draft.authorUserId());
        message.setContent(draft.content());
        message.setActivityLogId(draft.activityLogId());
        return chatMessageRepository.save(message);
    }

    private AiAssistantModel requireChatAssistant(Long portalId) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.getByPortalId(portalId);
        if (!assistant.isEnabled()) {
            throw AiAssistantException.badRequest("ИИ-ассистент портала выключен");
        }
        if (!assistant.isAllowChat()) {
            throw AiAssistantException.badRequest("Чат с ИИ-ассистентом отключён в настройках портала");
        }
        return assistant;
    }

    private TicketModel loadTicket(Long portalId, Long ticketId) throws AiAssistantException {
        try {
            TicketModel ticket = ticketDomainService.findTicketById(ticketId);
            if (ticket.getPortal() == null || !portalId.equals(ticket.getPortal().getId())) {
                throw AiAssistantException.notFound("Заявка " + ticketId + " не найдена в портале " + portalId);
            }
            return ticket;
        } catch (TicketException e) {
            throw AiAssistantException.notFound("Заявка " + ticketId + " не найдена");
        }
    }

    private AiChatMessageResponse toResponse(AiChatMessageModel model) {
        return new AiChatMessageResponse(model.getId(), model.getTicketId(), model.getRole(), model.getAuthorUserId(),
                model.getContent(), model.getActivityLogId(), model.getCreatedAt());
    }

    private record ChatExchange(TicketModel ticket, List<MessageModel> ticketMessages,
            List<AiChatMessageModel> history, String question, Long actorId) {
    }

    private record ChatMessageDraft(Long ticketId, AiChatRole role, String content, Long authorUserId,
            Long activityLogId) {
    }
}
