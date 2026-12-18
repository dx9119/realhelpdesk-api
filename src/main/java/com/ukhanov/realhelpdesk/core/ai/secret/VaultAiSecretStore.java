package com.ukhanov.realhelpdesk.core.ai.secret;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.vault.core.VaultOperations;
import org.springframework.vault.support.Versioned;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Хранит API-ключи провайдера в Vault KV v2: путь {@code secret/data/<prefix>/<portalId>/ai}, поле {@code apiKey}.
 *
 * <p>
 * {@link VaultOperations} запрашивается лениво: в тестах и при {@code VAULT_ENABLED=false} Vault-бин не создаётся, и
 * ошибка должна возникать только при фактическом обращении к ключу, а не на старте контекста. Удаление — через
 * метаданные ({@code deleteMetadata}), чтобы не оставалось ни одной версии секрета.
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai.secrets", name = "backend", havingValue = "vault", matchIfMissing = true)
public class VaultAiSecretStore implements AiSecretStore {

    private static final String KV_MOUNT = "secret";
    private static final String API_KEY_FIELD = "apiKey";

    private final ObjectProvider<VaultOperations> vaultOperationsProvider;
    private final AiProperties aiProperties;

    @Override
    public void saveApiKey(Long portalId, String apiKey) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("apiKey не должен быть пустым");
        }
        operations().opsForVersionedKeyValue(KV_MOUNT).put(secretPath(portalId), Map.of(API_KEY_FIELD, apiKey));
        logger.info("API-ключ ИИ-ассистента портала {} сохранён в Vault", portalId);
    }

    @Override
    public Optional<String> findApiKey(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        Versioned<Map<String, Object>> secret = operations().opsForVersionedKeyValue(KV_MOUNT)
                .get(secretPath(portalId));
        if (secret == null || secret.getData() == null) {
            return Optional.empty();
        }
        Object value = secret.getData().get(API_KEY_FIELD);
        if (value instanceof String key && !key.isBlank()) {
            return Optional.of(key);
        }
        return Optional.empty();
    }

    @Override
    public void deleteApiKey(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        operations().opsForVersionedKeyValue(KV_MOUNT).opsForKeyValueMetadata().delete(secretPath(portalId));
        logger.info("API-ключ ИИ-ассистента портала {} удалён из Vault", portalId);
    }

    private String secretPath(Long portalId) {
        return aiProperties.getSecrets().getPathPrefix() + "/" + portalId + "/ai";
    }

    private VaultOperations operations() {
        VaultOperations operations = vaultOperationsProvider.getIfAvailable();
        if (operations == null) {
            throw new IllegalStateException(
                    "Vault недоступен: включите spring.cloud.vault.enabled или смените ai.secrets.backend");
        }
        return operations;
    }
}
