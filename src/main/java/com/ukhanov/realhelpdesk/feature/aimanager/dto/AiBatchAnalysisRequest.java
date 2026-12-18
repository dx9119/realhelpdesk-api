package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Пакетный анализ: список заявок или интервал их создания (одно из двух)")
public record AiBatchAnalysisRequest(
        @Schema(description = "Идентификаторы заявок портала; пусто — отбор по интервалу")
         @Size(max = 1000, message = "Не больше 1000 заявок в пакете") List<Long> ticketIds,
        @Schema(description = "Начало интервала создания заявок (включительно)") Instant from,
        @Schema(description = "Конец интервала создания заявок (исключительно)") Instant to) {
}
