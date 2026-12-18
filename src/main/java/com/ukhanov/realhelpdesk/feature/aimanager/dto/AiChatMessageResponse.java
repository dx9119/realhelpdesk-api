package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.ai.model.AiChatRole;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Сообщение истории чата с ИИ-ассистентом")
public record AiChatMessageResponse(Long id, Long ticketId, AiChatRole role, Long authorUserId, String content,
        Long activityLogId, Instant createdAt) {
}
