package com.ukhanov.realhelpdesk.core.ai.client;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AiChatClientConfig: валидация параметров провайдера портала")
class AiChatClientConfigTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Test
    @DisplayName("Корректные параметры создают конфигурацию")
    void config_validParameters_created() {
        // given / when
        AiChatClientConfig config = new AiChatClientConfig(" https://api.example.com/v1 ", "key", "model", 0.2, 1000,
                TIMEOUT);

        // then
        assertThat(config.baseUrl()).isEqualTo("https://api.example.com/v1");
        assertThat(config.apiKey()).isEqualTo("key");
        assertThat(config.model()).isEqualTo("model");
        assertThat(config.temperature()).isEqualTo(0.2);
        assertThat(config.maxTokens()).isEqualTo(1000);
        assertThat(config.timeout()).isEqualTo(TIMEOUT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "ftp://example.com", "file:///etc/passwd", "not-a-url", "https://"})
    @DisplayName("Небезопасный или некорректный baseUrl отклоняется")
    void config_invalidBaseUrl_rejected(String baseUrl) {
        // given / when / then
        assertThatThrownBy(() -> new AiChatClientConfig(baseUrl, "key", "model", 0.2, 1000, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("baseUrl");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    @DisplayName("Пустой apiKey отклоняется")
    void config_blankApiKey_rejected(String apiKey) {
        // given / when / then
        assertThatThrownBy(
                () -> new AiChatClientConfig("https://api.example.com/v1", apiKey, "model", 0.2, 1000, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("apiKey");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    @DisplayName("Пустая модель отклоняется")
    void config_blankModel_rejected(String model) {
        // given / when / then
        assertThatThrownBy(
                () -> new AiChatClientConfig("https://api.example.com/v1", "key", model, 0.2, 1000, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("model");
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 2.1})
    @DisplayName("Температура вне диапазона 0..2 отклоняется")
    void config_temperatureOutOfRange_rejected(double temperature) {
        // given / when / then
        assertThatThrownBy(() -> new AiChatClientConfig("https://api.example.com/v1", "key", "model", temperature,
                1000, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("temperature");
    }

    @Test
    @DisplayName("Неположительный maxTokens отклоняется")
    void config_nonPositiveMaxTokens_rejected() {
        // given / when / then
        assertThatThrownBy(
                () -> new AiChatClientConfig("https://api.example.com/v1", "key", "model", 0.2, 0, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxTokens");
    }

    @Test
    @DisplayName("Нулевой таймаут отклоняется")
    void config_zeroTimeout_rejected() {
        // given / when / then
        assertThatThrownBy(() -> new AiChatClientConfig("https://api.example.com/v1", "key", "model", 0.2, 1000,
                Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
    }
}
