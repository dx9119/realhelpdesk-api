package com.ukhanov.realhelpdesk.core.ai.client;

import org.springframework.ai.chat.client.ChatClient;

/**
 * Фабрика {@link ChatClient} для настроек портала. В бою создаёт OpenAI-совместимый клиент, в тестах подменяется
 * заглушкой, чтобы не ходить в сеть.
 */
public interface AiChatClientFactory {

    ChatClient create(AiChatClientConfig config);
}
