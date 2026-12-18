package com.ukhanov.realhelpdesk.domain.ticket.event;

import java.time.Instant;

/** Доменное событие создания заявки; слушатели ИИ работают после коммита транзакции. */
public record TicketCreatedEvent(Long ticketId, Long portalId, Long authorId, Instant occurredAt) {
}
