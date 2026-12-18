package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.UserAiNotificationPreferencesModel;

@Repository
public interface UserAiNotificationPreferencesRepository
        extends
            JpaRepository<UserAiNotificationPreferencesModel, Long> {

    List<UserAiNotificationPreferencesModel> findByUserIdAndPortalIdAndIsDeletedFalse(Long userId, Long portalId);

    List<UserAiNotificationPreferencesModel> findByPortalIdAndEventAndIsDeletedFalse(Long portalId,
            NotificationEvent event);

    Optional<UserAiNotificationPreferencesModel> findByUserIdAndPortalIdAndEventAndIsDeletedFalse(Long userId,
            Long portalId, NotificationEvent event);

    List<UserAiNotificationPreferencesModel> findByPortalIdAndIsDeletedFalse(Long portalId);
}
