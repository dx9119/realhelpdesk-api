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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import lombok.Getter;
import lombok.Setter;

/**
 * Настройки ИИ-ассистента портала (1:1 к порталу). Ключ провайдера в сущности не хранится: только флаг
 * {@code apiKeySet}, сам ключ — в {@code AiSecretStore} (Vault KV v2).
 */
@Entity
@Table(name = "ai_assistants")
@Getter
@Setter
public class AiAssistantModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portal_id", nullable = false, unique = true)
    private Long portalId;

    @Column(nullable = false)
    private boolean enabled = false;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName = "ИИ-ассистент";

    @Column(name = "base_url", length = 1000)
    private String baseUrl;

    @Column(length = 255)
    private String model;

    @Column(nullable = false)
    private double temperature = 0.2;

    @Column(name = "max_tokens", nullable = false)
    private int maxTokens = 1000;

    @Column(name = "timeout_seconds", nullable = false)
    private int timeoutSeconds = 60;

    @Column(name = "api_key_set", nullable = false)
    private boolean apiKeySet = false;

    @Column(name = "system_prompt", columnDefinition = "TEXT")
    private String systemPrompt;

    @Column(name = "analysis_prompt", columnDefinition = "TEXT")
    private String analysisPrompt;

    @Column(name = "reply_prompt", columnDefinition = "TEXT")
    private String replyPrompt;

    @Column(name = "notification_prompt", columnDefinition = "TEXT")
    private String notificationPrompt;

    @Column(name = "chat_prompt", columnDefinition = "TEXT")
    private String chatPrompt;

    @Enumerated(EnumType.STRING)
    @Column(name = "reply_mode", nullable = false, length = 20)
    private AiReplyMode replyMode = AiReplyMode.DRAFT_ONLY;

    @Enumerated(EnumType.STRING)
    @Column(name = "knowledge_scope", nullable = false, length = 20)
    private AiKnowledgeScope knowledgeScope = AiKnowledgeScope.PORTAL_AND_GLOBAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "ticket_scope", nullable = false, length = 20)
    private AiTicketScope ticketScope = AiTicketScope.ALL;

    @Column(name = "tickets_from")
    private Instant ticketsFrom;

    @Column(name = "enabled_at")
    private Instant enabledAt;

    @Column(name = "analyze_attachments", nullable = false)
    private boolean analyzeAttachments = false;

    @Column(name = "mask_pii", nullable = false)
    private boolean maskPii = true;

    @Column(name = "allow_status_change", nullable = false)
    private boolean allowStatusChange = false;

    @Column(name = "allow_priority_change", nullable = false)
    private boolean allowPriorityChange = false;

    @Column(name = "allow_chat", nullable = false)
    private boolean allowChat = true;

    @Column(name = "auto_analyze_on_create", nullable = false)
    private boolean autoAnalyzeOnCreate = false;

    @Column(name = "auto_analyze_on_message", nullable = false)
    private boolean autoAnalyzeOnMessage = false;

    @Column(name = "max_articles", nullable = false)
    private int maxArticles = 5;

    @Column(name = "max_knowledge_chars", nullable = false)
    private int maxKnowledgeChars = 8000;

    @Column(name = "max_input_chars", nullable = false)
    private int maxInputChars = 12000;

    @Column(name = "max_attachment_chars", nullable = false)
    private int maxAttachmentChars = 4000;

    @Column(name = "max_attachment_bytes", nullable = false)
    private long maxAttachmentBytes = 5242880L;

    @Column(name = "daily_requests", nullable = false)
    private int dailyRequests = 100;

    @Column(name = "daily_tokens", nullable = false)
    private long dailyTokens = 100000L;

    @Column(name = "monthly_tokens", nullable = false)
    private long monthlyTokens = 2000000L;

    @Column(name = "chat_daily_requests", nullable = false)
    private int chatDailyRequests = 50;

    @Column(name = "batch_daily_requests", nullable = false)
    private int batchDailyRequests = 10;

    @Column(name = "max_batch_size", nullable = false)
    private int maxBatchSize = 50;

    @Column(name = "max_variants", nullable = false)
    private int maxVariants = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private Integer version;

    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted = false;

    @Column(name = "time_delete")
    private Instant timeDelete;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
