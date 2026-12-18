package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsHistoryModel;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiSettingsHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiActivityLogResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiSettingsHistoryResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("История настроек и журнал ИИ-ассистента (AiAssistantHistoryService)")
class AiAssistantHistoryServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;

    @Mock
    private AiSettingsHistoryService settingsHistoryService;
    @Mock
    private AiActivityLogService activityLogService;

    private AiAssistantHistoryService service;

    @BeforeEach
    void setUp() {
        service = new AiAssistantHistoryService(settingsHistoryService, activityLogService, new PaginationAdapter(),
                new AiAssistantMapperImpl());
    }

    @Test
    @DisplayName("getSettingsHistory: страница маппится в DTO, сортировка передаётся в запрос")
    void getSettingsHistory_validPage_mapsToResponse() {

        // given
        AiSettingsHistoryModel model = historyModel();
        when(settingsHistoryService.getPage(eq(PORTAL_ID), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(model), PageRequest.of(0, 10), 1));

        // when
        PageResponse<AiSettingsHistoryResponse> response = service.getSettingsHistory(PORTAL_ID, 0, 10, "changedAt",
                "desc");

        // then
        ArgumentCaptor<PageRequest> pageCaptor = ArgumentCaptor.forClass(PageRequest.class);
        verify(settingsHistoryService).getPage(eq(PORTAL_ID), pageCaptor.capture());
        assertThat(pageCaptor.getValue().getSort().getOrderFor("changedAt")).isNotNull();
        assertThat(response.content()).hasSize(1);
        AiSettingsHistoryResponse item = response.content().getFirst();
        assertThat(item.fieldName()).isEqualTo("apiKey");
        assertThat(item.oldValue()).isEqualTo("***");
        assertThat(item.newValue()).isNull();
        assertThat(response.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("getActivityLog: страница маппится в DTO с операцией и статусом")
    void getActivityLog_validPage_mapsToResponse() {

        // given
        AiActivityLogModel model = activityModel();
        when(activityLogService.getPage(eq(PORTAL_ID), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(model), PageRequest.of(0, 10), 1));

        // when
        PageResponse<AiActivityLogResponse> response = service.getActivityLog(PORTAL_ID, 0, 10, "createdAt", "asc");

        // then
        assertThat(response.content()).hasSize(1);
        AiActivityLogResponse item = response.content().getFirst();
        assertThat(item.operation()).isEqualTo(AiActivityOperation.ASSISTANT_ENABLED);
        assertThat(item.status()).isEqualTo(AiActivityStatus.SUCCESS);
        assertThat(item.model()).isEqualTo(AiTestFixtures.MODEL);
    }

    private AiSettingsHistoryModel historyModel() {
        AiSettingsHistoryModel model = new AiSettingsHistoryModel();
        model.setId(1L);
        model.setAssistantId(AiTestFixtures.ASSISTANT_ID);
        model.setPortalId(PORTAL_ID);
        model.setActorId(AiTestFixtures.ACTOR_ID);
        model.setFieldName("apiKey");
        model.setOldValue("***");
        model.setNewValue(null);
        model.setChangedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return model;
    }

    private AiActivityLogModel activityModel() {
        AiActivityLogModel model = new AiActivityLogModel();
        model.setId(2L);
        model.setAssistantId(AiTestFixtures.ASSISTANT_ID);
        model.setPortalId(PORTAL_ID);
        model.setActorId(AiTestFixtures.ACTOR_ID);
        model.setOperation(AiActivityOperation.ASSISTANT_ENABLED);
        model.setStatus(AiActivityStatus.SUCCESS);
        model.setModel(AiTestFixtures.MODEL);
        model.setCreatedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return model;
    }
}
