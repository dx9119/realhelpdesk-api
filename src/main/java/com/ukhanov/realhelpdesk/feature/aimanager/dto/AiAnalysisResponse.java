package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Результат анализа заявки ИИ-ассистентом")
public record AiAnalysisResponse(Long id, Long ticketId, String analysisText, String prompt, Long createdBy,
        Instant createdAt) {
}
