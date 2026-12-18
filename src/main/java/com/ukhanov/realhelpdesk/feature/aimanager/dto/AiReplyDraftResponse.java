package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Черновик ответа ИИ-ассистента на заявку: исходный текст, отредактированный текст и статус")
public record AiReplyDraftResponse(Long id, Long ticketId, Long analysisId, String originalText, String editedText,
        AiDraftStatus status, Long createdBy, Long editedBy, Long sentMessageId, Integer version, Instant createdAt,
        Instant updatedAt) {
}
