package com.ukhanov.realhelpdesk.core.controller;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Состояние приложения: liveness-проба без проверки зависимостей")
public record HealthResponse(@Schema(description = "Признак работоспособности", example = "UP") String status,

        @Schema(description = "Момент ответа, ISO-8601 UTC", example = "2026-01-15T10:30:00Z") Instant timestamp) {
}
