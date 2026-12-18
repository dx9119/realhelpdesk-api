package com.ukhanov.realhelpdesk.core.ai.client;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

@DisplayName("OpenAiChatClientFactory: сборка ChatClient для OpenAI-совместимого провайдера")
class OpenAiChatClientFactoryTest {

    @Test
    @DisplayName("Фабрика создаёт ChatClient без сетевых вызовов")
    void factory_create_returnsChatClient() {
        // given
        OpenAiChatClientFactory factory = new OpenAiChatClientFactory(ObservationRegistry.create(),
                new SimpleMeterRegistry());
        AiChatClientConfig config = new AiChatClientConfig("https://api.example.com/v1", "test-key", "test-model", 0.2,
                1000, Duration.ofSeconds(30));

        // when
        ChatClient client = factory.create(config);

        // then
        assertThat(client).isNotNull();
    }
}
