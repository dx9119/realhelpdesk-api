package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsChangeCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantLifecycleService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiSettingsHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAssistantResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Настройки ИИ-ассистента (AiAssistantSettingsService)")
class AiAssistantSettingsServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiAssistantLifecycleService lifecycleService;
    @Mock
    private AiSettingsHistoryService settingsHistoryService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private AiProperties aiProperties;
    private AiAssistantSettingsService service;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        service = new AiAssistantSettingsService(assistantDomainService, lifecycleService, settingsHistoryService,
                currentUserProvider, aiProperties, new AiAssistantMapperImpl());
        assistant = AiTestFixtures.validAssistant();
        when(assistantDomainService.getOrCreateByPortalId(PORTAL_ID)).thenReturn(assistant);
        when(assistantDomainService.save(any(AiAssistantModel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
    }

    @Test
    @DisplayName("get: возвращает настройки без API-ключа, только флаг apiKeySet")
    void get_existingAssistant_returnsResponseWithKeyFlag() {

        // given
        // when
        AiAssistantResponse response = service.get(PORTAL_ID);

        // then
        assertThat(response.portalId()).isEqualTo(PORTAL_ID);
        assertThat(response.apiKeySet()).isTrue();
        assertThat(response.version()).isEqualTo(3);
        assertThat(response.displayName()).isEqualTo("ИИ-ассистент");
    }

    @Test
    @DisplayName("replace: If-Match совпадает, поле изменено → сохраняет и пишет дифф в историю")
    void replace_changedDisplayName_savesAndRecordsDiff() throws Exception {

        // given
        // when
        AiAssistantResponse response = service.replace(PORTAL_ID, AiTestFixtures.updateRequest("Новый агент", null),
                "\"ai-assistant-3\"");

        // then
        assertThat(response.displayName()).isEqualTo("Новый агент");
        verify(assistantDomainService).save(assistant);

        ArgumentCaptor<AiSettingsChangeCommand> history = ArgumentCaptor.forClass(AiSettingsChangeCommand.class);
        verify(settingsHistoryService).record(history.capture());
        assertThat(history.getValue().fieldName()).isEqualTo("displayName");
        assertThat(history.getValue().oldValue()).isEqualTo("ИИ-ассистент");
        assertThat(history.getValue().newValue()).isEqualTo("Новый агент");
    }

    @Test
    @DisplayName("replace: устаревший If-Match → 412 и без сохранения")
    void replace_staleIfMatch_throwsPreconditionFailed() {

        // given
        // when / then
        assertThatThrownBy(() -> service.replace(PORTAL_ID, AiTestFixtures.updateRequest("Новый", null),
                "\"ai-assistant-1\"")).isInstanceOf(AiAssistantException.class).hasMessageContaining("устарели");
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
    }

    @Test
    @DisplayName("replace: передан apiKey → ключ сохраняется через жизненный цикл")
    void replace_withApiKey_delegatesToLifecycle() throws Exception {

        // given
        // when
        service.replace(PORTAL_ID, AiTestFixtures.updateRequest("ИИ-ассистент", "secret-key"), null);

        // then
        verify(lifecycleService).saveApiKey(assistant, "secret-key", ACTOR_ID);
    }

    @Test
    @DisplayName("replace: промт длиннее ai.prompt.max-length → 400")
    void replace_promptTooLong_throwsBadRequest() {

        // given
        aiProperties.getPrompt().setMaxLength(5);

        // when / then
        assertThatThrownBy(() -> service.replace(PORTAL_ID, AiTestFixtures.updateRequestWithPrompt("123456"), null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Длина промта");
        verify(assistantDomainService, never()).save(any(AiAssistantModel.class));
    }

    @Test
    @DisplayName("replace: FROM_DATE без ticketsFrom → 400")
    void replace_fromDateWithoutTicketsFrom_throwsBadRequest() {

        // given
        // when / then
        assertThatThrownBy(() -> service.replace(PORTAL_ID,
                AiTestFixtures.updateRequestWithTicketScope(AiTicketScope.FROM_DATE, null), null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("ticketsFrom");
    }

    @Test
    @DisplayName("replace: FROM_DATE с датой → сохраняет дату")
    void replace_fromDateWithTicketsFrom_savesDate() throws Exception {

        // given
        Instant from = Instant.parse("2026-01-01T00:00:00Z");

        // when
        AiAssistantResponse response = service.replace(PORTAL_ID,
                AiTestFixtures.updateRequestWithTicketScope(AiTicketScope.FROM_DATE, from), null);

        // then
        assertThat(response.ticketScope()).isEqualTo(AiTicketScope.FROM_DATE);
        assertThat(response.ticketsFrom()).isEqualTo(from);
    }

    @Test
    @DisplayName("patch: пустое тело → 400")
    void patch_emptyRequest_throwsBadRequest() {

        // given
        // when / then
        assertThatThrownBy(() -> service.patch(PORTAL_ID, AiTestFixtures.patchRequestEmpty(), null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("ни одного поля");
    }

    @Test
    @DisplayName("patch: меняется только переданное поле, остальные сохраняются")
    void patch_displayNameOnly_updatesOnlyDisplayName() throws Exception {

        // given
        assistant.setSystemPrompt("исходный промт");

        // when
        AiAssistantResponse response = service.patch(PORTAL_ID, AiTestFixtures.patchRequest("Переименован"), null);

        // then
        assertThat(response.displayName()).isEqualTo("Переименован");
        assertThat(assistant.getBaseUrl()).isEqualTo(AiTestFixtures.BASE_URL);
        assertThat(assistant.getSystemPrompt()).isEqualTo("исходный промт");
        verify(settingsHistoryService).record(any(AiSettingsChangeCommand.class));
    }

    @Test
    @DisplayName("patch: только apiKey → сохраняется ключ, остальные поля не меняются")
    void patch_apiKeyOnly_savesKeyAndKeepsSettings() throws Exception {

        // given
        // when
        AiAssistantResponse response = service.patch(PORTAL_ID, AiTestFixtures.patchRequestWithApiKey("new-key"), null);

        // then
        verify(lifecycleService).saveApiKey(assistant, "new-key", ACTOR_ID);
        assertThat(response.displayName()).isEqualTo("ИИ-ассистент");
        verify(settingsHistoryService, never()).record(any(AiSettingsChangeCommand.class));
    }

    @Test
    @DisplayName("enable: делегирует жизненному циклу и возвращает обновлённые настройки")
    void enable_validAssistant_returnsEnabledResponse() throws Exception {

        // given
        assistant.setEnabled(true);
        when(lifecycleService.enable(PORTAL_ID, ACTOR_ID)).thenReturn(assistant);

        // when
        AiAssistantResponse response = service.enable(PORTAL_ID);

        // then
        assertThat(response.enabled()).isTrue();
        verify(lifecycleService).enable(PORTAL_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("disable: делегирует жизненному циклу и возвращает выключенные настройки")
    void disable_enabledAssistant_returnsDisabledResponse() throws Exception {

        // given
        when(lifecycleService.disable(PORTAL_ID, ACTOR_ID)).thenReturn(assistant);

        // when
        AiAssistantResponse response = service.disable(PORTAL_ID);

        // then
        assertThat(response.enabled()).isFalse();
        verify(lifecycleService).disable(PORTAL_ID, ACTOR_ID);
    }
}
