package com.ukhanov.realhelpdesk.core.ai.secret;

import java.util.Optional;

/**
 * Хранилище API-ключей провайдера ИИ-ассистента: отдельный ключ на портал.
 *
 * <p>
 * Ключ используется приложением при вызове модели и не возвращается через API никому. При передаче владения порталом и
 * при его удалении ключ удаляется — новый владелец вводит свой.
 * </p>
 */
public interface AiSecretStore {

    void saveApiKey(Long portalId, String apiKey);

    Optional<String> findApiKey(Long portalId);

    void deleteApiKey(Long portalId);
}
