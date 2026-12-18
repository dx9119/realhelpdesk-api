package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Полная замена списка правил оповещений ИИ-ассистента")
public record AiNotificationRulesRequest(
        @NotNull(message = "Список правил обязателен") @Size(max = 100,
                message = "Не больше 100 правил") List<@Valid AiNotificationRuleRequest> rules) {
}
