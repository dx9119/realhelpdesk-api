package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Запись журнала взаимодействий ИИ-ассистента с моделью")
public record AiActivityLogResponse(Long id, Long actorId, AiActivityOperation operation, AiActivityStatus status,
        Long ticketId, Long draftId, Long chatMessageId, String model, String prompt, String response,
        String callParams, Integer promptTokens, Integer completionTokens, Integer totalTokens, Long durationMs,
        String errorMessage, Instant createdAt) {
}
