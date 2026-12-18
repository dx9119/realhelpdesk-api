package com.ukhanov.realhelpdesk.domain.ai.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** Запись журнала взаимодействий с моделью: операция, запрос/ответ, токены, длительность, ошибка. */
@Entity
@Table(name = "ai_activity_log")
@Getter
@Setter
public class AiActivityLogModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assistant_id", nullable = false)
    private Long assistantId;

    @Column(name = "portal_id", nullable = false)
    private Long portalId;

    @Column(name = "actor_id")
    private Long actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AiActivityOperation operation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiActivityStatus status;

    @Column(name = "ticket_id")
    private Long ticketId;

    @Column(name = "draft_id")
    private Long draftId;

    @Column(name = "chat_message_id")
    private Long chatMessageId;

    @Column(length = 255)
    private String model;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(columnDefinition = "TEXT")
    private String response;

    @Column(name = "call_params", columnDefinition = "TEXT")
    private String callParams;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
