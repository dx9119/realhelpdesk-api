package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import jakarta.validation.constraints.NotNull;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Настройка каналов ИИ-оповещения по событию")
public record AiNotificationPreferenceItem(
        @NotNull(message = "Событие обязательно") NotificationEvent event, boolean inAppEnabled,
        boolean emailEnabled) {
}
