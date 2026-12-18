package com.ukhanov.realhelpdesk.config;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientConfig;
import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientFactory;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FakeAiChatClientFactory: заглушка модели в тестах")
class FakeAiChatClientFactoryTest {

    @Test
    @DisplayName("ChatClient отвечает фиксированным текстом без сети")
    void fake_chatClient_returnsFixedResponse() {
        // given
        AiChatClientFactory factory = new FakeAiChatClientFactory().aiChatClientFactory();
        AiChatClientConfig config = new AiChatClientConfig("http://localhost:1/v1", "test-key", "test-model", 0.2,
                1000, Duration.ofSeconds(1));

        // when
        ChatClient client = factory.create(config);
        String content = client.prompt().user("hello").call().content();

        // then
        assertThat(content).isEqualTo(FakeChatModel.DEFAULT_RESPONSE);
    }
}
