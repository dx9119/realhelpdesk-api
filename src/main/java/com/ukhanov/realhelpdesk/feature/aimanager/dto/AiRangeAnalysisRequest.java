package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Анализ заявок портала за интервал времени")
public record AiRangeAnalysisRequest(
        @Schema(description = "Начало интервала создания заявок (включительно)") @NotNull Instant from,
        @Schema(description = "Конец интервала создания заявок (исключительно)") @NotNull Instant to) {
}
