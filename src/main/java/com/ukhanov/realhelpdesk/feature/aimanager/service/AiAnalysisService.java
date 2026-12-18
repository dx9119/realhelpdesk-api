package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageCriteria;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.TicketAiAnalysisRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapper;
import com.ukhanov.realhelpdesk.feature.ticketmanager.exception.TicketException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Анализ заявок ИИ-ассистентом: одиночный, пакетный и по интервалу. Вызов модели идёт вне транзакции; результат, промт,
 * токены и длительность фиксируются в журнале работы и истории анализов. Ошибка провайдера не откатывает заявку: она
 * пишется в журнал и оповещает пользователей портала.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiAnalysisService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "id");

    private final AiAssistantDomainService assistantDomainService;
    private final AiLimitService limitService;
    private final AiProviderClient providerClient;
    private final AiPromptBuilder promptBuilder;
    private final KnowledgeBaseContextService knowledgeBaseContextService;
    private final MessageDomainService messageDomainService;
    private final TicketDomainService ticketDomainService;
    private final TicketAiAnalysisRepository analysisRepository;
    private final AiActivityLogService activityLogService;
    private final AiNotificationHelper notificationHelper;
    private final AiAssistantMapper mapper;
    private final PaginationAdapter paginationAdapter;

    public AiAnalysisResponse analyzeTicket(Long portalId, Long ticketId, Long actorId) throws AiAssistantException {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        Objects.requireNonNull(ticketId, "ticketId не должен быть null");
        AiAssistantModel assistant = requireEnabledAssistant(portalId);
        TicketModel ticket = loadTicket(portalId, ticketId);
        if (!inScope(assistant, ticket)) {
            throw AiAssistantException.badRequest("Заявка вне области анализа ИИ-ассистента");
        }
        return analyzeOne(assistant, ticket, actorId, AiActivityOperation.ANALYSIS);
    }

    public AiBatchAnalysisResponse batchAnalyze(Long portalId, AiBatchAnalysisRequest request, Long actorId)
            throws AiAssistantException {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        Objects.requireNonNull(request, "AiBatchAnalysisRequest не должен быть null");
        AiAssistantModel assistant = requireEnabledAssistant(portalId);
        List<Long> ticketIds = resolveBatchTicketIds(portalId, request);
        if (ticketIds.size() > assistant.getMaxBatchSize()) {
            throw AiAssistantException.badRequest(
                    "Размер пакета превышает лимит maxBatchSize=" + assistant.getMaxBatchSize());
        }
        List<AiAnalysisResponse> results = new ArrayList<>();
        List<Long> skipped = new ArrayList<>();
        for (Long ticketId : ticketIds) {
            analyzeBatchItem(assistant, ticketId, actorId, results, skipped);
        }
        logger.info("Пакетный анализ портала {}: обработано {}, пропущено {}", portalId, results.size(),
                skipped.size());
        return new AiBatchAnalysisResponse(results.size(), results, skipped);
    }

    public AiBatchAnalysisResponse analyzeRange(Long portalId, Instant from, Instant to, Long actorId)
            throws AiAssistantException {
        if (from == null || to == null || !from.isBefore(to)) {
            throw AiAssistantException.badRequest("Интервал анализа задан неверно: нужны from < to");
        }
        return batchAnalyze(portalId, new AiBatchAnalysisRequest(null, from, to), actorId);
    }

    @Transactional(readOnly = true)
    public PageResponse<AiAnalysisResponse> getAnalyses(Long portalId, Long ticketId, PageCriteria criteria) {
        PageRequest pageRequest = paginationAdapter.buildPageRequest(criteria.page(), criteria.size(),
                criteria.sortBy(), criteria.order(), SORTABLE_FIELDS);
        Page<TicketAiAnalysisModel> result = ticketId == null
                ? analysisRepository.findByPortalIdAndIsDeletedFalse(portalId, pageRequest)
                : analysisRepository.findByPortalIdAndTicketIdAndIsDeletedFalse(portalId, ticketId, pageRequest);
        Page<AiAnalysisResponse> mapped = result.map(mapper::toAnalysisResponse);
        return paginationAdapter.mapToResponse(mapped, criteria.sortBy(), criteria.order());
    }

    private void analyzeBatchItem(AiAssistantModel assistant, Long ticketId, Long actorId,
            List<AiAnalysisResponse> results, List<Long> skipped) throws AiAssistantException {
        TicketModel ticket;
        try {
            ticket = loadTicket(assistant.getPortalId(), ticketId);
        } catch (AiAssistantException e) {
            skipped.add(ticketId);
            return;
        }
        if (!inScope(assistant, ticket)) {
            skipped.add(ticketId);
            return;
        }
        try {
            results.add(analyzeOne(assistant, ticket, actorId, AiActivityOperation.BATCH_ANALYSIS));
        } catch (AiAssistantException e) {
            if (e.getStatus() == HttpStatus.BAD_GATEWAY) {
                skipped.add(ticketId);
                return;
            }
            throw e;
        }
    }

    private AiAnalysisResponse analyzeOne(AiAssistantModel assistant, TicketModel ticket, Long actorId,
            AiActivityOperation operation) throws AiAssistantException {
        limitService.checkBeforeCall(assistant, operation, actorId);
        List<MessageModel> messages = messageDomainService.getMessagesByTicketId(ticket.getId());
        List<KnowledgeBaseContextEntry> articles = knowledgeBaseContextService.findContext(assistant.getPortalId(),
                ticket.getTitle() + " " + ticket.getBody(),
                assistant.getKnowledgeScope() == AiKnowledgeScope.PORTAL_AND_GLOBAL, assistant.getMaxArticles(),
                assistant.getMaxKnowledgeChars());
        String systemPrompt = promptBuilder.buildSystemPrompt(assistant);
        String userPrompt = promptBuilder.buildAnalysisPrompt(assistant, ticket, messages, articles);

        AiProviderClient.AiCallResult result;
        try {
            result = providerClient.call(assistant, systemPrompt, userPrompt, operation, ticket.getId());
        } catch (AiAssistantException e) {
            recordFailure(assistant, actorId,
                    new FailureContext(operation, ticket.getId(), userPrompt, e.getMessage()));
            notificationHelper.publish(assistant, NotificationEvent.AI_ERROR, actorId, ticket.getId(),
                    "Ошибка ИИ-ассистента при анализе заявки #" + ticket.getId());
            throw e;
        }
        AiActivityRecordCommand logCommand = AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(operation)
                .status(AiActivityStatus.SUCCESS)
                .ticketId(ticket.getId())
                .model(assistant.getModel())
                .prompt(userPrompt)
                .response(result.content())
                .promptTokens(result.promptTokens())
                .completionTokens(result.completionTokens())
                .totalTokens(result.totalTokens())
                .durationMs(result.durationMs())
                .build();
        Long activityLogId = activityLogService.record(logCommand).getId();

        TicketAiAnalysisModel analysis = new TicketAiAnalysisModel();
        analysis.setAssistantId(assistant.getId());
        analysis.setPortalId(assistant.getPortalId());
        analysis.setTicketId(ticket.getId());
        analysis.setActivityLogId(activityLogId);
        analysis.setPrompt(userPrompt);
        analysis.setAnalysisText(result.content());
        analysis.setCreatedBy(actorId);
        TicketAiAnalysisModel saved = analysisRepository.save(analysis);
        notificationHelper.publish(assistant, NotificationEvent.AI_ANALYSIS_READY, actorId, ticket.getId(),
                "Анализ заявки #" + ticket.getId() + " готов");
        return mapper.toAnalysisResponse(saved);
    }

    private void recordFailure(AiAssistantModel assistant, Long actorId, FailureContext failure) {
        activityLogService.record(AiActivityRecordCommand.builder()
                .assistantId(assistant.getId())
                .portalId(assistant.getPortalId())
                .actorId(actorId)
                .operation(failure.operation())
                .status(AiActivityStatus.FAILED)
                .ticketId(failure.ticketId())
                .model(assistant.getModel())
                .prompt(failure.prompt())
                .errorMessage(failure.errorMessage())
                .build());
    }

    private record FailureContext(AiActivityOperation operation, Long ticketId, String prompt, String errorMessage) {
    }

    private List<Long> resolveBatchTicketIds(Long portalId, AiBatchAnalysisRequest request)
            throws AiAssistantException {
        if (request.ticketIds() != null && !request.ticketIds().isEmpty()) {
            return request.ticketIds().stream().filter(Objects::nonNull).distinct().toList();
        }
        if (request.from() == null || request.to() == null || !request.from().isBefore(request.to())) {
            throw AiAssistantException.badRequest("Укажите список заявок или корректный интервал from < to");
        }
        return ticketDomainService.getTicketsByPortalIdAndPeriod(portalId, request.from(), request.to())
                .stream()
                .map(TicketModel::getId)
                .toList();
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

    private boolean inScope(AiAssistantModel assistant, TicketModel ticket) {
        if (ticket.getCreatedAt() == null) {
            return true;
        }
        if (assistant.getTicketScope() == AiTicketScope.NEW_ONLY) {
            Instant threshold = assistant.getEnabledAt() != null
                    ? assistant.getEnabledAt()
                    : assistant.getCreatedAt();
            return threshold == null || !ticket.getCreatedAt().isBefore(threshold);
        }
        if (assistant.getTicketScope() == AiTicketScope.FROM_DATE && assistant.getTicketsFrom() != null) {
            return !ticket.getCreatedAt().isBefore(assistant.getTicketsFrom());
        }
        return true;
    }
}
