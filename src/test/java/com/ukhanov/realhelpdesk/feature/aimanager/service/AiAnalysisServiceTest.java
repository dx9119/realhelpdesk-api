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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageCriteria;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.TicketAiAnalysisRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.domain.knowledgedb.service.KnowledgeBaseContextService;
import com.ukhanov.realhelpdesk.domain.message.service.MessageDomainService;
import com.ukhanov.realhelpdesk.domain.portal.model.PortalModel;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.domain.ticket.service.TicketDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;
import com.ukhanov.realhelpdesk.feature.ticketmanager.exception.TicketException;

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
@DisplayName("Анализ заявок ИИ-ассистентом (AiAnalysisService)")
class AiAnalysisServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;
    private static final Long TICKET_ID = 10L;

    @Mock
    private AiAssistantDomainService assistantDomainService;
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
    private TicketAiAnalysisRepository analysisRepository;
    @Mock
    private AiActivityLogService activityLogService;
    @Mock
    private AiNotificationHelper notificationHelper;

    private AiAnalysisService service;
    private AiAssistantModel assistant;
    private TicketModel ticket;

    @BeforeEach
    void setUp() throws Exception {
        service = new AiAnalysisService(assistantDomainService, limitService, providerClient, new AiPromptBuilder(),
                knowledgeBaseContextService, messageDomainService, ticketDomainService, analysisRepository,
                activityLogService, notificationHelper, new AiAssistantMapperImpl(), new PaginationAdapter());
        assistant = AiTestFixtures.validAssistant();
        assistant.setEnabled(true);
        ticket = ticket(TICKET_ID, Instant.parse("2026-12-19T00:00:00Z"));
        when(assistantDomainService.getByPortalId(PORTAL_ID)).thenReturn(assistant);
        when(ticketDomainService.findTicketById(TICKET_ID)).thenReturn(ticket);
        when(knowledgeBaseContextService.findContext(eq(PORTAL_ID), anyString(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(messageDomainService.getMessagesByTicketId(TICKET_ID)).thenReturn(List.of());
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiProviderClient.AiCallResult("анализ готов", 10, 5, 15, 120L));
        when(activityLogService.record(any())).thenReturn(logEntry());
        when(analysisRepository.save(any())).thenAnswer(invocation -> {
            TicketAiAnalysisModel model = invocation.getArgument(0);
            model.setId(1L);
            model.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
            return model;
        });
    }

    @Test
    @DisplayName("analyzeTicket: успешный анализ сохраняется, пишется в журнал и оповещает пользователей")
    void analyzeTicket_success_savesAnalysisAndNotifies() throws Exception {

        // given
        // when
        AiAnalysisResponse response = service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID);

        // then
        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.ticketId()).isEqualTo(TICKET_ID);
        assertThat(response.analysisText()).isEqualTo("анализ готов");
        verify(notificationHelper).publish(assistant, NotificationEvent.AI_ANALYSIS_READY, ACTOR_ID, TICKET_ID,
                "Анализ заявки #10 готов");
        assertThat(recordedCommand().operation()).isEqualTo(AiActivityOperation.ANALYSIS);
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.SUCCESS);
    }

    @Test
    @DisplayName("analyzeTicket: выключенный ассистент → 400")
    void analyzeTicket_disabledAssistant_throwsBadRequest() {

        // given
        assistant.setEnabled(false);

        // when / then
        assertThatThrownBy(() -> service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("выключен");
    }

    @Test
    @DisplayName("analyzeTicket: заявка другого портала → 404")
    void analyzeTicket_ticketFromOtherPortal_throwsNotFound() throws Exception {

        // given
        PortalModel other = new PortalModel();
        other.setId(999L);
        ticket.setPortal(other);

        // when / then
        assertThatThrownBy(() -> service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не найдена в портале");
    }

    @Test
    @DisplayName("analyzeTicket: заявка не найдена → 404")
    void analyzeTicket_ticketMissing_throwsNotFound() throws Exception {

        // given
        when(ticketDomainService.findTicketById(TICKET_ID)).thenThrow(TicketException.notFound("нет"));

        // when / then
        assertThatThrownBy(() -> service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не найдена");
    }

    @Test
    @DisplayName("analyzeTicket: заявка вне области NEW_ONLY → 400")
    void analyzeTicket_outOfScope_throwsBadRequest() {

        // given
        assistant.setTicketScope(AiTicketScope.NEW_ONLY);
        assistant.setEnabledAt(Instant.parse("2026-12-20T00:00:00Z"));

        // when / then
        assertThatThrownBy(() -> service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("вне области анализа");
    }

    @Test
    @DisplayName("analyzeTicket: ошибка провайдера → 502, журнал FAILED и оповещение AI_ERROR")
    void analyzeTicket_providerError_recordsFailureAndNotifies() throws Exception {

        // given
        when(providerClient.call(any(), anyString(), anyString(), any(), any()))
                .thenThrow(AiAssistantException.providerError("сбой модели"));

        // when / then
        assertThatThrownBy(() -> service.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        verify(notificationHelper).publish(eq(assistant), eq(NotificationEvent.AI_ERROR), eq(ACTOR_ID), eq(TICKET_ID),
                anyString());
        assertThat(recordedCommand().status()).isEqualTo(AiActivityStatus.FAILED);
        assertThat(recordedCommand().errorMessage()).isEqualTo("сбой модели");
        verify(analysisRepository, never()).save(any());
    }

    @Test
    @DisplayName("batchAnalyze: список заявок — пропущенные и отсутствующие попадают в skippedTicketIds")
    void batchAnalyze_withMissingTicket_skipsItAndAnalyzesRest() throws Exception {

        // given
        when(ticketDomainService.findTicketById(11L)).thenThrow(TicketException.notFound("нет"));

        // when
        AiBatchAnalysisResponse response = service.batchAnalyze(PORTAL_ID,
                new AiBatchAnalysisRequest(List.of(TICKET_ID, 11L), null, null), ACTOR_ID);

        // then
        assertThat(response.analyzed()).isEqualTo(1);
        assertThat(response.results()).hasSize(1);
        assertThat(response.skippedTicketIds()).containsExactly(11L);
    }

    @Test
    @DisplayName("batchAnalyze: размер пакета больше maxBatchSize → 400")
    void batchAnalyze_packageTooLarge_throwsBadRequest() {

        // given
        assistant.setMaxBatchSize(1);

        // when / then
        assertThatThrownBy(() -> service.batchAnalyze(PORTAL_ID,
                new AiBatchAnalysisRequest(List.of(TICKET_ID, 11L), null, null), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("maxBatchSize");
    }

    @Test
    @DisplayName("batchAnalyze: нет списка и некорректный интервал → 400")
    void batchAnalyze_noIdsAndInvalidRange_throwsBadRequest() {

        // given
        Instant from = Instant.parse("2026-12-20T00:00:00Z");
        Instant to = Instant.parse("2026-12-19T00:00:00Z");

        // when / then
        assertThatThrownBy(() -> service.batchAnalyze(PORTAL_ID, new AiBatchAnalysisRequest(null, from, to), ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Укажите список заявок");
    }

    @Test
    @DisplayName("analyzeRange: некорректный интервал → 400")
    void analyzeRange_invalidInterval_throwsBadRequest() {

        // given
        Instant from = Instant.parse("2026-12-20T00:00:00Z");
        Instant to = Instant.parse("2026-12-19T00:00:00Z");

        // when / then
        assertThatThrownBy(() -> service.analyzeRange(PORTAL_ID, from, to, ACTOR_ID))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Интервал анализа задан неверно");
    }

    @Test
    @DisplayName("analyzeRange: заявки за интервал берутся из доменного сервиса и анализируются")
    void analyzeRange_validInterval_analyzesTicketsFromPeriod() throws Exception {

        // given
        Instant from = Instant.parse("2026-12-18T00:00:00Z");
        Instant to = Instant.parse("2026-12-19T12:00:00Z");
        when(ticketDomainService.getTicketsByPortalIdAndPeriod(PORTAL_ID, from, to)).thenReturn(List.of(ticket));

        // when
        AiBatchAnalysisResponse response = service.analyzeRange(PORTAL_ID, from, to, ACTOR_ID);

        // then
        assertThat(response.analyzed()).isEqualTo(1);
    }

    @Test
    @DisplayName("getAnalyses: страница маппится в DTO и фильтруется по заявке")
    void getAnalyses_withTicketFilter_returnsMappedPage() {

        // given
        TicketAiAnalysisModel model = new TicketAiAnalysisModel();
        model.setId(1L);
        model.setTicketId(TICKET_ID);
        model.setAnalysisText("текст");
        model.setCreatedAt(Instant.parse("2026-12-19T01:00:00Z"));
        when(analysisRepository.findByPortalIdAndTicketIdAndIsDeletedFalse(eq(PORTAL_ID), eq(TICKET_ID),
                any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(model), PageRequest.of(0, 10), 1));

        // when
        PageResponse<AiAnalysisResponse> page = service.getAnalyses(PORTAL_ID, TICKET_ID,
                new PageCriteria(0, 10, "createdAt", "desc"));

        // then
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().analysisText()).isEqualTo("текст");
    }

    private TicketModel ticket(Long id, Instant createdAt) {
        PortalModel portal = new PortalModel();
        portal.setId(PORTAL_ID);
        TicketModel model = new TicketModel();
        model.setId(id);
        model.setTitle("Не проходит оплата");
        model.setBody("Оплата отклонена");
        model.setPortal(portal);
        model.setCreatedAt(createdAt);
        return model;
    }

    private AiActivityLogModel logEntry() {
        AiActivityLogModel model = new AiActivityLogModel();
        model.setId(55L);
        return model;
    }

    private AiActivityRecordCommand recordedCommand() {
        ArgumentCaptor<AiActivityRecordCommand> captor = ArgumentCaptor.forClass(AiActivityRecordCommand.class);
        verify(activityLogService, org.mockito.Mockito.atLeastOnce()).record(captor.capture());
        return captor.getAllValues().getLast();
    }
}
