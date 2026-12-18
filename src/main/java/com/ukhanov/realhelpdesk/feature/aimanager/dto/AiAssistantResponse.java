package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Настройки ИИ-ассистента портала; apiKey не возвращается — только флаг apiKeySet")
public record AiAssistantResponse(Long portalId, boolean enabled, String displayName, String baseUrl, String model,
        double temperature, int maxTokens, int timeoutSeconds, boolean apiKeySet, String systemPrompt,
        String analysisPrompt, String replyPrompt, String notificationPrompt, String chatPrompt, AiReplyMode replyMode,
        AiKnowledgeScope knowledgeScope, AiTicketScope ticketScope, Instant ticketsFrom, Instant enabledAt,
        boolean analyzeAttachments, boolean maskPii, boolean allowStatusChange, boolean allowPriorityChange,
        boolean allowChat, boolean autoAnalyzeOnCreate, boolean autoAnalyzeOnMessage, int maxArticles,
        int maxKnowledgeChars, int maxInputChars, int maxAttachmentChars, long maxAttachmentBytes, int dailyRequests,
        long dailyTokens, long monthlyTokens, int chatDailyRequests, int batchDailyRequests, int maxBatchSize,
        int maxVariants, Integer version, Instant createdAt, Instant updatedAt) {
}
