package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ответ ИИ-ассистента в чате: идентификаторы сообщений и текст ответа")
public record AiChatResponse(Long userMessageId, Long assistantMessageId, String answer, Instant createdAt) {
}
