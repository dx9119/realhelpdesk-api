package com.ukhanov.realhelpdesk.feature.aimanager.dto;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Персональная настройка ИИ-оповещения по событию для пользователя портала")
public record AiNotificationPreferenceResponse(NotificationEvent event, boolean inAppEnabled, boolean emailEnabled) {
}
