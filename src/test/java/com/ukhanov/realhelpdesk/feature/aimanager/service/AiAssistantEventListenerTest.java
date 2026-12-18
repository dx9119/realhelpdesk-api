package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;
import com.ukhanov.realhelpdesk.domain.ticket.event.MessageCreatedEvent;
import com.ukhanov.realhelpdesk.domain.ticket.event.TicketCreatedEvent;
import com.ukhanov.realhelpdesk.domain.ticket.event.TicketUpdatedEvent;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Фоновые реакции ИИ-ассистента на события заявок (AiAssistantEventListener)")
class AiAssistantEventListenerTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long TICKET_ID = 10L;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiAnalysisService analysisService;
    @Mock
    private AiConditionNotificationService conditionNotificationService;

    private AiAssistantEventListener listener;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() {
        listener = new AiAssistantEventListener(assistantDomainService, analysisService, conditionNotificationService);
        assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        when(assistantDomainService.findActiveByPortalId(PORTAL_ID)).thenReturn(Optional.of(assistant));
    }

    @Test
    @DisplayName("onMessageCreated: сообщение AI игнорируется (защита от цикла автоответа)")
    void onMessageCreated_aiMessage_doesNothing() throws Exception {

        // given
        MessageCreatedEvent event = new MessageCreatedEvent(1L, TICKET_ID, PORTAL_ID, null, MessageSenderType.AI,
                Instant.now());

        // when
        listener.onMessageCreated(event);

        // then
        verify(analysisService, never()).analyzeTicket(any(), any(), any());
        verify(conditionNotificationService, never()).evaluate(any(), any(), any());
    }

    @Test
    @DisplayName("onTicketCreated: выключенный ассистент → никаких действий")
    void onTicketCreated_disabledAssistant_doesNothing() throws Exception {

        // given
        assistant.setEnabled(false);
        TicketCreatedEvent event = new TicketCreatedEvent(TICKET_ID, PORTAL_ID, ACTOR_ID, Instant.now());

        // when
        listener.onTicketCreated(event);

        // then
        verify(analysisService, never()).analyzeTicket(any(), any(), any());
        verify(conditionNotificationService, never()).evaluate(any(), any(), any());
    }

    @Test
    @DisplayName("onTicketCreated: autoAnalyzeOnCreate → анализ и проверка условий")
    void onTicketCreated_autoAnalyzeEnabled_analyzesAndEvaluates() throws Exception {

        // given
        assistant.setAutoAnalyzeOnCreate(true);
        TicketCreatedEvent event = new TicketCreatedEvent(TICKET_ID, PORTAL_ID, ACTOR_ID, Instant.now());

        // when
        listener.onTicketCreated(event);

        // then
        verify(analysisService).analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID);
        verify(conditionNotificationService).evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("onTicketCreated: автоанализ выключен → только проверка условий")
    void onTicketCreated_autoAnalyzeDisabled_onlyEvaluates() throws Exception {

        // given
        TicketCreatedEvent event = new TicketCreatedEvent(TICKET_ID, PORTAL_ID, ACTOR_ID, Instant.now());

        // when
        listener.onTicketCreated(event);

        // then
        verify(analysisService, never()).analyzeTicket(any(), any(), any());
        verify(conditionNotificationService).evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("onMessageCreated: пользовательское сообщение при autoAnalyzeOnMessage → анализ и условия")
    void onMessageCreated_userMessage_analyzesAndEvaluates() throws Exception {

        // given
        assistant.setAutoAnalyzeOnMessage(true);
        MessageCreatedEvent event = new MessageCreatedEvent(1L, TICKET_ID, PORTAL_ID, ACTOR_ID,
                MessageSenderType.USER, Instant.now());

        // when
        listener.onMessageCreated(event);

        // then
        verify(analysisService).analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID);
        verify(conditionNotificationService).evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("onMessageCreated: ошибка автоанализа не мешает проверке условий")
    void onMessageCreated_analysisFails_stillEvaluatesConditions() throws Exception {

        // given
        assistant.setAutoAnalyzeOnMessage(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("сбой"))
                .when(analysisService)
                .analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID);
        MessageCreatedEvent event = new MessageCreatedEvent(1L, TICKET_ID, PORTAL_ID, ACTOR_ID,
                MessageSenderType.USER, Instant.now());

        // when
        listener.onMessageCreated(event);

        // then
        verify(conditionNotificationService).evaluate(PORTAL_ID, TICKET_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("onTicketUpdated: обновление заявки не запускает анализ, но проверяет условия")
    void onTicketUpdated_validEvent_onlyEvaluates() throws Exception {

        // given
        assistant.setAutoAnalyzeOnCreate(true);
        assistant.setAutoAnalyzeOnMessage(true);
        TicketUpdatedEvent event = new TicketUpdatedEvent(TICKET_ID, PORTAL_ID, ACTOR_ID, "status", Instant.now());

        // when
        listener.onTicketUpdated(event);

        // then
        verify(analysisService, never()).analyzeTicket(any(), any(), any());
        verify(conditionNotificationService).evaluate(eq(PORTAL_ID), eq(TICKET_ID), eq(ACTOR_ID));
    }
}
