package com.ukhanov.realhelpdesk.feature.messagemanager.dto;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Сообщение заявки; для сообщений ИИ-ассистента authorId не заполняется, "
        + "имя агента — в aiAssistantName")
public record MessageResponse(Long id, String messageText, Long authorId, String authorFullName,
        @Schema(description = "Автор сообщения: пользователь или ИИ-ассистент") MessageSenderType senderType,
        @Schema(description = "Сообщение сгенерировано ИИ-ассистентом") boolean aiGenerated,
        @Schema(description = "Имя ИИ-агента; null для пользовательских сообщений") String aiAssistantName,
        Long ticketId, Instant createdAt) {
}
