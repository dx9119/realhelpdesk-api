package com.ukhanov.realhelpdesk.domain.ai.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** Результат анализа заявки ИИ-ассистентом. */
@Entity
@Table(name = "ticket_ai_analyses")
@Getter
@Setter
public class TicketAiAnalysisModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assistant_id", nullable = false)
    private Long assistantId;

    @Column(name = "portal_id", nullable = false)
    private Long portalId;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "activity_log_id")
    private Long activityLogId;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "analysis_text", nullable = false, columnDefinition = "TEXT")
    private String analysisText;

    @Column(name = "created_by")
    private Long createdBy;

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
