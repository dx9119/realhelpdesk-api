package com.ukhanov.realhelpdesk.config;

import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Заглушка модели для тестов: не ходит в сеть и возвращает заданный текст. Подменяется через
 * {@link FakeAiChatClientFactory} в профиле {@code test}.
 */
public class FakeChatModel implements ChatModel {

    public static final String DEFAULT_RESPONSE = "fake-ai-response";

    private final String responseText;

    public FakeChatModel() {
        this(DEFAULT_RESPONSE);
    }

    public FakeChatModel(String responseText) {
        this.responseText = responseText;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(responseText))));
    }
}
