package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Сообщение пользователя ИИ-ассистенту в чате портала или заявки")
public record AiChatRequest(
        @NotBlank(message = "Сообщение не может быть пустым")
         @Size(max = 20000, message = "Сообщение не может превышать 20000 символов") String message) {
}
