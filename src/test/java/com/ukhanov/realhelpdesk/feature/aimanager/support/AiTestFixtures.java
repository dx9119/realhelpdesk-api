package com.ukhanov.realhelpdesk.feature.aimanager.support;

import java.time.Instant;

import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiKnowledgeScope;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyMode;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.PatchAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.UpdateAiAssistantRequest;

/** Общие фикстуры тестов ИИ-ассистента: валидные настройки и DTO с дефолтами. */
public final class AiTestFixtures {

    public static final Long PORTAL_ID = 9L;
    public static final Long ACTOR_ID = 77L;
    public static final Long ASSISTANT_ID = 33L;
    public static final String BASE_URL = "https://api.openai.com/v1";
    public static final String MODEL = "gpt-4o-mini";

    private AiTestFixtures() {
    }

    public static AiAssistantModel validAssistant() {
        AiAssistantModel assistant = new AiAssistantModel();
        assistant.setId(ASSISTANT_ID);
        assistant.setPortalId(PORTAL_ID);
        assistant.setVersion(3);
        assistant.setBaseUrl(BASE_URL);
        assistant.setModel(MODEL);
        assistant.setApiKeySet(true);
        return assistant;
    }

    public static UpdateAiAssistantRequest updateRequest() {
        return updateRequest("ИИ-ассистент", null);
    }

    public static UpdateAiAssistantRequest updateRequest(String displayName, String apiKey) {
        return new UpdateAiAssistantRequest(displayName, BASE_URL, MODEL, 0.2, 1_000, 60, apiKey, null, null, null,
                null, null, AiReplyMode.DRAFT_ONLY, AiKnowledgeScope.PORTAL_AND_GLOBAL, AiTicketScope.ALL, null, false,
                true, false, false, true, false, false, 5, 8_000, 12_000, 4_000, 5_242_880L, 100, 100_000L,
                2_000_000L, 50, 10, 50, 1);
    }

    public static UpdateAiAssistantRequest updateRequestWithPrompt(String systemPrompt) {
        return new UpdateAiAssistantRequest("ИИ-ассистент", BASE_URL, MODEL, 0.2, 1_000, 60, null, systemPrompt, null,
                null, null, null, AiReplyMode.DRAFT_ONLY, AiKnowledgeScope.PORTAL_AND_GLOBAL, AiTicketScope.ALL, null,
                false, true, false, false, true, false, false, 5, 8_000, 12_000, 4_000, 5_242_880L, 100, 100_000L,
                2_000_000L, 50, 10, 50, 1);
    }

    public static UpdateAiAssistantRequest updateRequestWithTicketScope(AiTicketScope scope, Instant ticketsFrom) {
        return new UpdateAiAssistantRequest("ИИ-ассистент", BASE_URL, MODEL, 0.2, 1_000, 60, null, null, null, null,
                null, null, AiReplyMode.DRAFT_ONLY, AiKnowledgeScope.PORTAL_AND_GLOBAL, scope, ticketsFrom, false, true,
                false, false, true, false, false, 5, 8_000, 12_000, 4_000, 5_242_880L, 100, 100_000L, 2_000_000L, 50,
                10, 50, 1);
    }

    public static PatchAiAssistantRequest patchRequest(String displayName) {
        return new PatchAiAssistantRequest(displayName, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null);
    }

    public static PatchAiAssistantRequest patchRequestWithApiKey(String apiKey) {
        return new PatchAiAssistantRequest(null, null, null, null, null, null, apiKey, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    public static PatchAiAssistantRequest patchRequestEmpty() {
        return patchRequest(null);
    }
}
