package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.ukhanov.realhelpdesk.core.annotation.NoHtml;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Полная замена настроек ИИ-ассистента; apiKey — write-only, в ответах не возвращается")
public record UpdateAiAssistantRequest(
        @NotBlank(message = "Имя агента не может быть пустым")
         @Size(max = 255, message = "Имя агента не может превышать 255 символов") @NoHtml String displayName,
        @Size(max = 1000, message = "baseUrl не может превышать 1000 символов") String baseUrl,
        @Size(max = 255, message = "Модель не может превышать 255 символов") String model,
        @NotNull(message = "temperature обязательна")
         @DecimalMin(value = "0.0", message = "temperature не меньше 0") @DecimalMax(value = "2.0",
                 message = "temperature не больше 2") Double temperature,
        @NotNull(message = "maxTokens обязателен") @Min(1) @Max(1000000) Integer maxTokens,
        @NotNull(message = "timeoutSeconds обязателен") @Min(1) @Max(600) Integer timeoutSeconds,
        @Schema(description = "API-ключ провайдера (write-only); null/пусто — не менять")
         @Size(max = 4096, message = "API-ключ не может превышать 4096 символов") String apiKey,
        String systemPrompt, String analysisPrompt, String replyPrompt, String notificationPrompt, String chatPrompt,
        @NotNull(message = "Режим ответов обязателен") AiReplyMode replyMode,
        @NotNull(message = "Область знаний обязательна") AiKnowledgeScope knowledgeScope,
        @NotNull(message = "Глубина анализа заявок обязательна") AiTicketScope ticketScope,
        @Schema(description = "Дата начала анализа заявок (обязательна при ticketScope=FROM_DATE)") Instant ticketsFrom,
        boolean analyzeAttachments, boolean maskPii, boolean allowStatusChange, boolean allowPriorityChange,
        boolean allowChat, boolean autoAnalyzeOnCreate, boolean autoAnalyzeOnMessage,
        @NotNull(message = "maxArticles обязателен") @Min(1) @Max(100) Integer maxArticles,
        @NotNull(message = "maxKnowledgeChars обязателен") @Min(1) @Max(1000000) Integer maxKnowledgeChars,
        @NotNull(message = "maxInputChars обязателен") @Min(1) @Max(1000000) Integer maxInputChars,
        @NotNull(message = "maxAttachmentChars обязателен") @Min(0) @Max(1000000) Integer maxAttachmentChars,
        @NotNull(message = "maxAttachmentBytes обязателен") @Min(0) @Max(104857600) Long maxAttachmentBytes,
        @NotNull(message = "dailyRequests обязателен") @Min(1) @Max(100000) Integer dailyRequests,
        @NotNull(message = "dailyTokens обязателен") @Min(1) @Max(100000000) Long dailyTokens,
        @NotNull(message = "monthlyTokens обязателен") @Min(1) @Max(1000000000) Long monthlyTokens,
        @NotNull(message = "chatDailyRequests обязателен") @Min(1) @Max(100000) Integer chatDailyRequests,
        @NotNull(message = "batchDailyRequests обязателен") @Min(1) @Max(100000) Integer batchDailyRequests,
        @NotNull(message = "maxBatchSize обязателен") @Min(1) @Max(1000) Integer maxBatchSize,
        @NotNull(message = "maxVariants обязателен") @Min(1) @Max(5) Integer maxVariants) {
}
