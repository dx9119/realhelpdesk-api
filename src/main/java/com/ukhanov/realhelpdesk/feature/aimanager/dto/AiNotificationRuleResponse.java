package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Правило оповещения ИИ-ассистента: условие срабатывания задаётся промтом")
public record AiNotificationRuleResponse(Long id, String name, String conditionPrompt, boolean enabled,
        Instant updatedAt) {
}
