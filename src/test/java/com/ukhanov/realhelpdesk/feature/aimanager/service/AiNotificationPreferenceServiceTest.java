package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationEvents;
import com.ukhanov.realhelpdesk.domain.ai.model.UserAiNotificationPreferencesModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.UserAiNotificationPreferencesRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceItem;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferencesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Персональные ИИ-оповещения (AiNotificationPreferenceService)")
class AiNotificationPreferenceServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long USER_ID = AiTestFixtures.ACTOR_ID;

    @Mock
    private UserAiNotificationPreferencesRepository preferencesRepository;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private AiNotificationPreferenceService service;

    @BeforeEach
    void setUp() {
        service = new AiNotificationPreferenceService(preferencesRepository, currentUserProvider);
        lenient().when(currentUserProvider.getCurrentUserId()).thenReturn(USER_ID);
    }

    @Test
    @DisplayName("getPreferences: сохранённых настроек нет → все события включены в обоих каналах")
    void getPreferences_noStored_returnsAllEnabled() {

        // given
        when(preferencesRepository.findByUserIdAndPortalIdAndIsDeletedFalse(USER_ID, PORTAL_ID)).thenReturn(List.of());

        // when
        List<AiNotificationPreferenceResponse> result = service.getPreferences(PORTAL_ID);

        // then
        assertThat(result).hasSize(AiNotificationEvents.ORDERED.size());
        assertThat(result).allMatch(item -> item.inAppEnabled() && item.emailEnabled());
        assertThat(result.getFirst().event()).isEqualTo(NotificationEvent.AI_ANALYSIS_READY);
    }

    @Test
    @DisplayName("getPreferences: сохранённое событие отдаётся с его значениями")
    void getPreferences_storedRow_returnsStoredChannels() {

        // given
        UserAiNotificationPreferencesModel stored = preference(NotificationEvent.AI_ERROR, false, true);
        when(preferencesRepository.findByUserIdAndPortalIdAndIsDeletedFalse(USER_ID, PORTAL_ID))
                .thenReturn(List.of(stored));

        // when
        List<AiNotificationPreferenceResponse> result = service.getPreferences(PORTAL_ID);

        // then
        AiNotificationPreferenceResponse error = result.stream()
                .filter(item -> item.event() == NotificationEvent.AI_ERROR)
                .findFirst()
                .orElseThrow();
        assertThat(error.inAppEnabled()).isFalse();
        assertThat(error.emailEnabled()).isTrue();
    }

    @Test
    @DisplayName("updatePreferences: передано одно событие, остальные отсутствуют → остальные включены")
    void updatePreferences_partialProvided_defaultsOthersEnabled() throws Exception {

        // given
        when(preferencesRepository.findByUserIdAndPortalIdAndIsDeletedFalse(USER_ID, PORTAL_ID)).thenReturn(List.of());
        AiNotificationPreferencesRequest request = new AiNotificationPreferencesRequest(List
                .of(new AiNotificationPreferenceItem(NotificationEvent.AI_ERROR, false, false)));

        // when
        List<AiNotificationPreferenceResponse> result = service.updatePreferences(PORTAL_ID, request);

        // then
        verify(preferencesRepository, times(AiNotificationEvents.ORDERED.size()))
                .save(any(UserAiNotificationPreferencesModel.class));
        assertThat(result).hasSize(AiNotificationEvents.ORDERED.size());
        AiNotificationPreferenceResponse error = result.stream()
                .filter(item -> item.event() == NotificationEvent.AI_ERROR)
                .findFirst()
                .orElseThrow();
        assertThat(error.inAppEnabled()).isFalse();
        assertThat(error.emailEnabled()).isFalse();
        assertThat(result.stream()
                .filter(item -> item.event() != NotificationEvent.AI_ERROR)
                .allMatch(item -> item.inAppEnabled() && item.emailEnabled())).isTrue();
    }

    @Test
    @DisplayName("updatePreferences: существующая строка обновляется, а не дублируется")
    void updatePreferences_existingRow_updatesSameModel() throws Exception {

        // given
        UserAiNotificationPreferencesModel stored = preference(NotificationEvent.AI_LIMIT_REACHED, true, true);
        stored.setId(55L);
        when(preferencesRepository.findByUserIdAndPortalIdAndIsDeletedFalse(USER_ID, PORTAL_ID))
                .thenReturn(List.of(stored));
        AiNotificationPreferencesRequest request = new AiNotificationPreferencesRequest(List
                .of(new AiNotificationPreferenceItem(NotificationEvent.AI_LIMIT_REACHED, false, false)));

        // when
        service.updatePreferences(PORTAL_ID, request);

        // then
        assertThat(stored.getId()).isEqualTo(55L);
        assertThat(stored.isInAppEnabled()).isFalse();
        assertThat(stored.isEmailEnabled()).isFalse();
        verify(preferencesRepository).save(stored);
    }

    @Test
    @DisplayName("updatePreferences: событие не из каталога ИИ → 400")
    void updatePreferences_unknownEvent_throwsBadRequest() {

        // given
        AiNotificationPreferencesRequest request = new AiNotificationPreferencesRequest(
                List.of(new AiNotificationPreferenceItem(NotificationEvent.NEW_TICKET, true, true)));

        // when / then
        assertThatThrownBy(() -> service.updatePreferences(PORTAL_ID, request))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Недопустимое событие");
    }

    @Test
    @DisplayName("updatePreferences: событие указано повторно → 400")
    void updatePreferences_duplicateEvent_throwsBadRequest() {

        // given
        AiNotificationPreferencesRequest request = new AiNotificationPreferencesRequest(List.of(
                new AiNotificationPreferenceItem(NotificationEvent.AI_ERROR, true, true),
                new AiNotificationPreferenceItem(NotificationEvent.AI_ERROR, false, false)));

        // when / then
        assertThatThrownBy(() -> service.updatePreferences(PORTAL_ID, request))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("повторно");
    }

    private UserAiNotificationPreferencesModel preference(NotificationEvent event, boolean inApp, boolean email) {
        UserAiNotificationPreferencesModel model = new UserAiNotificationPreferencesModel();
        model.setUserId(USER_ID);
        model.setPortalId(PORTAL_ID);
        model.setEvent(event);
        model.setInAppEnabled(inApp);
        model.setEmailEnabled(email);
        return model;
    }
}
