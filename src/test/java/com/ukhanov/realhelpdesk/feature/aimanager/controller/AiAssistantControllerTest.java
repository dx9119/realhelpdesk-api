package com.ukhanov.realhelpdesk.feature.aimanager.controller;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.ukhanov.realhelpdesk.core.exception.GlobalExceptionHandler;
import com.ukhanov.realhelpdesk.core.exception.InfrastructureExceptionHandler;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiActivityLogResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAssistantResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRulesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiSettingsHistoryResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAssistantHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAssistantSettingsService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiNotificationPreferenceService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiNotificationRuleService;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("REST-контракт настроек ИИ-ассистента (AiAssistantController)")
class AiAssistantControllerTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final String BASE_PATH = "/api/v1/portals/{portalId}/ai-assistant";

    @Mock
    private AiAssistantSettingsService settingsService;
    @Mock
    private AiAssistantHistoryService historyService;
    @Mock
    private AiNotificationRuleService ruleService;
    @Mock
    private AiNotificationPreferenceService preferenceService;

    private MockMvcTester mockMvc;
    private final AiAssistantMapperImpl mapper = new AiAssistantMapperImpl();

    @BeforeEach
    void setUp() {
        AiAssistantController controller = new AiAssistantController(settingsService, historyService, ruleService,
                preferenceService);
        mockMvc = MockMvcTester.of(List.of(controller),
                builder -> builder
                        .setControllerAdvice(new GlobalExceptionHandler(), new InfrastructureExceptionHandler())
                        .build());
    }

    @Test
    @DisplayName("GET /: возвращает настройки и ETag версии")
    void getAssistant_existing_returns200WithEtag() {

        // given
        AiAssistantResponse response = mapper.toResponse(AiTestFixtures.validAssistant());
        when(settingsService.get(PORTAL_ID)).thenReturn(response);

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH, PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasHeader("ETag", "\"ai-assistant-3\"");
        assertThat(result).bodyJson().extractingPath("$.portalId").asNumber().isEqualTo(9);
        assertThat(result).bodyJson().extractingPath("$.apiKeySet").asBoolean().isTrue();
    }

    @Test
    @DisplayName("PUT /: неполное тело → 400")
    void replaceAssistant_invalidBody_returns400() {

        // given
        // when
        MvcTestResult result = mockMvc.put()
                .uri(BASE_PATH, PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("PATCH /: устаревший If-Match → 412")
    void patchAssistant_staleIfMatch_returns412() throws Exception {

        // given
        when(settingsService.patch(eq(PORTAL_ID), any(), any()))
                .thenThrow(AiAssistantException.preconditionFailed("данные устарели"));

        // when
        MvcTestResult result = mockMvc.patch()
                .uri(BASE_PATH, PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .header("If-Match", "\"ai-assistant-1\"")
                .content("""
                        {"displayName":"Новый"}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.PRECONDITION_FAILED);
    }

    @Test
    @DisplayName("POST /enable: включает ассистента и возвращает ETag")
    void enableAssistant_valid_returns200WithEnabled() throws Exception {

        // given
        AiAssistantModel assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        when(settingsService.enable(PORTAL_ID)).thenReturn(mapper.toResponse(assistant));

        // when
        MvcTestResult result = mockMvc.post().uri(BASE_PATH + "/enable", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasHeader("ETag", "\"ai-assistant-3\"");
        assertThat(result).bodyJson().extractingPath("$.enabled").asBoolean().isTrue();
    }

    @Test
    @DisplayName("GET /settings-history: возвращает пагинированную историю")
    void getSettingsHistory_valid_returns200Page() {

        // given
        PageResponse<AiSettingsHistoryResponse> page = new PageResponse<>(
                List.of(new AiSettingsHistoryResponse(1L, AiTestFixtures.ACTOR_ID, "apiKey", null, "***",
                        Instant.parse("2026-12-19T00:00:00Z"))),
                0, 10, 1, 1, true);
        when(historyService.getSettingsHistory(PORTAL_ID, 0, 10, "changedAt", "desc")).thenReturn(page);

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/settings-history", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].fieldName").asString().isEqualTo("apiKey");
        assertThat(result).bodyJson().extractingPath("$.content[0].newValue").asString().isEqualTo("***");
    }

    @Test
    @DisplayName("GET /activity-log: возвращает журнал операций")
    void getActivityLog_valid_returns200Page() {

        // given
        PageResponse<AiActivityLogResponse> page = new PageResponse<>(
                List.of(new AiActivityLogResponse(2L, AiTestFixtures.ACTOR_ID, AiActivityOperation.ASSISTANT_ENABLED,
                        null, null, null, null, AiTestFixtures.MODEL, null, null, null, null, null, null, null, null,
                        Instant.parse("2026-12-19T00:00:00Z"))),
                0, 10, 1, 1, true);
        when(historyService.getActivityLog(PORTAL_ID, 0, 10, "createdAt", "desc")).thenReturn(page);

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/activity-log", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson()
                .extractingPath("$.content[0].operation")
                .asString()
                .isEqualTo("ASSISTANT_ENABLED");
    }

    @Test
    @DisplayName("GET /notification-rules: возвращает правила")
    void getNotificationRules_existing_returns200List() {

        // given
        when(ruleService.getRules(PORTAL_ID)).thenReturn(List
                .of(new AiNotificationRuleResponse(1L, "Эскалация", "Если клиент ругается", true, Instant.now())));

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/notification-rules", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].name").asString().isEqualTo("Эскалация");
    }

    @Test
    @DisplayName("PUT /notification-rules: заменяет правила и возвращает список")
    void replaceNotificationRules_valid_returns200List() throws Exception {

        // given
        when(ruleService.replaceRules(eq(PORTAL_ID), any(AiNotificationRulesRequest.class))).thenReturn(List
                .of(new AiNotificationRuleResponse(1L, "Новое", "Условие", true, Instant.now())));

        // when
        MvcTestResult result = mockMvc.put()
                .uri(BASE_PATH + "/notification-rules", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"rules":[{"name":"Новое","conditionPrompt":"Условие","enabled":true}]}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].name").asString().isEqualTo("Новое");
    }

    @Test
    @DisplayName("GET /notification-preferences: возвращает персональные настройки")
    void getNotificationPreferences_valid_returns200List() {

        // given
        when(preferenceService.getPreferences(PORTAL_ID)).thenReturn(List.of(new AiNotificationPreferenceResponse(
                NotificationEvent.AI_ERROR, true, false)));

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/notification-preferences", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].event").asString().isEqualTo("AI_ERROR");
        assertThat(result).bodyJson().extractingPath("$[0].emailEnabled").asBoolean().isFalse();
    }
}
