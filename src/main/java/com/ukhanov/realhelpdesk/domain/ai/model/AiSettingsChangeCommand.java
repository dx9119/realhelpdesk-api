package com.ukhanov.realhelpdesk.domain.ai.model;

/** Команда записи изменения одного поля настроек ИИ-ассистента в историю. */
public record AiSettingsChangeCommand(Long assistantId, Long portalId, Long actorId, String fieldName,
        String oldValue, String newValue) {
}
