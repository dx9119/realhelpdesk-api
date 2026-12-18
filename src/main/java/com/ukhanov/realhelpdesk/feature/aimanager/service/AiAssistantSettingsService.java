package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.core.http.EntityTag;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsChangeCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantLifecycleService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiSettingsHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAssistantResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.PatchAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.UpdateAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Настройки ИИ-ассистента портала: чтение, полная замена (PUT), частичное обновление (PATCH), включение/отключение.
 * Изменения полей пишутся в историю по фактическому диффу снимков; API-ключ в историю попадает только маской.
 */
@Slf4j
@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class AiAssistantSettingsService {

    private static final String ETAG_RESOURCE = "ai-assistant";

    private final AiAssistantDomainService assistantDomainService;
    private final AiAssistantLifecycleService lifecycleService;
    private final AiSettingsHistoryService settingsHistoryService;
    private final CurrentUserProvider currentUserProvider;
    private final AiProperties aiProperties;
    private final AiAssistantMapper mapper;

    public AiAssistantResponse get(Long portalId) {
        AiAssistantModel assistant = assistantDomainService.getOrCreateByPortalId(portalId);
        return mapper.toResponse(assistant);
    }

    @Transactional
    public AiAssistantResponse replace(Long portalId, UpdateAiAssistantRequest request, String ifMatch)
            throws AiAssistantException {
        Objects.requireNonNull(request, "UpdateAiAssistantRequest не должен быть null");
        return applyChange(portalId, ifMatch, request.apiKey(), assistant -> mapper.applyUpdate(request, assistant));
    }

    @Transactional
    public AiAssistantResponse patch(Long portalId, PatchAiAssistantRequest request, String ifMatch)
            throws AiAssistantException {
        Objects.requireNonNull(request, "PatchAiAssistantRequest не должен быть null");
        if (request.isEmpty()) {
            throw AiAssistantException.badRequest("Не передано ни одного поля для изменения");
        }
        return applyChange(portalId, ifMatch, request.apiKey(), assistant -> mapper.patch(request, assistant));
    }

    @Transactional
    public AiAssistantResponse enable(Long portalId) throws AiAssistantException {
        Long actorId = currentUserProvider.getCurrentUserId();
        return mapper.toResponse(lifecycleService.enable(portalId, actorId));
    }

    @Transactional
    public AiAssistantResponse disable(Long portalId) throws AiAssistantException {
        Long actorId = currentUserProvider.getCurrentUserId();
        return mapper.toResponse(lifecycleService.disable(portalId, actorId));
    }

    private AiAssistantResponse applyChange(Long portalId, String ifMatch, String apiKey,
            java.util.function.Consumer<AiAssistantModel> mutation) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.getOrCreateByPortalId(portalId);
        requireFreshVersion(assistant, ifMatch);
        Long actorId = currentUserProvider.getCurrentUserId();
        Map<String, String> before = snapshot(assistant);

        mutation.accept(assistant);
        validateSettings(assistant);
        if (apiKey != null && !apiKey.isBlank()) {
            lifecycleService.saveApiKey(assistant, apiKey, actorId);
        }
        assistant.setUpdatedAt(Instant.now());
        AiAssistantModel saved = assistantDomainService.save(assistant);
        recordDiff(saved, actorId, before, snapshot(saved));
        logger.info("Настройки ИИ-ассистента портала {} обновлены", portalId);
        return mapper.toResponse(saved);
    }

    private void validateSettings(AiAssistantModel assistant) throws AiAssistantException {
        int maxLength = aiProperties.getPrompt().getMaxLength();
        boolean tooLong = Stream.of(assistant.getSystemPrompt(), assistant.getAnalysisPrompt(),
                assistant.getReplyPrompt(), assistant.getNotificationPrompt(), assistant.getChatPrompt())
                .filter(Objects::nonNull)
                .anyMatch(prompt -> prompt.length() > maxLength);
        if (tooLong) {
            throw AiAssistantException.badRequest("Длина промта не может превышать " + maxLength + " символов");
        }
        if (assistant.getTicketScope() == AiTicketScope.FROM_DATE && assistant.getTicketsFrom() == null) {
            throw AiAssistantException.badRequest("Для глубины анализа FROM_DATE укажите дату ticketsFrom");
        }
    }

    private void requireFreshVersion(AiAssistantModel assistant, String ifMatch) throws AiAssistantException {
        boolean fresh = EntityTag.satisfiedBy(ifMatch, EntityTag.of(ETAG_RESOURCE, assistant.getVersion()),
                assistant.getVersion());
        if (!fresh) {
            throw AiAssistantException.preconditionFailed(
                    "Настройки ИИ-ассистента уже изменены: данные устарели, обновите страницу и повторите");
        }
    }

    private void recordDiff(AiAssistantModel assistant, Long actorId, Map<String, String> before,
            Map<String, String> after) {
        for (Map.Entry<String, String> entry : after.entrySet()) {
            String oldValue = before.get(entry.getKey());
            if (!Objects.equals(oldValue, entry.getValue())) {
                settingsHistoryService.record(new AiSettingsChangeCommand(assistant.getId(), assistant.getPortalId(),
                        actorId, entry.getKey(), oldValue, entry.getValue()));
            }
        }
    }

    private Map<String, String> snapshot(AiAssistantModel assistant) {
        Map<String, String> values = new LinkedHashMap<>();
        snapshotProvider(values, assistant);
        snapshotPrompts(values, assistant);
        snapshotScopes(values, assistant);
        snapshotLimits(values, assistant);
        return values;
    }

    private void snapshotProvider(Map<String, String> values, AiAssistantModel assistant) {
        values.put("displayName", text(assistant.getDisplayName()));
        values.put("baseUrl", text(assistant.getBaseUrl()));
        values.put("model", text(assistant.getModel()));
        values.put("temperature", text(assistant.getTemperature()));
        values.put("maxTokens", text(assistant.getMaxTokens()));
        values.put("timeoutSeconds", text(assistant.getTimeoutSeconds()));
    }

    private void snapshotPrompts(Map<String, String> values, AiAssistantModel assistant) {
        values.put("systemPrompt", text(assistant.getSystemPrompt()));
        values.put("analysisPrompt", text(assistant.getAnalysisPrompt()));
        values.put("replyPrompt", text(assistant.getReplyPrompt()));
        values.put("notificationPrompt", text(assistant.getNotificationPrompt()));
        values.put("chatPrompt", text(assistant.getChatPrompt()));
    }

    private void snapshotScopes(Map<String, String> values, AiAssistantModel assistant) {
        values.put("replyMode", text(assistant.getReplyMode()));
        values.put("knowledgeScope", text(assistant.getKnowledgeScope()));
        values.put("ticketScope", text(assistant.getTicketScope()));
        values.put("ticketsFrom", text(assistant.getTicketsFrom()));
        values.put("analyzeAttachments", text(assistant.isAnalyzeAttachments()));
        values.put("maskPii", text(assistant.isMaskPii()));
        values.put("allowStatusChange", text(assistant.isAllowStatusChange()));
        values.put("allowPriorityChange", text(assistant.isAllowPriorityChange()));
        values.put("allowChat", text(assistant.isAllowChat()));
        values.put("autoAnalyzeOnCreate", text(assistant.isAutoAnalyzeOnCreate()));
        values.put("autoAnalyzeOnMessage", text(assistant.isAutoAnalyzeOnMessage()));
    }

    private void snapshotLimits(Map<String, String> values, AiAssistantModel assistant) {
        values.put("maxArticles", text(assistant.getMaxArticles()));
        values.put("maxKnowledgeChars", text(assistant.getMaxKnowledgeChars()));
        values.put("maxInputChars", text(assistant.getMaxInputChars()));
        values.put("maxAttachmentChars", text(assistant.getMaxAttachmentChars()));
        values.put("maxAttachmentBytes", text(assistant.getMaxAttachmentBytes()));
        values.put("dailyRequests", text(assistant.getDailyRequests()));
        values.put("dailyTokens", text(assistant.getDailyTokens()));
        values.put("monthlyTokens", text(assistant.getMonthlyTokens()));
        values.put("chatDailyRequests", text(assistant.getChatDailyRequests()));
        values.put("batchDailyRequests", text(assistant.getBatchDailyRequests()));
        values.put("maxBatchSize", text(assistant.getMaxBatchSize()));
        values.put("maxVariants", text(assistant.getMaxVariants()));
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
