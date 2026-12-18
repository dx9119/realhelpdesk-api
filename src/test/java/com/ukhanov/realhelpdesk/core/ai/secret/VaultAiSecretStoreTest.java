package com.ukhanov.realhelpdesk.core.ai.secret;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.vault.core.VaultKeyValueMetadataOperations;
import org.springframework.vault.core.VaultOperations;
import org.springframework.vault.core.VaultVersionedKeyValueOperations;
import org.springframework.vault.support.Versioned;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("VaultAiSecretStore: ключ на портал в KV v2")
class VaultAiSecretStoreTest {

    @Mock
    private ObjectProvider<VaultOperations> vaultOperationsProvider;
    @Mock
    private VaultOperations vaultOperations;
    @Mock
    private VaultVersionedKeyValueOperations kvOperations;
    @Mock
    private VaultKeyValueMetadataOperations metadataOperations;

    private VaultAiSecretStore store;

    @BeforeEach
    void setUp() {
        store = new VaultAiSecretStore(vaultOperationsProvider, new AiProperties());
    }

    @Test
    @DisplayName("Сохранение пишет ключ по пути secret/data/<prefix>/<portalId>/ai")
    void store_saveApiKey_writesPortalPath() {
        // given
        when(vaultOperationsProvider.getIfAvailable()).thenReturn(vaultOperations);
        when(vaultOperations.opsForVersionedKeyValue("secret")).thenReturn(kvOperations);

        // when
        store.saveApiKey(7L, "portal-key");

        // then
        verify(kvOperations).put("realhelpdesk/portals/7/ai", Map.of("apiKey", "portal-key"));
    }

    @Test
    @DisplayName("Чтение возвращает ключ из секрета портала")
    void store_findApiKey_returnsStoredKey() {
        // given
        when(vaultOperationsProvider.getIfAvailable()).thenReturn(vaultOperations);
        when(vaultOperations.opsForVersionedKeyValue("secret")).thenReturn(kvOperations);
        when(kvOperations.get("realhelpdesk/portals/7/ai"))
                .thenReturn(Versioned.create(Map.of("apiKey", "portal-key")));

        // when / then
        assertThat(store.findApiKey(7L)).contains("portal-key");
    }

    @Test
    @DisplayName("Отсутствующий секрет или пустой ключ дают Optional.empty")
    void store_findApiKey_returnsEmptyForMissing() {
        // given
        when(vaultOperationsProvider.getIfAvailable()).thenReturn(vaultOperations);
        when(vaultOperations.opsForVersionedKeyValue("secret")).thenReturn(kvOperations);
        when(kvOperations.get("realhelpdesk/portals/7/ai")).thenReturn(null);
        when(kvOperations.get("realhelpdesk/portals/8/ai")).thenReturn(Versioned.create(Map.of("apiKey", " ")));

        // when / then
        assertThat(store.findApiKey(7L)).isEmpty();
        assertThat(store.findApiKey(8L)).isEmpty();
    }

    @Test
    @DisplayName("Удаление удаляет метаданные секрета портала")
    void store_deleteApiKey_deletesMetadata() {
        // given
        when(vaultOperationsProvider.getIfAvailable()).thenReturn(vaultOperations);
        when(vaultOperations.opsForVersionedKeyValue("secret")).thenReturn(kvOperations);
        when(kvOperations.opsForKeyValueMetadata()).thenReturn(metadataOperations);

        // when
        store.deleteApiKey(7L);

        // then
        verify(metadataOperations).delete("realhelpdesk/portals/7/ai");
    }

    @Test
    @DisplayName("Без Vault-бина обращение к ключу падает с понятной ошибкой")
    void store_noVaultOperations_failsOnAccess() {
        // given
        when(vaultOperationsProvider.getIfAvailable()).thenReturn(null);

        // when / then
        assertThatThrownBy(() -> store.findApiKey(7L)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Vault недоступен");
    }
}
