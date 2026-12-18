package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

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
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatMessageModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatRole;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiChatMessageRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.portal.model.PortalModel;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatMessageResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatResponse;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Чат с ИИ-ассистентом (AiChatService)")
class AiChatServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;
    private static final Long TICKET_ID = 10L;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiChatMessageRepository chatMessageRepository;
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

    private AiChatService service;
    private AiAssistantModel assistant;
    private TicketModel ticket;

    @BeforeEach
    void setUp() throws Exception {
        service = new AiChatService(assistantDomainService, chatMessageRepository, limitService, providerClient,
                new AiPromptBuilder(), knowledgeBaseContextService, messageDomainService, ticketDomainService,
                activityLogService, notificationHelper);
        assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        ticket = ticket();
        when(assistantDomainService.getByPortalId(PORTAL_ID)).thenReturn(assistant);
        when(ticketDomainService.findTicketById(TICKET_ID)).thenReturn(ticket);
        when(knowledgeBaseContextService.findContext(eq(PORTAL_ID), anyString(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(messageDomainService.getMessagesByTicketId(TICKET_ID)).thenReturn(List.of());
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiProviderClient.AiCallResult("ответ модели", 10, 5, 15, 80L));
        when(activityLogService.record(any())).thenReturn(logEntry());
        when(chatMessageRepository.findByPortalIdAndTicketIdIsNullAndIsDeletedFalseOrderByCreatedAtAsc(PORTAL_ID))
                .thenReturn(List.of());
        when(chatMessageRepository.findByTicketIdAndIsDeletedFalseOrderByCreatedAtAsc(TICKET_ID))
                .thenReturn(List.of());
        AtomicLong ids = new AtomicLong(100L);
        when(chatMessageRepository.save(any())).thenAnswer(invocation -> {
            AiChatMessageModel message = invocation.getArgument(0);
            message.setId(ids.incrementAndGet());
            message.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
            return message;
        });
    }

    @Test
    @DisplayName("chat: сохраняет вопрос пользователя и ответ ассистента, пишет журнал CHAT")
    void chat_portalChat_savesBothMessagesAndLogs() throws Exception {

        // given
        // when
        AiChatResponse response = service.chat(PORTAL_ID, new AiChatRequest("Как оформить возврат?"), ACTOR_ID);

        // then
        assertThat(response.answer()).isEqualTo("ответ модели");
        assertThat(response.userMessageId()).isEqualTo(101L);
        assertThat(response.assistantMessageId()).isEqualTo(102L);
        ArgumentCaptor<AiChatMessageModel> captor = ArgumentCaptor.forClass(AiChatMessageModel.class);
        verify(chatMessageRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(0).getRole()).isEqualTo(AiChatRole.USER);
        assertThat(captor.getAllValues().get(0).getAuthorUserId()).isEqualTo(ACTOR_ID);
        assertThat(captor.getAllValues().get(1).getRole()).isEqualTo(AiChatRole.ASSISTANT);
        assertThat(captor.getAllValues().get(1).getActivityLogId()).isEqualTo(55L);
        assertThat(recordedCommand().operation()).isEqualTo(AiActivityOperation.CHAT);
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.SUCCESS);
    }

    @Test
    @DisplayName("chat: выключенный ассистент → 400")
    void chat_disabledAssistant_throwsBadRequest() {

        // given
        assistant.setEnabled(false);

        // when / then
        assertThatThrownBy(() -> service.chat(PORTAL_ID, new AiChatRequest("вопрос"), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("выключен");
    }

    @Test
    @DisplayName("chat: чат отключён в настройках → 400")
    void chat_chatDisabled_throwsBadRequest() {

        // given
        assistant.setAllowChat(false);

        // when / then
        assertThatThrownBy(() -> service.chat(PORTAL_ID, new AiChatRequest("вопрос"), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Чат с ИИ-ассистентом отключён");
    }

    @Test
    @DisplayName("chatTicket: сохраняет сообщения с привязкой к заявке и получает контекст заявки")
    void chatTicket_validTicket_savesTicketMessages() throws Exception {

        // given
        // when
        AiChatResponse response = service.chatTicket(PORTAL_ID, TICKET_ID, new AiChatRequest("Что дальше?"),
                ACTOR_ID);

        // then
        assertThat(response.answer()).isEqualTo("ответ модели");
        ArgumentCaptor<AiChatMessageModel> captor = ArgumentCaptor.forClass(AiChatMessageModel.class);
        verify(chatMessageRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allMatch(message -> TICKET_ID.equals(message.getTicketId()));
        verify(messageDomainService).getMessagesByTicketId(TICKET_ID);
    }

    @Test
    @DisplayName("chatTicket: заявка другого портала → 404")
    void chatTicket_otherPortal_throwsNotFound() {

        // given
        PortalModel other = new PortalModel();
        other.setId(999L);
        ticket.setPortal(other);

        // when / then
        assertThatThrownBy(() -> service.chatTicket(PORTAL_ID, TICKET_ID, new AiChatRequest("вопрос"), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не найдена в портале");
    }

    @Test
    @DisplayName("chat: ошибка провайдера → 502, журнал FAILED и AI_ERROR")
    void chat_providerError_recordsFailureAndNotifies() throws Exception {

        // given
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenThrow(AiAssistantException.providerError("сбой модели"));

        // when / then
        assertThatThrownBy(() -> service.chat(PORTAL_ID, new AiChatRequest("вопрос"), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        verify(notificationHelper).publish(eq(assistant), eq(NotificationEvent.AI_ERROR), eq(ACTOR_ID), eq(null),
                anyString());
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.FAILED);
    }

    @Test
    @DisplayName("getHistory: история портала и заявки маппится в DTO")
    void getHistory_existingMessages_returnsResponses() {

        // given
        AiChatMessageModel message = new AiChatMessageModel();
        message.setId(1L);
        message.setTicketId(TICKET_ID);
        message.setRole(AiChatRole.USER);
        message.setAuthorUserId(ACTOR_ID);
        message.setContent("вопрос");
        message.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
        when(chatMessageRepository.findByTicketIdAndIsDeletedFalseOrderByCreatedAtAsc(TICKET_ID))
                .thenReturn(List.of(message));

        // when
        List<AiChatMessageResponse> history = service.getHistory(PORTAL_ID, TICKET_ID);

        // then
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().content()).isEqualTo("вопрос");
        assertThat(history.getFirst().role()).isEqualTo(AiChatRole.USER);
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
