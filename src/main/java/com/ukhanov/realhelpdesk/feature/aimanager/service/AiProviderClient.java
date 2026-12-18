package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Duration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientConfig;
import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientFactory;
import com.ukhanov.realhelpdesk.core.ai.metrics.AiMetrics;
import com.ukhanov.realhelpdesk.core.ai.secret.AiSecretStore;
import com.ukhanov.realhelpdesk.core.exception.SafeSideEffectExecutor;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Вызов OpenAI-совместимого провайдера для портала: достаёт ключ из хранилища секретов, создаёт клиент с параметрами
 * агента и возвращает текст ответа с токенами и длительностью. Ключ не логируется; ошибка провайдера переводится в 502
 * с метрикой, чтобы вызывающий мог записать её в журнал.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AiProviderClient {

    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final String OBSERVATION_NAME = "ai.provider.call";

    private final AiChatClientFactory chatClientFactory;
    private final AiSecretStore secretStore;
    private final AiMetrics metrics;
    private final ObservationRegistry observationRegistry;

    public AiCallResult call(AiAssistantModel assistant, String systemPrompt, String userPrompt,
            AiActivityOperation operation, Long ticketId) throws AiAssistantException {
        Observation observation = startObservation(assistant, operation, ticketId);
        try {
            return callInternal(assistant, systemPrompt, userPrompt, operation);
        } catch (AiAssistantException e) {
            observation.error(e);
            throw e;
        } finally {
            observation.stop();
        }
    }

    private Observation startObservation(AiAssistantModel assistant, AiActivityOperation operation, Long ticketId) {
        Observation observation = Observation.createNotStarted(OBSERVATION_NAME, observationRegistry)
                .lowCardinalityKeyValue("operation", operation == null ? "UNKNOWN" : operation.name());
        if (assistant.getPortalId() != null) {
            observation.highCardinalityKeyValue("portal.id", String.valueOf(assistant.getPortalId()));
        }
        if (ticketId != null) {
            observation.highCardinalityKeyValue("ticket.id", String.valueOf(ticketId));
        }
        return observation.start();
    }

    private AiCallResult callInternal(AiAssistantModel assistant, String systemPrompt, String userPrompt,
            AiActivityOperation operation) throws AiAssistantException {
        String apiKey = secretStore.findApiKey(assistant.getPortalId())
                .orElseThrow(() -> AiAssistantException.badRequest("API-ключ провайдера не найден — сохраните ключ"));
        AiChatClientConfig config;
        try {
            config = new AiChatClientConfig(assistant.getBaseUrl(), apiKey, assistant.getModel(),
                    assistant.getTemperature(), assistant.getMaxTokens(),
                    Duration.ofSeconds(assistant.getTimeoutSeconds()));
        } catch (IllegalArgumentException e) {
            metrics.error(operation, "config");
            throw AiAssistantException.badRequest(e.getMessage());
        }
        ChatClient client = chatClientFactory.create(config);
        long started = System.nanoTime();
        CallOutcome outcome = SafeSideEffectExecutor.callSafely(
                () -> new CallOutcome(execute(client, systemPrompt, userPrompt, operation, started), null),
                e -> {
                    logger.warn("Ошибка провайдера ИИ портала {}: {}", assistant.getPortalId(), e.getMessage());
                    return new CallOutcome(null, e.getMessage());
                });
        if (outcome.result() == null) {
            metrics.request(operation, AiActivityStatus.FAILED);
            metrics.error(operation, "provider");
            throw AiAssistantException.providerError("Провайдер ИИ вернул ошибку: " + outcome.error());
        }
        AiCallResult result = outcome.result();
        if (result.content() == null || result.content().isBlank()) {
            // Модель с reasoning может исчерпать maxTokens на рассуждения и вернуть пустой content.
            metrics.request(operation, AiActivityStatus.FAILED);
            metrics.error(operation, "provider");
            throw AiAssistantException.providerError("Провайдер ИИ вернул пустой ответ");
        }
        metrics.request(operation, AiActivityStatus.SUCCESS);
        metrics.latency(operation, result.durationMs());
        metrics.tokens(operation, result.promptTokens(), result.completionTokens());
        return result;
    }

    private AiCallResult execute(ChatClient client, String systemPrompt, String userPrompt,
            AiActivityOperation operation, long started) {
        ChatResponse response = client.prompt().system(systemPrompt).user(userPrompt).call().chatResponse();
        long durationMs = (System.nanoTime() - started) / NANOS_PER_MILLI;
        String content = response == null || response.getResult() == null
                || response.getResult().getOutput() == null ? null : response.getResult().getOutput().getText();
        Usage usage = response == null || response.getMetadata() == null ? null : response.getMetadata().getUsage();
        Integer promptTokens = usage == null ? null : usage.getPromptTokens();
        Integer completionTokens = usage == null ? null : usage.getCompletionTokens();
        Integer totalTokens = usage == null ? null : usage.getTotalTokens();
        return new AiCallResult(content == null ? "" : content, promptTokens, completionTokens, totalTokens,
                durationMs);
    }

    /** Результат вызова модели: текст ответа, токены и длительность. */
    public record AiCallResult(String content, Integer promptTokens, Integer completionTokens, Integer totalTokens,
            long durationMs) {
    }

    private record CallOutcome(AiCallResult result, String error) {
    }
}
