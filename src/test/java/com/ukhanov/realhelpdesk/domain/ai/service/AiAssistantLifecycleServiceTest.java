package com.ukhanov.realhelpdesk.domain.ai.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.ukhanov.realhelpdesk.core.ai.secret.AiSecretStore;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatMessageModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsChangeCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;
import com.ukhanov.realhelpdesk.domain.ai.model.UserAiNotificationPreferencesModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiChatMessageRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiReplyDraftRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.TicketAiAnalysisRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.UserAiNotificationPreferencesRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Жизненный цикл ИИ-ассистента (AiAssistantLifecycleService)")
class AiAssistantLifecycleServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiSecretStore secretStore;
    @Mock
    private AiSettingsHistoryService settingsHistoryService;
    @Mock
    private AiActivityLogService activityLogService;
    @Mock
    private TicketAiAnalysisRepository analysisRepository;
    @Mock
    private AiReplyDraftRepository draftRepository;
    @Mock
    private AiChatMessageRepository chatMessageRepository;
    @Mock
    private AiNotificationRuleRepository ruleRepository;
    @Mock
    private UserAiNotificationPreferencesRepository preferencesRepository;

    private AiAssistantLifecycleService service;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() {
        service = new AiAssistantLifecycleService(assistantDomainService, secretStore, settingsHistoryService,
                activityLogService, analysisRepository, draftRepository, chatMessageRepository, ruleRepository,
                preferencesRepository);
        assistant = AiTestFixtures.validAssistant();
        when(assistantDomainService.getOrCreateByPortalId(PORTAL_ID)).thenReturn(assistant);
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.of(assistant));
        when(assistantDomainService.save(any(AiAssistantModel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(secretStore.findApiKey(PORTAL_ID)).thenReturn(Optional.of("stored-key"));
    }

    @Test
    @DisplayName("enable: обязательные настройки заполнены → включает и пишет историю и журнал")
    void enable_validSettings_enablesAndRecords() throws Exception {

        // given
        // when
        AiAssistantModel result = service.enable(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(result.isEnabled()).isTrue();
        assertThat(result.getEnabledAt()).isNotNull();
        verify(assistantDomainService).save(assistant);

        ArgumentCaptor<AiSettingsChangeCommand> history = ArgumentCaptor.forClass(AiSettingsChangeCommand.class);
        verify(settingsHistoryService).record(history.capture());
        assertThat(history.getValue().fieldName()).isEqualTo("enabled");
        assertThat(history.getValue().newValue()).isEqualTo("true");

        ArgumentCaptor<AiActivityRecordCommand> activity = ArgumentCaptor.forClass(AiActivityRecordCommand.class);
        verify(activityLogService).record(activity.capture());
        assertThat(activity.getValue().operation()).isEqualTo(AiActivityOperation.ASSISTANT_ENABLED);
    }

    @Test
    @DisplayName("enable: без baseUrl → 400 и настройки не сохраняются")
    void enable_missingBaseUrl_throwsBadRequest() {

        // given
        assistant.setBaseUrl(null);

        // when / then
        assertThatThrownBy(() -> service.enable(PORTAL_ID, ACTOR_ID)).isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("baseUrl");
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
    }

    @Test
    @DisplayName("enable: baseUrl без http/https → 400")
    void enable_invalidBaseUrl_throwsBadRequest() {

        // given
        assistant.setBaseUrl("ftp://example.com");

        // when / then
        assertThatThrownBy(() -> service.enable(PORTAL_ID, ACTOR_ID)).isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("http");
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
    }

    @Test
    @DisplayName("enable: ключ не найден в хранилище → 400")
    void enable_keyMissingInStore_throwsBadRequest() {

        // given
        when(secretStore.findApiKey(PORTAL_ID)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> service.enable(PORTAL_ID, ACTOR_ID)).isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не найден в хранилище");
    }

    @Test
    @DisplayName("disable: включённый ассистент → выключается и пишет историю и журнал")
    void disable_enabled_disablesAndRecords() throws Exception {

        // given
        assistant.setEnabled(true);

        // when
        AiAssistantModel result = service.disable(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(result.isEnabled()).isFalse();
        verify(assistantDomainService).save(assistant);
        verify(settingsHistoryService).record(any(AiSettingsChangeCommand.class));
        verify(activityLogService).record(any(AiActivityRecordCommand.class));
    }

    @Test
    @DisplayName("disable: уже выключен → ничего не сохраняет и не пишет историю")
    void disable_alreadyDisabled_noop() throws Exception {

        // given
        assistant.setEnabled(false);

        // when
        AiAssistantModel result = service.disable(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(result.isEnabled()).isFalse();
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
        verify(settingsHistoryService, never()).record(any(AiSettingsChangeCommand.class));
    }

    @Test
    @DisplayName("saveApiKey: пустой ключ → 400")
    void saveApiKey_blankKey_throwsBadRequest() {

        // given
        // when / then
        assertThatThrownBy(() -> service.saveApiKey(assistant, "  ", ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не должен быть пустым");
        verify(secretStore, never()).saveApiKey(PORTAL_ID, "  ");
    }

    @Test
    @DisplayName("saveApiKey: валидный ключ → сохраняет секрет и маскирует его в истории")
    void saveApiKey_validKey_savesSecretAndMasksHistory() throws Exception {

        // given
        assistant.setApiKeySet(false);

        // when
        service.saveApiKey(assistant, "  secret-value  ", ACTOR_ID);

        // then
        verify(secretStore).saveApiKey(PORTAL_ID, "secret-value");
        assertThat(assistant.isApiKeySet()).isTrue();

        ArgumentCaptor<AiSettingsChangeCommand> history = ArgumentCaptor.forClass(AiSettingsChangeCommand.class);
        verify(settingsHistoryService).record(history.capture());
        assertThat(history.getValue().fieldName()).isEqualTo("apiKey");
        assertThat(history.getValue().oldValue()).isNull();
        assertThat(history.getValue().newValue()).isEqualTo("***");
    }

    @Test
    @DisplayName("clearApiKeyOnOwnerTransfer: ключ был → удаляет секрет и возвращает true")
    void clearApiKeyOnOwnerTransfer_withKey_clearsAndReturnsTrue() {

        // given
        // when
        boolean cleared = service.clearApiKeyOnOwnerTransfer(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(cleared).isTrue();
        assertThat(assistant.isApiKeySet()).isFalse();
        verify(secretStore).deleteApiKey(PORTAL_ID);
        verify(settingsHistoryService).record(any(AiSettingsChangeCommand.class));
        verify(activityLogService).record(any(AiActivityRecordCommand.class));
    }

    @Test
    @DisplayName("clearApiKeyOnOwnerTransfer: ассистента нет → false и без изменений")
    void clearApiKeyOnOwnerTransfer_noAssistant_returnsFalse() {

        // given
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.empty());

        // when
        boolean cleared = service.clearApiKeyOnOwnerTransfer(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(cleared).isFalse();
        verify(secretStore, never()).deleteApiKey(PORTAL_ID);
    }

    @Test
    @DisplayName("clearApiKeyOnOwnerTransfer: ключа нет → false")
    void clearApiKeyOnOwnerTransfer_noKey_returnsFalse() {

        // given
        assistant.setApiKeySet(false);
        when(secretStore.findApiKey(PORTAL_ID)).thenReturn(Optional.empty());

        // when
        boolean cleared = service.clearApiKeyOnOwnerTransfer(PORTAL_ID, ACTOR_ID);

        // then
        assertThat(cleared).isFalse();
        verify(secretStore, never()).deleteApiKey(PORTAL_ID);
    }

    @Test
    @DisplayName("softDeleteForPortal: активный ассистент → мягко удаляется, ключ удаляется")
    void softDeleteForPortal_active_softDeletesAndDeletesSecret() {

        // given
        Instant timeDelete = Instant.parse("2026-12-19T00:00:00Z");

        // when
        service.softDeleteForPortal(PORTAL_ID, timeDelete);

        // then
        assertThat(assistant.isDeleted()).isTrue();
        assertThat(assistant.isEnabled()).isFalse();
        assertThat(assistant.isApiKeySet()).isFalse();
        assertThat(assistant.getTimeDelete()).isEqualTo(timeDelete);
        verify(secretStore).deleteApiKey(PORTAL_ID);
        verify(assistantDomainService).save(assistant);
    }

    @Test
    @DisplayName("softDeleteForPortal: каскадно скрывает анализы, черновики, чат, правила и настройки")
    void softDeleteForPortal_active_softDeletesPortalData() {

        // given
        Instant timeDelete = Instant.parse("2026-12-19T00:00:00Z");
        TicketAiAnalysisModel analysis = new TicketAiAnalysisModel();
        AiReplyDraftModel draft = new AiReplyDraftModel();
        AiChatMessageModel message = new AiChatMessageModel();
        AiNotificationRuleModel rule = new AiNotificationRuleModel();
        UserAiNotificationPreferencesModel preference = new UserAiNotificationPreferencesModel();
        when(analysisRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(List.of(analysis));
        when(draftRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(List.of(draft));
        when(chatMessageRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(List.of(message));
        when(ruleRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(List.of(rule));
        when(preferencesRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(List.of(preference));

        // when
        service.softDeleteForPortal(PORTAL_ID, timeDelete);

        // then
        assertThat(analysis.isDeleted()).isTrue();
        assertThat(analysis.getTimeDelete()).isEqualTo(timeDelete);
        assertThat(draft.isDeleted()).isTrue();
        assertThat(draft.getTimeDelete()).isEqualTo(timeDelete);
        assertThat(message.isDeleted()).isTrue();
        assertThat(message.getTimeDelete()).isEqualTo(timeDelete);
        assertThat(rule.isDeleted()).isTrue();
        assertThat(rule.getTimeDelete()).isEqualTo(timeDelete);
        assertThat(preference.isDeleted()).isTrue();
        assertThat(preference.getTimeDelete()).isEqualTo(timeDelete);
        verify(analysisRepository).saveAll(List.of(analysis));
        verify(draftRepository).saveAll(List.of(draft));
        verify(chatMessageRepository).saveAll(List.of(message));
        verify(ruleRepository).saveAll(List.of(rule));
        verify(preferencesRepository).saveAll(List.of(preference));
    }

    @Test
    @DisplayName("softDeleteForPortal: ассистента нет → ничего не делает")
    void softDeleteForPortal_absent_noop() {

        // given
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.empty());

        // when
        service.softDeleteForPortal(PORTAL_ID, Instant.now());

        // then
        verify(secretStore, never()).deleteApiKey(PORTAL_ID);
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
    }
}
