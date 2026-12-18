package com.ukhanov.realhelpdesk.domain.ai.model;

/** Операция ИИ-ассистента, фиксируемая в журнале взаимодействий. */
public enum AiActivityOperation {
    SETTINGS_UPDATED, ASSISTANT_ENABLED, ASSISTANT_DISABLED, KEY_UPDATED, KEY_CLEARED, ANALYSIS, BATCH_ANALYSIS,
    REPLY_GENERATED, CHAT, NOTIFICATION, LIMIT_REACHED, ERROR
}
