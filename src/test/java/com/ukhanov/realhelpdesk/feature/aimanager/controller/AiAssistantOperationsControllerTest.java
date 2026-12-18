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
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatRole;
import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiBatchAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatMessageResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiChatResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAnalysisService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiChatService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiReplyDraftService;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("REST-контракт операций ИИ-ассистента (AiAssistantOperationsController)")
class AiAssistantOperationsControllerTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;
    private static final Long ACTOR_ID = AiTestFixtures.ACTOR_ID;
    private static final Long TICKET_ID = 10L;
    private static final Long DRAFT_ID = 7L;
    private static final String BASE_PATH = "/api/v1/portals/{portalId}/ai-assistant";

    @Mock
    private AiAnalysisService analysisService;
    @Mock
    private AiReplyDraftService replyDraftService;
    @Mock
    private AiChatService chatService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private MockMvcTester mockMvc;

    @BeforeEach
    void setUp() {
        AiAssistantOperationsController controller = new AiAssistantOperationsController(analysisService,
                replyDraftService, chatService, currentUserProvider);
        mockMvc = MockMvcTester.of(List.of(controller),
                builder -> builder
                        .setControllerAdvice(new GlobalExceptionHandler(), new InfrastructureExceptionHandler())
                        .build());
    }

    @Test
    @DisplayName("POST /analyze/tickets/{ticketId}: возвращает результат анализа")
    void analyzeTicket_valid_returns200Analysis() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(analysisService.analyzeTicket(PORTAL_ID, TICKET_ID, ACTOR_ID)).thenReturn(analysis());

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/analyze/tickets/{ticketId}", PORTAL_ID, TICKET_ID)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.analysisText").asString().isEqualTo("анализ");
    }

    @Test
    @DisplayName("POST /analyze/batch: возвращает результаты и пропущенные заявки")
    void batchAnalyze_valid_returns200Batch() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(analysisService.batchAnalyze(eq(PORTAL_ID), any(), eq(ACTOR_ID)))
                .thenReturn(new AiBatchAnalysisResponse(1, List.of(analysis()), List.of(11L)));

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/analyze/batch", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticketIds":[10]}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.analyzed").asNumber().isEqualTo(1);
        assertThat(result).bodyJson().extractingPath("$.skippedTicketIds[0]").asNumber().isEqualTo(11);
    }

    @Test
    @DisplayName("POST /analyze/range: без обязательных полей → 400")
    void analyzeRange_missingFields_returns400() {

        // given
        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/analyze/range", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("POST /analyze/range: корректный интервал → 200")
    void analyzeRange_valid_returns200Batch() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(analysisService.analyzeRange(eq(PORTAL_ID), any(), any(), eq(ACTOR_ID)))
                .thenReturn(new AiBatchAnalysisResponse(0, List.of(), List.of()));

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/analyze/range", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"from":"2026-12-18T00:00:00Z","to":"2026-12-19T00:00:00Z"}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.analyzed").asNumber().isEqualTo(0);
    }

    @Test
    @DisplayName("GET /analyses: возвращает пагинированную историю анализов")
    void getAnalyses_valid_returns200Page() {

        // given
        when(analysisService.getAnalyses(eq(PORTAL_ID), eq(TICKET_ID), any())).thenReturn(
                new PageResponse<>(List.of(analysis()), 0, 10, 1, 1, true));

        // when
        MvcTestResult result = mockMvc.get()
                .uri(BASE_PATH + "/analyses?ticketId=10", PORTAL_ID)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].analysisText").asString().isEqualTo("анализ");
    }

    @Test
    @DisplayName("POST /tickets/{ticketId}/reply-drafts: возвращает созданный черновик")
    void generateDraft_valid_returns200Draft() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(replyDraftService.generateDraft(PORTAL_ID, TICKET_ID, ACTOR_ID)).thenReturn(draft());

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/tickets/{ticketId}/reply-drafts", PORTAL_ID, TICKET_ID)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("GET /reply-drafts: возвращает пагинированный список черновиков")
    void getDrafts_valid_returns200Page() {

        // given
        when(replyDraftService.getDrafts(eq(PORTAL_ID), eq(null), eq(null), any())).thenReturn(
                new PageResponse<>(List.of(draft()), 0, 10, 1, 1, true));

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/reply-drafts", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].id").asNumber().isEqualTo(7);
    }

    @Test
    @DisplayName("PATCH /reply-drafts/{draftId}: пустой текст → 400")
    void updateDraft_blankText_returns400() {

        // given
        // when
        MvcTestResult result = mockMvc.patch()
                .uri(BASE_PATH + "/reply-drafts/{draftId}", PORTAL_ID, DRAFT_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"text":"   "}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("PATCH /reply-drafts/{draftId}: корректный текст → 200 со статусом EDITED")
    void updateDraft_valid_returns200Edited() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(replyDraftService.updateDraft(eq(PORTAL_ID), eq(DRAFT_ID), any(), eq(ACTOR_ID)))
                .thenReturn(draft(AiDraftStatus.EDITED));

        // when
        MvcTestResult result = mockMvc.patch()
                .uri(BASE_PATH + "/reply-drafts/{draftId}", PORTAL_ID, DRAFT_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"text":"исправленный текст"}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.status").asString().isEqualTo("EDITED");
    }

    @Test
    @DisplayName("POST /reply-drafts/{draftId}/send: ошибка домена → 409")
    void sendDraft_conflict_returns409() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(replyDraftService.sendDraft(PORTAL_ID, DRAFT_ID, ACTOR_ID))
                .thenThrow(AiAssistantException.conflict("Черновик уже обработан"));

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/reply-drafts/{draftId}/send", PORTAL_ID, DRAFT_ID)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /chat: пустое сообщение → 400")
    void chat_blankMessage_returns400() {

        // given
        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/chat", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message":"   "}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("POST /chat: корректный вопрос → 200 с ответом")
    void chat_valid_returns200Answer() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(chatService.chat(eq(PORTAL_ID), any(), eq(ACTOR_ID))).thenReturn(chatResponse());

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/chat", PORTAL_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message":"Как оформить возврат?"}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.answer").asString().isEqualTo("ответ модели");
    }

    @Test
    @DisplayName("GET /chat: возвращает историю чата портала")
    void getChatHistory_valid_returns200List() {

        // given
        when(chatService.getHistory(PORTAL_ID, null)).thenReturn(List.of(chatMessage()));

        // when
        MvcTestResult result = mockMvc.get().uri(BASE_PATH + "/chat", PORTAL_ID).exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].content").asString().isEqualTo("вопрос");
    }

    @Test
    @DisplayName("POST /tickets/{ticketId}/chat: возвращает ответ ассистента")
    void chatTicket_valid_returns200Answer() throws Exception {

        // given
        when(currentUserProvider.getCurrentUserId()).thenReturn(ACTOR_ID);
        when(chatService.chatTicket(eq(PORTAL_ID), eq(TICKET_ID), any(), eq(ACTOR_ID))).thenReturn(chatResponse());

        // when
        MvcTestResult result = mockMvc.post()
                .uri(BASE_PATH + "/tickets/{ticketId}/chat", PORTAL_ID, TICKET_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message":"Что дальше?"}
                        """)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.answer").asString().isEqualTo("ответ модели");
    }

    @Test
    @DisplayName("GET /tickets/{ticketId}/chat: возвращает историю чата заявки")
    void getTicketChatHistory_valid_returns200List() {

        // given
        when(chatService.getHistory(PORTAL_ID, TICKET_ID)).thenReturn(List.of(chatMessage()));

        // when
        MvcTestResult result = mockMvc.get()
                .uri(BASE_PATH + "/tickets/{ticketId}/chat", PORTAL_ID, TICKET_ID)
                .exchange();

        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].role").asString().isEqualTo("USER");
    }

    private AiAnalysisResponse analysis() {
        return new AiAnalysisResponse(1L, TICKET_ID, "анализ", "промт", ACTOR_ID,
                Instant.parse("2026-12-19T01:00:00Z"));
    }

    private AiReplyDraftResponse draft() {
        return draft(AiDraftStatus.DRAFT);
    }

    private AiReplyDraftResponse draft(AiDraftStatus status) {
        return new AiReplyDraftResponse(DRAFT_ID, TICKET_ID, null, "исходный текст", null, status, ACTOR_ID, null,
                null, 1, Instant.parse("2026-12-19T01:00:00Z"), Instant.parse("2026-12-19T01:00:00Z"));
    }

    private AiChatResponse chatResponse() {
        return new AiChatResponse(101L, 102L, "ответ модели", Instant.parse("2026-12-19T01:00:00Z"));
    }

    private AiChatMessageResponse chatMessage() {
        return new AiChatMessageResponse(1L, TICKET_ID, AiChatRole.USER, ACTOR_ID, "вопрос", null,
                Instant.parse("2026-12-19T01:00:00Z"));
    }
}
