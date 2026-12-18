package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import com.ukhanov.realhelpdesk.core.mail.model.EmailTemplateId;
import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.mail.service.EmailDeliveryService;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageCriteria;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiReplyDraftRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.portal.model.PortalModel;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftUpdateRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;
import com.ukhanov.realhelpdesk.feature.notificationmanager.service.NotificationPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Черновики ответов ИИ-ассистента (AiReplyDraftService)")
class AiReplyDraftServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;
    private static final Long TICKET_ID = 10L;
    private static final Long DRAFT_ID = 7L;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiReplyDraftRepository draftRepository;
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
    @Mock
    private NotificationPublisher notificationPublisher;
    @Mock
    private EmailDeliveryService emailDeliveryService;

    private AiReplyDraftService service;
    private AiAssistantModel assistant;
    private TicketModel ticket;

    @BeforeEach
    void setUp() throws Exception {
        service = new AiReplyDraftService(assistantDomainService, draftRepository, limitService, providerClient,
                new AiPromptBuilder(), knowledgeBaseContextService, messageDomainService, ticketDomainService,
                activityLogService, notificationHelper, notificationPublisher, emailDeliveryService,
                new AiAssistantMapperImpl(), new PaginationAdapter());
        assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        ticket = ticket();
        when(assistantDomainService.getByPortalId(PORTAL_ID)).thenReturn(assistant);
        when(ticketDomainService.findTicketById(TICKET_ID)).thenReturn(ticket);
        when(knowledgeBaseContextService.findContext(eq(PORTAL_ID), anyString(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(messageDomainService.getMessagesByTicketId(TICKET_ID)).thenReturn(List.of());
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiProviderClient.AiCallResult("черновик ответа", 10, 5, 15, 100L));
        when(activityLogService.record(any())).thenReturn(logEntry());
        when(draftRepository.findByTicketIdAndStatusInAndIsDeletedFalse(eq(TICKET_ID), any())).thenReturn(List.of());
        when(draftRepository.save(any())).thenAnswer(invocation -> {
            AiReplyDraftModel model = invocation.getArgument(0);
            if (model.getId() == null) {
                model.setId(DRAFT_ID);
            }
            if (model.getCreatedAt() == null) {
                model.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
            }
            return model;
        });
    }

    @Test
    @DisplayName("generateDraft DRAFT_ONLY: создаёт черновик, отклоняет активные и оповещает AI_REPLY_SUGGESTED")
    void generateDraft_draftOnly_createsDraftAndNotifies() throws Exception {

        // given
        AiReplyDraftModel previous = new AiReplyDraftModel();
        previous.setId(3L);
        previous.setStatus(AiDraftStatus.DRAFT);
        when(draftRepository.findByTicketIdAndStatusInAndIsDeletedFalse(eq(TICKET_ID), any()))
                .thenReturn(List.of(previous));

        // when
        AiReplyDraftResponse response = service.generateDraft(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        assertThat(response.id()).isEqualTo(DRAFT_ID);
        assertThat(response.status()).isEqualTo(AiDraftStatus.DRAFT);
        assertThat(response.originalText()).isEqualTo("черновик ответа");
        assertThat(previous.getStatus()).isEqualTo(AiDraftStatus.REJECTED);
        verify(draftRepository).saveAll(List.of(previous));
        verify(notificationHelper).publish(assistant, NotificationEvent.AI_REPLY_SUGGESTED, ACTOR_ID, TICKET_ID,
                "ИИ-ассистент подготовил ответ на заявку #10");
    }

    @Test
    @DisplayName("generateDraft AUTO_SEND: черновик сразу отправляется как AI-сообщение")
    void generateDraft_autoSend_publishesMessage() throws Exception {

        // given
        assistant.setReplyMode(AiReplyMode.AUTO_SEND);
        when(messageDomainService.saveMessage(any())).thenAnswer(invocation -> {
            MessageModel message = invocation.getArgument(0);
            message.setId(88L);
            return message;
        });

        // when
        AiReplyDraftResponse response = service.generateDraft(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        assertThat(response.status()).isEqualTo(AiDraftStatus.SENT);
        assertThat(response.sentMessageId()).isEqualTo(88L);
        verify(messageDomainService).saveMessage(any());
        verify(notificationHelper).publish(assistant, NotificationEvent.AI_AUTO_REPLY_SENT, ACTOR_ID, TICKET_ID,
                "ИИ-ассистент отправил ответ в заявке #10");
    }

    @Test
    @DisplayName("generateDraft: выключенный ассистент → 400")
    void generateDraft_disabledAssistant_throwsBadRequest() {

        // given
        assistant.setEnabled(false);

        // when / then
        assertThatThrownBy(() -> service.generateDraft(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("выключен");
    }

    @Test
    @DisplayName("generateDraft: ошибка провайдера → 502, журнал FAILED и AI_ERROR")
    void generateDraft_providerError_recordsFailure() throws Exception {

        // given
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenThrow(AiAssistantException.providerError("сбой модели"));

        // when / then
        assertThatThrownBy(() -> service.generateDraft(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        verify(notificationHelper).publish(eq(assistant), eq(NotificationEvent.AI_ERROR), eq(ACTOR_ID), eq(TICKET_ID),
                anyString());
        verify(draftRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateDraft: сохраняет отредактированный текст и статус EDITED")
    void updateDraft_activeDraft_updatesText() throws Exception {

        // given
        AiReplyDraftModel draft = draft(AiDraftStatus.DRAFT);
        when(draftRepository.findByIdAndIsDeletedFalse(DRAFT_ID)).thenReturn(java.util.Optional.of(draft));

        // when
        AiReplyDraftResponse response = service.updateDraft(PORTAL_ID, DRAFT_ID,
                new AiReplyDraftUpdateRequest("исправленный текст"), ACTOR_ID);

        // then
        assertThat(response.editedText()).isEqualTo("исправленный текст");
        assertThat(response.status()).isEqualTo(AiDraftStatus.EDITED);
        assertThat(response.editedBy()).isEqualTo(ACTOR_ID);
    }

    @Test
    @DisplayName("updateDraft: черновик уже отправлен → 409")
    void updateDraft_alreadySent_throwsConflict() {

        // given
        AiReplyDraftModel draft = draft(AiDraftStatus.SENT);
        when(draftRepository.findByIdAndIsDeletedFalse(DRAFT_ID)).thenReturn(java.util.Optional.of(draft));

        // when / then
        assertThatThrownBy(() -> service.updateDraft(PORTAL_ID, DRAFT_ID, new AiReplyDraftUpdateRequest("текст"),
                ACTOR_ID)).isInstanceOf(AiAssistantException.class).hasMessageContaining("уже обработан");
    }

    @Test
    @DisplayName("updateDraft: черновик чужого портала → 404")
    void updateDraft_otherPortal_throwsNotFound() {

        // given
        AiReplyDraftModel draft = draft(AiDraftStatus.DRAFT);
        draft.setPortalId(999L);
        when(draftRepository.findByIdAndIsDeletedFalse(DRAFT_ID)).thenReturn(java.util.Optional.of(draft));

        // when / then
        assertThatThrownBy(() -> service.updateDraft(PORTAL_ID, DRAFT_ID, new AiReplyDraftUpdateRequest("текст"),
                ACTOR_ID)).isInstanceOf(AiAssistantException.class).hasMessageContaining("не найден в портале");
    }

    @Test
    @DisplayName("sendDraft: публикует сообщение AI, уведомляет автора заявки и помечает черновик SENT")
    void sendDraft_activeDraft_sendsMessageAndNotifiesAuthor() throws Exception {

        // given
        AiReplyDraftModel draft = draft(AiDraftStatus.EDITED);
        draft.setEditedText("отредактированный ответ");
        when(draftRepository.findByIdAndIsDeletedFalse(DRAFT_ID)).thenReturn(java.util.Optional.of(draft));
        when(messageDomainService.saveMessage(any())).thenAnswer(invocation -> {
            MessageModel message = invocation.getArgument(0);
            message.setId(88L);
            return message;
        });

        // when
        AiReplyDraftResponse response = service.sendDraft(PORTAL_ID, DRAFT_ID, ACTOR_ID);

        // then
        assertThat(response.status()).isEqualTo(AiDraftStatus.SENT);
        assertThat(response.sentMessageId()).isEqualTo(88L);
        verify(notificationPublisher).publishToUsers(any());
        verify(emailDeliveryService).sendUserNotification(eq("author@example.com"), eq(EmailTemplateId.TICKET_REPLY),
                ArgumentMatchers.<Map<String, Object>>any(), eq(NotificationEvent.NEW_MESSAGE), eq(5L));
        verify(notificationHelper).publish(assistant, NotificationEvent.AI_AUTO_REPLY_SENT, ACTOR_ID, TICKET_ID,
                "ИИ-ассистент отправил ответ в заявке #10");
    }

    @Test
    @DisplayName("sendDraft: отправляемое сообщение помечается как AI без автора-пользователя")
    void sendDraft_activeDraft_messageIsAiWithAssistant() throws Exception {

        // given
        AiReplyDraftModel draft = draft(AiDraftStatus.DRAFT);
        when(draftRepository.findByIdAndIsDeletedFalse(DRAFT_ID)).thenReturn(java.util.Optional.of(draft));
        org.mockito.ArgumentCaptor<MessageModel> captor = org.mockito.ArgumentCaptor.forClass(MessageModel.class);
        when(messageDomainService.saveMessage(captor.capture())).thenAnswer(invocation -> {
            MessageModel message = invocation.getArgument(0);
            message.setId(88L);
            return message;
        });

        // when
        service.sendDraft(PORTAL_ID, DRAFT_ID, ACTOR_ID);

        // then
        MessageModel saved = captor.getValue();
        assertThat(saved.getSenderType()).isEqualTo(MessageSenderType.AI);
        assertThat(saved.getAuthor()).isNull();
        assertThat(saved.getAiAssistant()).isSameAs(assistant);
        assertThat(saved.getMessageText()).isEqualTo("исходный ответ");
    }

    @Test
    @DisplayName("getDrafts: страница маппится в DTO с фильтром по статусу")
    void getDrafts_statusFilter_returnsMappedPage() {

        // given
        when(draftRepository.findByPortalIdAndStatusAndIsDeletedFalse(eq(PORTAL_ID), eq(AiDraftStatus.DRAFT),
                any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(draft(AiDraftStatus.DRAFT)), PageRequest.of(0, 10), 1));

        // when
        PageResponse<AiReplyDraftResponse> page = service.getDrafts(PORTAL_ID, null, AiDraftStatus.DRAFT,
                new PageCriteria(0, 10, "createdAt", "desc"));

        // then
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().status()).isEqualTo(AiDraftStatus.DRAFT);
    }

    private TicketModel ticket() {
        PortalModel portal = new PortalModel();
        portal.setId(PORTAL_ID);
        UserModel author = new UserModel();
        author.setId(5L);
        author.setEmail("author@example.com");
        TicketModel model = new TicketModel();
        model.setId(TICKET_ID);
        model.setTitle("Не проходит оплата");
        model.setBody("Оплата отклонена");
        model.setPortal(portal);
        model.setAuthor(author);
        model.setCreatedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return model;
    }

    private AiReplyDraftModel draft(AiDraftStatus status) {
        AiReplyDraftModel model = new AiReplyDraftModel();
        model.setId(DRAFT_ID);
        model.setPortalId(PORTAL_ID);
        model.setTicketId(TICKET_ID);
        model.setOriginalText("исходный ответ");
        model.setStatus(status);
        model.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
        return model;
    }

    private AiActivityLogModel logEntry() {
        AiActivityLogModel model = new AiActivityLogModel();
        model.setId(55L);
        return model;
    }
}
