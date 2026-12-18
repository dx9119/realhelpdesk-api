package com.ukhanov.realhelpdesk.domain.ai.model;

import java.util.List;
import java.util.Set;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;

/**
 * Каталог событий ИИ-ассистента. Хранится отдельно от общих событий: у ИИ-оповещений свои персональные настройки
 * пользователя портала, поэтому общий каталог {@code NotificationPublisher.SUPPORTED_EVENTS} они не расширяют.
 */
public final class AiNotificationEvents {

    public static final NotificationEvent ANALYSIS_READY = NotificationEvent.AI_ANALYSIS_READY;
    public static final NotificationEvent REPLY_SUGGESTED = NotificationEvent.AI_REPLY_SUGGESTED;
    public static final NotificationEvent CONDITION_TRIGGERED = NotificationEvent.AI_CONDITION_TRIGGERED;
    public static final NotificationEvent AUTO_REPLY_SENT = NotificationEvent.AI_AUTO_REPLY_SENT;
    public static final NotificationEvent ERROR = NotificationEvent.AI_ERROR;
    public static final NotificationEvent LIMIT_REACHED = NotificationEvent.AI_LIMIT_REACHED;
    public static final NotificationEvent KEY_CLEARED = NotificationEvent.AI_KEY_CLEARED;

    /** Стабильный порядок для API персональных настроек. */
    public static final List<NotificationEvent> ORDERED = List.of(ANALYSIS_READY, REPLY_SUGGESTED, CONDITION_TRIGGERED,
            AUTO_REPLY_SENT, ERROR, LIMIT_REACHED, KEY_CLEARED);

    public static final Set<NotificationEvent> ALL = Set.copyOf(ORDERED);

    private AiNotificationEvents() {
    }
}
