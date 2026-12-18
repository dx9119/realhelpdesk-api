package com.ukhanov.realhelpdesk.domain.ticket.event;

import java.time.Instant;

/** Доменное событие изменения заявки (статус, приоритет); {@code changeType} — имя изменённого аспекта. */
public record TicketUpdatedEvent(Long ticketId, Long portalId, Long actorId, String changeType, Instant occurredAt) {
}
