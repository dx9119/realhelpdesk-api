package com.ukhanov.realhelpdesk.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientFactory;

/**
 * Тестовая фабрика ChatClient: реальный провайдер не подключается, модель отвечает фиксированным текстом.
 */
@Configuration
@Profile("test")
@ConditionalOnProperty(prefix = "ai.chat", name = "factory", havingValue = "fake")
public class FakeAiChatClientFactory {

    @Bean
    public AiChatClientFactory aiChatClientFactory() {
        ChatModel model = new FakeChatModel();
        return config -> ChatClient.builder(model).build();
    }
}
