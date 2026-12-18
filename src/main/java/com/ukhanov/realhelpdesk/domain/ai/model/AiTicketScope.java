package com.ukhanov.realhelpdesk.domain.ai.model;

/** Глубина анализа заявок: все, только новые после включения агента или с указанной даты. */
public enum AiTicketScope {
    ALL, NEW_ONLY, FROM_DATE
}
