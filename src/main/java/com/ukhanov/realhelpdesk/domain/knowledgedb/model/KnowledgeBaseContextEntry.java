package com.ukhanov.realhelpdesk.domain.knowledgedb.model;

/** Статья базы знаний, выбранная как контекст для ИИ-ассистента. */
public record KnowledgeBaseContextEntry(Long id, String question, String answer) {
}
