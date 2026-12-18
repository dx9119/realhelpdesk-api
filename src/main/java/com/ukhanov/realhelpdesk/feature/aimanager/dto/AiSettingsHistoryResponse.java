package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Запись истории изменений настроек ИИ-ассистента; значения apiKey замаскированы")
public record AiSettingsHistoryResponse(Long id, Long actorId, String fieldName, String oldValue, String newValue,
        Instant changedAt) {
}
