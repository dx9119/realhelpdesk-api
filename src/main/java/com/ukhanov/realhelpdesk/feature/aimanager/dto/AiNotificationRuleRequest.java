package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.ukhanov.realhelpdesk.core.annotation.NoHtml;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Правило оповещения ИИ-ассистента")
public record AiNotificationRuleRequest(
        @NotBlank(message = "Имя правила не может быть пустым")
         @Size(max = 255, message = "Имя правила не может превышать 255 символов") @NoHtml String name,
        @NotBlank(message = "Промт условия не может быть пустым") String conditionPrompt,
        boolean enabled) {
}
