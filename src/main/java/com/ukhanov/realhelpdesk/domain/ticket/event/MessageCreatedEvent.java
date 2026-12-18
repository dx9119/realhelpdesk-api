package com.ukhanov.realhelpdesk.domain.ticket.event;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;

/**
 * Доменное событие создания сообщения в заявке. {@code senderType} позволяет слушателю ИИ отличить пользовательское
 * сообщение от сообщения ассистента и не запускать автоответ по кругу.
 */
public record MessageCreatedEvent(Long messageId, Long ticketId, Long portalId, Long authorId,
        MessageSenderType senderType, Instant occurredAt) {
}
