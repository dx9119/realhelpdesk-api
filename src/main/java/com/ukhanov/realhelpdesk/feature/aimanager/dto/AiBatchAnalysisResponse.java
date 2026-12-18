package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Итог пакетного анализа: результаты по заявкам и пропущенные заявки")
public record AiBatchAnalysisResponse(int analyzed, List<AiAnalysisResponse> results, List<Long> skippedTicketIds) {
}
