package com.ukhanov.realhelpdesk.domain.ai.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;

import lombok.Getter;
import lombok.Setter;

/** Персональные настройки ИИ-оповещений пользователя портала по конкретному событию. */
@Entity
@Table(name = "user_ai_notification_preferences",
        uniqueConstraints = {@UniqueConstraint(columnNames = {"user_id", "portal_id", "event"})})
@Getter
@Setter
public class UserAiNotificationPreferencesModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "portal_id", nullable = false)
    private Long portalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationEvent event;

    @Column(name = "in_app_enabled", nullable = false)
    private boolean inAppEnabled = true;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = true;

    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted = false;

    @Column(name = "time_delete")
    private Instant timeDelete;
}
