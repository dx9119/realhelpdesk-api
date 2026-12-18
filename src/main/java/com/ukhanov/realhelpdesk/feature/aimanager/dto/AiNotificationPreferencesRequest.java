package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Полная замена персональных настроек ИИ-оповещений текущего пользователя в портале")
public record AiNotificationPreferencesRequest(
        @NotNull(message = "Список настроек обязателен") @Size(max = 50,
                message = "Не больше 50 настроек") List<@Valid AiNotificationPreferenceItem> preferences) {
}
