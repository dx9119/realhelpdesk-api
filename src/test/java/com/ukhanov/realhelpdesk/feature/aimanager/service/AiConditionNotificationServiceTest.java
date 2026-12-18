package com.ukhanov.realhelpdesk.feature.aimanager.service;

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
import org.springframework.http.HttpStatus;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.portal.model.PortalModel;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Оповещения ИИ-ассистента по условиям правил (AiConditionNotificationService)")
class AiConditionNotificationServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;
    private static final Long TICKET_ID = 10L;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiNotificationRuleRepository ruleRepository;
    @Mock
    private AiLimitService limitService;
    @Mock
    private AiProviderClient providerClient;
    @Mock
    private KnowledgeBaseContextService knowledgeBaseContextService;
    @Mock
    private MessageDomainService messageDomainService;
    @Mock
    private TicketDomainService ticketDomainService;
    @Mock
    private AiActivityLogService activityLogService;
    @Mock
    private AiNotificationHelper notificationHelper;

    private AiConditionNotificationService service;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() throws Exception {
        service = new AiConditionNotificationService(assistantDomainService, ruleRepository, limitService,
                providerClient, new AiPromptBuilder(), knowledgeBaseContextService, messageDomainService,
                ticketDomainService, activityLogService, notificationHelper);
        assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.of(assistant));
        when(ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(PORTAL_ID))
                .thenReturn(List.of(rule("Эскалация", "Клиент раздражён")));
        when(ticketDomainService.findTicketById(TICKET_ID)).thenReturn(ticket());
        when(knowledgeBaseContextService.findContext(eq(PORTAL_ID), anyString(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(messageDomainService.getMessagesByTicketId(TICKET_ID)).thenReturn(List.of());
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiProviderClient.AiCallResult("TRIGGERED: клиент раздражён", 10, 5, 15, 70L));
        when(activityLogService.record(any())).thenReturn(logEntry());
    }

    @Test
    @DisplayName("evaluate: ассистент выключен → правила не проверяются")
    void evaluate_disabledAssistant_doesNothing() throws Exception {

        // given
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.empty());

        // when
        service.evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        verify(providerClient, never()).call(any(), anyString(), anyString(), any(), any());
        verify(notificationHelper, never()).publish(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("evaluate: правил нет → модель не вызывается")
    void evaluate_noRules_doesNotCallModel() throws Exception {

        // given
        when(ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(PORTAL_ID)).thenReturn(List.of());

        // when
        service.evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        verify(providerClient, never()).call(any(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("evaluate: модель ответила TRIGGERED → оповещение AI_CONDITION_TRIGGERED")
    void evaluate_triggered_publishesConditionNotification() throws Exception {

        // given
        // when
        service.evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        verify(notificationHelper).publish(assistant, NotificationEvent.AI_CONDITION_TRIGGERED, ACTOR_ID, TICKET_ID,
                "Условие «Эскалация» сработало для заявки #10");
        AiActivityRecordCommand command = recordedCommand();
        assertThat(command.operation()).isEqualTo(AiActivityOperation.NOTIFICATION);
        assertThat(command.status()).isEqualTo(AiActivityStatus.SUCCESS);
    }

    @Test
    @DisplayName("evaluate: модель ответила NOT_TRIGGERED → оповещения нет")
    void evaluate_notTriggered_doesNotPublish() throws Exception {

        // given
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiProviderClient.AiCallResult("NOT_TRIGGERED: условие не выполнено", 10, 5, 15, 70L));

        // when
        service.evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        verify(notificationHelper, never()).publish(eq(assistant), eq(NotificationEvent.AI_CONDITION_TRIGGERED),
                any(), any(), any());
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.SUCCESS);
    }

    @Test
    @DisplayName("evaluate: ошибка провайдера → 502, журнал FAILED и AI_ERROR")
    void evaluate_providerError_throwsAndNotifies() throws Exception {

        // given
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenThrow(AiAssistantException.providerError("сбой модели"));

        // when / then
        assertThatThrownBy(() -> service.evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        verify(notificationHelper).publish(eq(assistant), eq(NotificationEvent.AI_ERROR), eq(ACTOR_ID), eq(TICKET_ID),
                anyString());
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.FAILED);
    }

    private AiNotificationRuleModel rule(String name, String conditionPrompt) {
        AiNotificationRuleModel rule = new AiNotificationRuleModel();
        rule.setId(1L);
        rule.setAssistantId(AiTestFixtures.ASSISTANT_ID);
        rule.setPortalId(PORTAL_ID);
        rule.setName(name);
        rule.setConditionPrompt(conditionPrompt);
        rule.setEnabled(true);
        return rule;
    }

    private TicketModel ticket() {
        PortalModel portal = new PortalModel();
        portal.setId(PORTAL_ID);
        TicketModel model = new TicketModel();
        model.setId(TICKET_ID);
        model.setTitle("Не проходит оплата");
        model.setBody("Оплата отклонена");
        model.setPortal(portal);
        model.setCreatedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return model;
    }

    private AiActivityLogModel logEntry() {
        AiActivityLogModel model = new AiActivityLogModel();
        model.setId(55L);
        return model;
    }

    private AiActivityRecordCommand recordedCommand() {
        ArgumentCaptor<AiActivityRecordCommand> captor = ArgumentCaptor.forClass(AiActivityRecordCommand.class);
        verify(activityLogService, atLeastOnce()).record(captor.capture());
        return captor.getAllValues().getLast();
    }
}
