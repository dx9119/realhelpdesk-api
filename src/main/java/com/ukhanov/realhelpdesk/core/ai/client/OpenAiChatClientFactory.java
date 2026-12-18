package com.ukhanov.realhelpdesk.core.ai.client;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * Создаёт клиент OpenAI-совместимого провайдера под конкретный портал.
 *
 * <p>
 * Стартер Spring AI не используется: его авто-конфигурация создаёт один бин на приложение, а провайдер у каждого
 * портала свой ({@code baseUrl}, ключ, модель). Ретраи отключены ({@code maxRetries=0}): ошибка провайдера фиксируется
 * в журнале и доводится до пользователей, повтор — их осознанное решение.
 * </p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai.chat", name = "factory", havingValue = "openai", matchIfMissing = true)
public class OpenAiChatClientFactory implements AiChatClientFactory {

    private final ObservationRegistry observationRegistry;
    private final MeterRegistry meterRegistry;

    @Override
    public ChatClient create(AiChatClientConfig config) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(config.baseUrl())
                .apiKey(config.apiKey())
                .model(config.model())
                .temperature(config.temperature())
                .maxTokens(config.maxTokens())
                .timeout(config.timeout())
                .maxRetries(0)
                .build();

        // Клиенты (sync/async) создаются из options: baseUrl, apiKey и таймауты берутся оттуда
        OpenAiChatModel model = OpenAiChatModel.builder()
                .options(options)
                .observationRegistry(observationRegistry)
                .meterRegistry(meterRegistry)
                .build();

        return ChatClient.builder(model).build();
    }
}
