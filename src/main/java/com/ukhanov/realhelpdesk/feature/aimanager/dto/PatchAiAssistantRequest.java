package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;
import java.util.Objects;
import java.util.stream.Stream;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ukhanov.realhelpdesk.core.annotation.NoHtml;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Частичное обновление настроек ИИ-ассистента: null — поле не менять")
public record PatchAiAssistantRequest(
        @Size(max = 255, message = "Имя агента не может превышать 255 символов") @NoHtml String displayName,
        @Size(max = 1000, message = "baseUrl не может превышать 1000 символов") String baseUrl,
        @Size(max = 255, message = "Модель не может превышать 255 символов") String model,
        @DecimalMin(value = "0.0", message = "temperature не меньше 0") @DecimalMax(value = "2.0",
                message = "temperature не больше 2") Double temperature,
        @Min(1) @Max(1000000) Integer maxTokens,
        @Min(1) @Max(600) Integer timeoutSeconds,
        @Schema(description = "API-ключ провайдера (write-only); null/пусто — не менять")
         @Size(max = 4096, message = "API-ключ не может превышать 4096 символов") String apiKey,
        String systemPrompt, String analysisPrompt, String replyPrompt, String notificationPrompt, String chatPrompt,
        AiReplyMode replyMode, AiKnowledgeScope knowledgeScope, AiTicketScope ticketScope, Instant ticketsFrom,
        Boolean analyzeAttachments, Boolean maskPii, Boolean allowStatusChange, Boolean allowPriorityChange,
        Boolean allowChat, Boolean autoAnalyzeOnCreate, Boolean autoAnalyzeOnMessage,
        @Min(1) @Max(100) Integer maxArticles,
        @Min(1) @Max(1000000) Integer maxKnowledgeChars,
        @Min(1) @Max(1000000) Integer maxInputChars,
        @Min(0) @Max(1000000) Integer maxAttachmentChars,
        @Min(0) @Max(104857600) Long maxAttachmentBytes,
        @Min(1) @Max(100000) Integer dailyRequests,
        @Min(1) @Max(100000000) Long dailyTokens,
        @Min(1) @Max(1000000000) Long monthlyTokens,
        @Min(1) @Max(100000) Integer chatDailyRequests,
        @Min(1) @Max(100000) Integer batchDailyRequests,
        @Min(1) @Max(1000) Integer maxBatchSize,
        @Min(1) @Max(5) Integer maxVariants) {

    /** Служебный признак «тело пустое» для сервиса; в JSON/спеку не попадает — клиенту поле не нужно. */
    @JsonIgnore
    public boolean isEmpty() {
        return Stream.of(displayName, baseUrl, model, temperature, maxTokens, timeoutSeconds, apiKey, systemPrompt,
                analysisPrompt, replyPrompt, notificationPrompt, chatPrompt, replyMode, knowledgeScope, ticketScope,
                ticketsFrom, analyzeAttachments, maskPii, allowStatusChange, allowPriorityChange, allowChat,
                autoAnalyzeOnCreate, autoAnalyzeOnMessage, maxArticles, maxKnowledgeChars, maxInputChars,
                maxAttachmentChars, maxAttachmentBytes, dailyRequests, dailyTokens, monthlyTokens, chatDailyRequests,
                batchDailyRequests, maxBatchSize, maxVariants).allMatch(Objects::isNull);
    }
}
