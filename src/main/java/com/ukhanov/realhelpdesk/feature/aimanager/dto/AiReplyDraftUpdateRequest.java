package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Редактирование текста черновика ответа ИИ-ассистента")
public record AiReplyDraftUpdateRequest(
        @NotBlank(message = "Текст ответа не может быть пустым")
         @Size(max = 20000, message = "Текст ответа не может превышать 20000 символов") String text) {
}
