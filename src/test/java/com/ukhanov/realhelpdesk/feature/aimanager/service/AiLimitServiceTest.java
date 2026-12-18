package com.ukhanov.realhelpdesk.feature.aimanager.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.ukhanov.realhelpdesk.core.ai.metrics.AiMetrics;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Лимиты ИИ-ассистента (AiLimitService)")
class AiLimitServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;

    @Mock
    private AiActivityLogRepository activityLogRepository;
    @Mock
    private AiActivityLogService activityLogService;
    @Mock
    private AiNotificationHelper notificationHelper;

    private AiLimitService service;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() {
        service = new AiLimitService(activityLogRepository, activityLogService, notificationHelper,
                new AiMetrics(new SimpleMeterRegistry()));
        assistant = AiTestFixtures.validAssistant();
        when(activityLogRepository.countByPortalIdAndOperationsSince(eq(PORTAL_ID), any(), anyCollection()))
                .thenReturn(0L);
        when(activityLogRepository.countByPortalIdAndOperationSince(eq(PORTAL_ID), any(), any())).thenReturn(0L);
        when(activityLogRepository.sumTokensSince(eq(PORTAL_ID), any())).thenReturn(0L);
    }

    @Test
    @DisplayName("checkBeforeCall: в пределах лимитов → вызов разрешён без журнала и оповещений")
    void checkBeforeCall_withinLimits_doesNotThrow() throws Exception {

        // given
        // when
        service.checkBeforeCall(assistant, AiActivityOperation.ANALYSIS, ACTOR_ID);

        // then
        verify(activityLogService, never()).record(any());
        verify(notificationHelper, never()).publish(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("checkBeforeCall: исчерпан дневной лимит запросов → 403, журнал и оповещение")
    void checkBeforeCall_dailyRequestsExceeded_throwsForbidden() {

        // given
        when(activityLogRepository.countByPortalIdAndOperationsSince(eq(PORTAL_ID), any(), anyCollection()))
                .thenReturn(100L);

        // when / then
        assertLimitExceeded(AiActivityOperation.ANALYSIS, "дневной лимит запросов");
    }

    @Test
    @DisplayName("checkBeforeCall: исчерпан дневной лимит чата → 403")
    void checkBeforeCall_chatLimitExceeded_throwsForbidden() {

        // given
        when(activityLogRepository.countByPortalIdAndOperationSince(eq(PORTAL_ID), any(),
                eq(AiActivityOperation.CHAT))).thenReturn(50L);

        // when / then
        assertLimitExceeded(AiActivityOperation.CHAT, "лимит запросов чата");
    }

    @Test
    @DisplayName("checkBeforeCall: исчерпан дневной лимит пакетного анализа → 403")
    void checkBeforeCall_batchLimitExceeded_throwsForbidden() {

        // given
        when(activityLogRepository.countByPortalIdAndOperationSince(eq(PORTAL_ID), any(),
                eq(AiActivityOperation.BATCH_ANALYSIS))).thenReturn(10L);

        // when / then
        assertLimitExceeded(AiActivityOperation.BATCH_ANALYSIS, "лимит пакетного анализа");
    }

    @Test
    @DisplayName("checkBeforeCall: исчерпан дневной лимит токенов → 403")
    void checkBeforeCall_dailyTokensExceeded_throwsForbidden() {

        // given
        when(activityLogRepository.sumTokensSince(eq(PORTAL_ID), any())).thenReturn(100_000L);

        // when / then
        assertLimitExceeded(AiActivityOperation.ANALYSIS, "дневной лимит токенов");
    }

    @Test
    @DisplayName("checkBeforeCall: исчерпан месячный лимит токенов → 403")
    void checkBeforeCall_monthlyTokensExceeded_throwsForbidden() {

        // given
        when(activityLogRepository.sumTokensSince(eq(PORTAL_ID), any())).thenReturn(0L, 2_000_000L);

        // when / then
        assertLimitExceeded(AiActivityOperation.ANALYSIS, "месячный лимит токенов");
    }

    private void assertLimitExceeded(AiActivityOperation operation, String reason) {
        assertThatThrownBy(() -> service.checkBeforeCall(assistant, operation, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining(reason);
        ArgumentCaptor<AiActivityRecordCommand> command = ArgumentCaptor.forClass(AiActivityRecordCommand.class);
        verify(activityLogService).record(command.capture());
        assertThat(command.getValue().operation()).isEqualTo(AiActivityOperation.LIMIT_REACHED);
        assertThat(command.getValue().status()).isEqualTo(AiActivityStatus.CANCELLED);
        verify(notificationHelper).publish(eq(assistant), eq(NotificationEvent.AI_LIMIT_REACHED), eq(ACTOR_ID),
                isNull(), any());
    }
}
