package com.ukhanov.realhelpdesk.feature.aimanager.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.http.HttpStatus;

import com.ukhanov.realhelpdesk.config.FakeAiChatClientFactory;
import com.ukhanov.realhelpdesk.config.FakeChatModel;
import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientFactory;
import com.ukhanov.realhelpdesk.core.ai.metrics.AiMetrics;
import com.ukhanov.realhelpdesk.core.ai.secret.InMemoryAiSecretStore;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.tck.TestObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistryAssert;

@DisplayName("Клиент провайдера ИИ (AiProviderClient)")
class AiProviderClientTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;

    private InMemoryAiSecretStore secretStore;
    private SimpleMeterRegistry meterRegistry;
    private TestObservationRegistry observationRegistry;
    private AiAssistantModel assistant;

    @BeforeEach
    void setUp() {
        secretStore = new InMemoryAiSecretStore();
        meterRegistry = new SimpleMeterRegistry();
        observationRegistry = TestObservationRegistry.create();
        assistant = AiTestFixtures.validAssistant();
    }

    @Test
    @DisplayName("call: ключ не сохранён → 400")
    void call_missingApiKey_throwsBadRequest() {

        // given
        AiProviderClient client = providerClient(new FakeAiChatClientFactory().aiChatClientFactory());

        // when / then
        assertThatThrownBy(() -> client.call(assistant, "system", "user", AiActivityOperation.ANALYSIS, null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("API-ключ")
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("call: небезопасная схема baseUrl → 400 и метрика ошибки config")
    void call_invalidBaseUrl_throwsBadRequestAndCountsError() {

        // given
        secretStore.saveApiKey(PORTAL_ID, "secret-key");
        assistant.setBaseUrl("ftp://provider.example.com/v1");
        AiProviderClient client = providerClient(new FakeAiChatClientFactory().aiChatClientFactory());

        // when / then
        assertThatThrownBy(() -> client.call(assistant, "system", "user", AiActivityOperation.ANALYSIS, null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("http");
        assertThat(meterRegistry.counter("ai.errors", "operation", "ANALYSIS", "reason", "config").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("call: успешный вызов возвращает текст и учитывает метрики")
    void call_successfulResponse_returnsContentAndMetrics() throws Exception {

        // given
        secretStore.saveApiKey(PORTAL_ID, "secret-key");
        AiProviderClient client = providerClient(new FakeAiChatClientFactory().aiChatClientFactory());

        // when
        AiProviderClient.AiCallResult result = client.call(assistant, "system", "user",
                AiActivityOperation.ANALYSIS, null);

        // then
        assertThat(result.content()).isEqualTo("fake-ai-response");
        assertThat(result.promptTokens()).isNotNull();
        assertThat(result.totalTokens()).isNotNull();
        assertThat(result.durationMs()).isGreaterThanOrEqualTo(0L);
        assertThat(meterRegistry.counter("ai.requests", "operation", "ANALYSIS", "status", "SUCCESS").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.get("ai.latency").tag("operation", "ANALYSIS").timer()).isNotNull();
    }

    @Test
    @DisplayName("call: ошибка модели → 502 и метрика provider")
    void call_providerFails_throwsProviderError() {

        // given
        secretStore.saveApiKey(PORTAL_ID, "secret-key");
        ChatModel failingModel = prompt -> {
            throw new IllegalStateException("provider unavailable");
        };
        AiChatClientFactory factory = config -> ChatClient.builder(failingModel).build();
        AiProviderClient client = providerClient(factory);

        // when / then
        assertThatThrownBy(() -> client.call(assistant, "system", "user", AiActivityOperation.CHAT, null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Провайдер ИИ вернул ошибку")
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(meterRegistry.counter("ai.errors", "operation", "CHAT", "reason", "provider").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.counter("ai.requests", "operation", "CHAT", "status", "FAILED").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("call: пустой ответ модели → 502, метрики provider и FAILED")
    void call_blankResponse_throwsProviderError() {

        // given
        secretStore.saveApiKey(PORTAL_ID, "secret-key");
        ChatModel blankModel = new FakeChatModel("   ");
        AiChatClientFactory factory = config -> ChatClient.builder(blankModel).build();
        AiProviderClient client = providerClient(factory);

        // when / then
        assertThatThrownBy(() -> client.call(assistant, "system", "user", AiActivityOperation.REPLY_GENERATED, null))
                .isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("пустой ответ")
                .extracting(e -> ((AiAssistantException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(meterRegistry.counter("ai.errors", "operation", "REPLY_GENERATED", "reason", "provider").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.counter("ai.requests", "operation", "REPLY_GENERATED", "status", "FAILED").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.find("ai.requests").tag("status", "SUCCESS").counter()).isNull();
    }

    @Test
    @DisplayName("call: создаёт спан с тегами portal.id и ticket.id")
    void call_successfulResponse_observesSpanWithPortalAndTicket() throws Exception {

        // given
        secretStore.saveApiKey(PORTAL_ID, "secret-key");
        AiProviderClient client = providerClient(new FakeAiChatClientFactory().aiChatClientFactory());

        // when
        client.call(assistant, "system", "user", AiActivityOperation.ANALYSIS, 42L);

        // then
        TestObservationRegistryAssert.assertThat(observationRegistry)
                .hasObservationWithNameEqualTo("ai.provider.call")
                .that()
                .hasBeenStarted()
                .hasBeenStopped()
                .hasLowCardinalityKeyValue("operation", "ANALYSIS")
                .hasHighCardinalityKeyValue("portal.id", String.valueOf(PORTAL_ID))
                .hasHighCardinalityKeyValue("ticket.id", "42");
    }

    private AiProviderClient providerClient(AiChatClientFactory factory) {
        return new AiProviderClient(factory, secretStore, new AiMetrics(meterRegistry),
                observationRegistry);
    }
}
