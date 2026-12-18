package com.ukhanov.realhelpdesk.core.ai.secret;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Хранилище ключей в памяти процесса: тесты и локальный запуск без Vault. Ключи теряются при рестарте и не должны
 * использоваться в боевом окружении — о режиме предупреждает лог на старте.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "ai.secrets", name = "backend", havingValue = "memory")
public class InMemoryAiSecretStore implements AiSecretStore {

    private final Map<Long, String> apiKeys = new ConcurrentHashMap<>();

    public InMemoryAiSecretStore() {
        logger.warn("AI-ключи хранятся в памяти процесса (ai.secrets.backend=memory) — только для тестов");
    }

    @Override
    public void saveApiKey(Long portalId, String apiKey) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("apiKey не должен быть пустым");
        }
        apiKeys.put(portalId, apiKey);
    }

    @Override
    public Optional<String> findApiKey(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        return Optional.ofNullable(apiKeys.get(portalId));
    }

    @Override
    public void deleteApiKey(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        apiKeys.remove(portalId);
    }
}
