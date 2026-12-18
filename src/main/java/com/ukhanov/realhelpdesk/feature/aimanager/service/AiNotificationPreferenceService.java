package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationEvents;
import com.ukhanov.realhelpdesk.domain.ai.model.UserAiNotificationPreferencesModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.UserAiNotificationPreferencesRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceItem;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferencesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Персональные настройки ИИ-оповещений текущего пользователя в портале: каналы in-app/email по событиям. */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiNotificationPreferenceService {

    private final UserAiNotificationPreferencesRepository preferencesRepository;
    private final CurrentUserProvider currentUserProvider;

    @Transactional(readOnly = true)
    public List<AiNotificationPreferenceResponse> getPreferences(Long portalId) {
        Long userId = currentUserProvider.getCurrentUserId();
        Map<NotificationEvent, UserAiNotificationPreferencesModel> stored = storedByEvent(userId, portalId);
        return AiNotificationEvents.ORDERED.stream()
                .map(event -> toResponse(event, stored.get(event)))
                .toList();
    }

    @Transactional
    public List<AiNotificationPreferenceResponse> updatePreferences(Long portalId,
            AiNotificationPreferencesRequest request) throws AiAssistantException {
        Objects.requireNonNull(request, "AiNotificationPreferencesRequest не должен быть null");
        Map<NotificationEvent, AiNotificationPreferenceItem> provided = providedByEvent(request);
        Long userId = currentUserProvider.getCurrentUserId();
        Map<NotificationEvent, UserAiNotificationPreferencesModel> stored = storedByEvent(userId, portalId);

        List<AiNotificationPreferenceResponse> result = new ArrayList<>();
        for (NotificationEvent event : AiNotificationEvents.ORDERED) {
            AiNotificationPreferenceItem item = provided.get(event);
            UserAiNotificationPreferencesModel model = stored.get(event);
            if (model == null) {
                model = new UserAiNotificationPreferencesModel();
                model.setUserId(userId);
                model.setPortalId(portalId);
                model.setEvent(event);
            }
            model.setInAppEnabled(item == null || item.inAppEnabled());
            model.setEmailEnabled(item == null || item.emailEnabled());
            preferencesRepository.save(model);
            result.add(toResponse(event, model));
        }
        logger.info("Пользователь {} обновил ИИ-оповещения портала {}: событий {}", userId, portalId, result.size());
        return result;
    }

    private Map<NotificationEvent, AiNotificationPreferenceItem> providedByEvent(
            AiNotificationPreferencesRequest request) throws AiAssistantException {
        Map<NotificationEvent, AiNotificationPreferenceItem> provided = new EnumMap<>(NotificationEvent.class);
        for (AiNotificationPreferenceItem item : request.preferences()) {
            if (item.event() == null || !AiNotificationEvents.ALL.contains(item.event())) {
                throw AiAssistantException.badRequest(
                        "Недопустимое событие ИИ-оповещения: " + (item.event() == null ? "null" : item.event()));
            }
            if (provided.put(item.event(), item) != null) {
                throw AiAssistantException.badRequest("Событие указано повторно: " + item.event());
            }
        }
        return provided;
    }

    private Map<NotificationEvent, UserAiNotificationPreferencesModel> storedByEvent(Long userId, Long portalId) {
        Map<NotificationEvent, UserAiNotificationPreferencesModel> stored = new EnumMap<>(NotificationEvent.class);
        for (UserAiNotificationPreferencesModel model : preferencesRepository
                .findByUserIdAndPortalIdAndIsDeletedFalse(userId, portalId)) {
            stored.put(model.getEvent(), model);
        }
        return stored;
    }

    private AiNotificationPreferenceResponse toResponse(NotificationEvent event,
            UserAiNotificationPreferencesModel model) {
        if (model == null) {
            return new AiNotificationPreferenceResponse(event, true, true);
        }
        return new AiNotificationPreferenceResponse(event, model.isInAppEnabled(), model.isEmailEnabled());
    }
}
