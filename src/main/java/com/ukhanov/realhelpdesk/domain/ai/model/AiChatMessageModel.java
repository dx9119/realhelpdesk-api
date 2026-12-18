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

/** Сообщение истории чата с ИИ-ассистентом: портальный чат (ticketId = null) или чат заявки. */
@Entity
@Table(name = "ai_chat_messages")
@Getter
@Setter
public class AiChatMessageModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assistant_id", nullable = false)
    private Long assistantId;

    @Column(name = "portal_id", nullable = false)
    private Long portalId;

    @Column(name = "ticket_id")
    private Long ticketId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiChatRole role;

    @Column(name = "author_user_id")
    private Long authorUserId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "activity_log_id")
    private Long activityLogId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted = false;

    @Column(name = "time_delete")
    private Instant timeDelete;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
