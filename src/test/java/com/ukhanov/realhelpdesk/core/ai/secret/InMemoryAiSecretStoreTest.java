package com.ukhanov.realhelpdesk.core.ai.secret;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("InMemoryAiSecretStore: хранение ключей в памяти")
class InMemoryAiSecretStoreTest {

    private final InMemoryAiSecretStore store = new InMemoryAiSecretStore();

    @Test
    @DisplayName("Сохранённый ключ читается и удаляется")
    void store_savedKey_foundAndDeleted() {
        // given
        store.saveApiKey(7L, "portal-key");

        // when
        store.deleteApiKey(7L);

        // then
        assertThat(store.findApiKey(7L)).isEmpty();
        store.saveApiKey(7L, "portal-key");
        assertThat(store.findApiKey(7L)).contains("portal-key");
        assertThat(store.findApiKey(8L)).isEmpty();
    }

    @Test
    @DisplayName("Пустой ключ не сохраняется")
    void store_blankKey_rejected() {
        // given / when / then
        assertThatThrownBy(() -> store.saveApiKey(7L, " ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("null portalId отклоняется")
    void store_nullPortalId_rejected() {
        // given / when / then
        assertThatThrownBy(() -> store.findApiKey(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> store.deleteApiKey(null)).isInstanceOf(NullPointerException.class);
    }
}
