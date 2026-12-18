package com.ukhanov.realhelpdesk.feature.aimanager.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ukhanov.realhelpdesk.core.pagination.dto.PageCriteria;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatMessageResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiRangeAnalysisRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftUpdateRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAnalysisService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiChatService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiReplyDraftService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@RestController
@Validated
@RequestMapping("/api/v1/portals/{portalId}/ai-assistant")
public class AiAssistantOperationsController {

    private static final String ACCESS_EXPRESSION = "@aiAssistantAccessValidationService.canManage(#portalId)";

    private final AiAnalysisService analysisService;
    private final AiReplyDraftService replyDraftService;
    private final AiChatService chatService;
    private final CurrentUserProvider currentUserProvider;

    @Operation(summary = "Анализ заявки ИИ-ассистентом",
            description = "Запускает анализ заявки портала: результат сохраняется в истории анализов и журнале "
                    + "взаимодействий. Доступно владельцу, доверенным пользователям портала и оператору.")
    @PostMapping("/analyze/tickets/{ticketId}")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiAnalysisResponse analyzeTicket(@PathVariable Long portalId, @PathVariable Long ticketId)
            throws AiAssistantException {
        return analysisService.analyzeTicket(portalId, ticketId, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "Пакетный анализ заявок",
            description = "Анализирует список заявок или заявки за интервал создания. Заявки вне области анализа "
                    + "и удалённые пропускаются и возвращаются в skippedTicketIds.")
    @PostMapping("/analyze/batch")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiBatchAnalysisResponse batchAnalyze(@PathVariable Long portalId,
            @Valid @RequestBody AiBatchAnalysisRequest request) throws AiAssistantException {
        return analysisService.batchAnalyze(portalId, request, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "Анализ заявок за интервал",
            description = "Анализирует заявки портала, созданные в интервале from (включительно) — to "
                    + "(исключительно).")
    @PostMapping("/analyze/range")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiBatchAnalysisResponse analyzeRange(@PathVariable Long portalId,
            @Valid @RequestBody AiRangeAnalysisRequest request) throws AiAssistantException {
        return analysisService.analyzeRange(portalId, request.from(), request.to(),
                currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "История анализов заявок",
            description = "Пагинированная история анализов портала; при передаче ticketId — только по этой заявке.")
    @GetMapping("/analyses")
    @PreAuthorize(ACCESS_EXPRESSION)
    public PageResponse<AiAnalysisResponse> getAnalyses(@PathVariable Long portalId,
            @RequestParam(required = false) Long ticketId,
            @Valid @ParameterObject @ModelAttribute PageCriteria pageCriteria) {
        return analysisService.getAnalyses(portalId, ticketId, pageCriteria);
    }

    @Operation(summary = "Генерация черновика ответа на заявку",
            description = "Просит модель подготовить ответ на заявку. В режиме DRAFT_ONLY черновик ждёт "
                    + "подтверждения, в режиме AUTO_SEND ответ публикуется в заявке как сообщение ИИ-ассистента.")
    @PostMapping("/tickets/{ticketId}/reply-drafts")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiReplyDraftResponse generateDraft(@PathVariable Long portalId, @PathVariable Long ticketId)
            throws AiAssistantException {
        return replyDraftService.generateDraft(portalId, ticketId, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "Список черновиков ответов",
            description = "Пагинированный список черновиков портала с фильтрами по заявке и статусу.")
    @GetMapping("/reply-drafts")
    @PreAuthorize(ACCESS_EXPRESSION)
    public PageResponse<AiReplyDraftResponse> getDrafts(@PathVariable Long portalId,
            @RequestParam(required = false) Long ticketId,
            @RequestParam(required = false) AiDraftStatus status,
            @Valid @ParameterObject @ModelAttribute PageCriteria pageCriteria) {
        return replyDraftService.getDrafts(portalId, ticketId, status, pageCriteria);
    }

    @Operation(summary = "Редактирование черновика ответа",
            description = "Сохраняет отредактированный текст черновика; статус меняется на EDITED.")
    @PatchMapping("/reply-drafts/{draftId}")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiReplyDraftResponse updateDraft(@PathVariable Long portalId, @PathVariable Long draftId,
            @Valid @RequestBody AiReplyDraftUpdateRequest request) throws AiAssistantException {
        return replyDraftService.updateDraft(portalId, draftId, request, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "Отправка черновика ответа",
            description = "Публикует текст черновика в заявке как сообщение ИИ-ассистента и переводит черновик в "
                    + "статус SENT.")
    @PostMapping("/reply-drafts/{draftId}/send")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiReplyDraftResponse sendDraft(@PathVariable Long portalId, @PathVariable Long draftId)
            throws AiAssistantException {
        return replyDraftService.sendDraft(portalId, draftId, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "Чат с ИИ-ассистентом портала",
            description = "Отправляет сообщение в чат портала: ответ модели сохраняется в истории чата. Требует "
                    + "включённого ассистента и разрешённого чата.")
    @PostMapping("/chat")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiChatResponse chat(@PathVariable Long portalId, @Valid @RequestBody AiChatRequest request)
            throws AiAssistantException {
        return chatService.chat(portalId, request, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "История чата портала",
            description = "Возвращает сообщения чата портала в порядке создания.")
    @GetMapping("/chat")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiChatMessageResponse> getChatHistory(@PathVariable Long portalId) {
        return chatService.getHistory(portalId, null);
    }

    @Operation(summary = "Чат с ИИ-ассистентом по заявке",
            description = "Отправляет сообщение в чат заявки: модель получает данные заявки, сообщения и базу знаний "
                    + "портала, ответ сохраняется в истории чата заявки.")
    @PostMapping("/tickets/{ticketId}/chat")
    @PreAuthorize(ACCESS_EXPRESSION)
    public AiChatResponse chatTicket(@PathVariable Long portalId, @PathVariable Long ticketId,
            @Valid @RequestBody AiChatRequest request) throws AiAssistantException {
        return chatService.chatTicket(portalId, ticketId, request, currentUserProvider.getCurrentUserId());
    }

    @Operation(summary = "История чата заявки",
            description = "Возвращает сообщения чата заявки в порядке создания.")
    @GetMapping("/tickets/{ticketId}/chat")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiChatMessageResponse> getTicketChatHistory(@PathVariable Long portalId,
            @PathVariable Long ticketId) {
        return chatService.getHistory(portalId, ticketId);
    }
}
