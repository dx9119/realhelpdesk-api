package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.exception.SafeSideEffectExecutor;
import com.ukhanov.realhelpdesk.core.mail.model.EmailTemplateId;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.mail.service.EmailDeliveryService;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageCriteria;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiReplyDraftRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftUpdateRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapper;
import com.ukhanov.realhelpdesk.feature.notificationmanager.service.NotificationPublisher;
import com.ukhanov.realhelpdesk.feature.notificationmanager.service.PublishNotificationCommand;
import com.ukhanov.realhelpdesk.feature.ticketmanager.exception.TicketException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Черновики ответов ИИ-ассистента: генерация варианта ответа, редактирование, подтверждение и отправка. В режиме
 * {@code AUTO_SEND} ответ публикуется сразу как AI-сообщение; в {@code DRAFT_ONLY} ждёт подтверждения. Новый черновик
 * по заявке заменяет прежние активные варианты (один вариант ответа).
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiReplyDraftService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "id");
    private static final List<AiDraftStatus> ACTIVE_STATUSES = List.of(AiDraftStatus.DRAFT, AiDraftStatus.EDITED);

    private final AiAssistantDomainService assistantDomainService;
    private final AiReplyDraftRepository draftRepository;
    private final AiLimitService limitService;
    private final AiProviderClient providerClient;
    private final AiPromptBuilder promptBuilder;
    private final KnowledgeBaseContextService knowledgeBaseContextService;
    private final MessageDomainService messageDomainService;
    private final TicketDomainService ticketDomainService;
    private final AiActivityLogService activityLogService;
    private final AiNotificationHelper notificationHelper;
    private final NotificationPublisher notificationPublisher;
    private final EmailDeliveryService emailDeliveryService;
    private final AiAssistantMapper mapper;
    private final PaginationAdapter paginationAdapter;

    public AiReplyDraftResponse generateDraft(Long portalId, Long ticketId, Long actorId)
            throws AiAssistantException {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        Objects.requireNonNull(ticketId, "ticketId не должен быть null");
        AiAssistantModel assistant = requireEnabledAssistant(portalId);
        TicketModel ticket = loadTicket(portalId, ticketId);
        limitService.checkBeforeCall(assistant, AiActivityOperation.REPLY_GENERATED, actorId);
        String userPrompt = buildReplyPrompt(assistant, ticket, ticketId);
        AiProviderClient.AiCallResult result = callReplyModel(assistant, ticketId, actorId, userPrompt);
        Long activityLogId = recordReplySuccess(assistant, ticketId, actorId, userPrompt, result);
        AiReplyDraftModel saved = createDraft(assistant, portalId, ticketId, actorId, result.content());
        return finishDraft(assistant, ticket, saved, actorId, activityLogId);
    }

    @Transactional(readOnly = true)
    public PageResponse<AiReplyDraftResponse> getDrafts(Long portalId, Long ticketId, AiDraftStatus status,
            PageCriteria criteria) {
        PageRequest pageRequest = paginationAdapter.buildPageRequest(criteria.page(), criteria.size(),
                criteria.sortBy(), criteria.order(), SORTABLE_FIELDS);
        Page<AiReplyDraftModel> result;
        if (ticketId != null) {
            result = draftRepository.findByPortalIdAndTicketIdAndIsDeletedFalse(portalId, ticketId, pageRequest);
        } else if (status != null) {
            result = draftRepository.findByPortalIdAndStatusAndIsDeletedFalse(portalId, status, pageRequest);
        } else {
            result = draftRepository.findByPortalIdAndIsDeletedFalse(portalId, pageRequest);
        }
        Page<AiReplyDraftResponse> mapped = result.map(mapper::toDraftResponse);
        return paginationAdapter.mapToResponse(mapped, criteria.sortBy(), criteria.order());
    }

    @Transactional
    public AiReplyDraftResponse updateDraft(Long portalId, Long draftId, AiReplyDraftUpdateRequest request,
            Long actorId) throws AiAssistantException {
        Objects.requireNonNull(request, "AiReplyDraftUpdateRequest не должен быть null");
        AiReplyDraftModel draft = loadDraft(portalId, draftId);
        requireActive(draft);
        draft.setEditedText(request.text());
        draft.setEditedBy(actorId);
        draft.setStatus(AiDraftStatus.EDITED);
        draft.setUpdatedAt(Instant.now());
        return mapper.toDraftResponse(draftRepository.save(draft));
    }

    public AiReplyDraftResponse sendDraft(Long portalId, Long draftId, Long actorId) throws AiAssistantException {
        AiReplyDraftModel draft = loadDraft(portalId, draftId);
        requireActive(draft);
        AiAssistantModel assistant = assistantDomainService.getByPortalId(portalId);
        TicketModel ticket = loadTicket(portalId, draft.getTicketId());
        return mapper.toDraftResponse(sendInternal(assistant, ticket, draft, actorId));
    }

    private String buildReplyPrompt(AiAssistantModel assistant, TicketModel ticket, Long ticketId) {
        List<MessageModel> messages = messageDomainService.getMessagesByTicketId(ticketId);
        List<KnowledgeBaseContextEntry> articles = knowledgeBaseContextService.findContext(assistant.getPortalId(),
                ticket.getTitle() + " " + ticket.getBody(),
                assistant.getKnowledgeScope() == AiKnowledgeScope.PORTAL_AND_GLOBAL, assistant.getMaxArticles(),
                assistant.getMaxKnowledgeChars());
        return promptBuilder.buildReplyPrompt(assistant, ticket, messages, articles);
    }

    private AiProviderClient.AiCallResult callReplyModel(AiAssistantModel assistant, Long ticketId, Long actorId,
            String userPrompt) throws AiAssistantException {
        try {
            return providerClient.call(assistant, promptBuilder.buildSystemPrompt(assistant), userPrompt,
                    AiActivityOperation.REPLY_GENERATED, ticketId);
        } catch (AiAssistantException e) {
            activityLogService.record(AiActivityRecordCommand.builder()
                    .assistantId(assistant.getId())
                    .portalId(assistant.getPortalId())
                    .actorId(actorId)
                    .operation(AiActivityOperation.REPLY_GENERATED)
                    .status(AiActivityStatus.FAILED)
                    .ticketId(ticketId)
                    .model(assistant.getModel())
                    .prompt(userPrompt)
                    .errorMessage(e.getMessage())
                    .build());
            notificationHelper.publish(assistant, NotificationEvent.AI_ERROR, actorId, ticketId,
                    "Ошибка ИИ-ассистента при подготовке ответа на заявку #" + ticketId);
            throw e;
        }
    }

    private Long recordReplySuccess(AiAssistantModel assistant, Long ticketId, Long actorId, String userPrompt,
            AiProviderClient.AiCallResult result) {
        return activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(AiActivityOperation.REPLY_GENERATED)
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

    private AiReplyDraftModel createDraft(AiAssistantModel assistant, Long portalId, Long ticketId, Long actorId,
            String text) {
        rejectActiveDrafts(ticketId);
        AiReplyDraftModel draft = new AiReplyDraftModel();
        draft.setAssistantId(assistant.getId());
        draft.setPortalId(portalId);
        draft.setTicketId(ticketId);
        draft.setOriginalText(text);
        draft.setCreatedBy(actorId);
        return draftRepository.save(draft);
    }

    private AiReplyDraftResponse finishDraft(AiAssistantModel assistant, TicketModel ticket, AiReplyDraftModel draft,
            Long actorId, Long activityLogId) {
        logger.debug("Черновик {} заявки {} создан (журнал {})", draft.getId(), ticket.getId(), activityLogId);
        if (assistant.getReplyMode() == AiReplyMode.AUTO_SEND) {
            return mapper.toDraftResponse(sendInternal(assistant, ticket, draft, actorId));
        }
        notificationHelper.publish(assistant, NotificationEvent.AI_REPLY_SUGGESTED, actorId, ticket.getId(),
                "ИИ-ассистент подготовил ответ на заявку #" + ticket.getId());
        return mapper.toDraftResponse(draft);
    }

    private AiReplyDraftModel sendInternal(AiAssistantModel assistant, TicketModel ticket, AiReplyDraftModel draft,
            Long actorId) {
        String text = draft.getEditedText() != null && !draft.getEditedText().isBlank()
                ? draft.getEditedText()
                : draft.getOriginalText();
        MessageModel message = new MessageModel();
        message.setTicket(ticket);
        message.setAuthor(null);
        message.setSenderType(MessageSenderType.AI);
        message.setAiAssistant(assistant);
        message.setMessageText(text);
        MessageModel savedMessage = messageDomainService.saveMessage(message);

        draft.setStatus(AiDraftStatus.SENT);
        draft.setSentMessageId(savedMessage.getId());
        draft.setEditedBy(actorId);
        draft.setUpdatedAt(Instant.now());
        AiReplyDraftModel savedDraft = draftRepository.save(draft);
        logger.info("Черновик {} заявки {} отправлен как сообщение {}", savedDraft.getId(), ticket.getId(),
                savedMessage.getId());
        notifyTicketAuthor(assistant, ticket, actorId);
        notificationHelper.publish(assistant, NotificationEvent.AI_AUTO_REPLY_SENT, actorId, ticket.getId(),
                "ИИ-ассистент отправил ответ в заявке #" + ticket.getId());
        return savedDraft;
    }

    private void notifyTicketAuthor(AiAssistantModel assistant, TicketModel ticket, Long actorId) {
        if (ticket.getAuthor() == null || ticket.getAuthor().getId() == null) {
            return;
        }
        Long authorId = ticket.getAuthor().getId();
        notificationPublisher.publishToUsers(new PublishNotificationCommand(Set.of(authorId),
                NotificationEvent.NEW_MESSAGE, actorId, ticket.getId(), assistant.getPortalId(), ticket.getTitle()));
        SafeSideEffectExecutor.runSafely(() -> {
            emailDeliveryService.sendUserNotification(ticket.getAuthor().getEmail(), EmailTemplateId.TICKET_REPLY,
                    Map.of("ticketId", ticket.getId(), "portalId", assistant.getPortalId()),
                    NotificationEvent.NEW_MESSAGE, authorId);
            return null;
        }, e -> logger.warn("Не удалось отправить письмо автору заявки {}: {}", ticket.getId(), e.getMessage()));
    }

    private void rejectActiveDrafts(Long ticketId) {
        List<AiReplyDraftModel> active = draftRepository.findByTicketIdAndStatusInAndIsDeletedFalse(ticketId,
                ACTIVE_STATUSES);
        Instant now = Instant.now();
        for (AiReplyDraftModel draft : active) {
            draft.setStatus(AiDraftStatus.REJECTED);
            draft.setUpdatedAt(now);
        }
        draftRepository.saveAll(active);
    }

    private AiReplyDraftModel loadDraft(Long portalId, Long draftId) throws AiAssistantException {
        Objects.requireNonNull(draftId, "draftId не должен быть null");
        AiReplyDraftModel draft = draftRepository.findByIdAndIsDeletedFalse(draftId)
                .orElseThrow(() -> AiAssistantException.notFound("Черновик " + draftId + " не найден"));
        if (!portalId.equals(draft.getPortalId())) {
            throw AiAssistantException.notFound("Черновик " + draftId + " не найден в портале " + portalId);
        }
        return draft;
    }

    private void requireActive(AiReplyDraftModel draft) throws AiAssistantException {
        if (!ACTIVE_STATUSES.contains(draft.getStatus())) {
            throw AiAssistantException.conflict("Черновик уже обработан: статус " + draft.getStatus());
        }
    }

    private AiAssistantModel requireEnabledAssistant(Long portalId) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.getByPortalId(portalId);
        if (!assistant.isEnabled()) {
            throw AiAssistantException.badRequest("ИИ-ассистент портала выключен");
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
}
