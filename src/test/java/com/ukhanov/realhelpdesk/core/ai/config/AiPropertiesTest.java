package com.ukhanov.realhelpdesk.core.ai.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AiProperties: дефолты и валидация настроек ИИ-ассистента")
class AiPropertiesTest {

    @Test
    @DisplayName("Дефолтные значения проходят валидацию")
    void defaults_defaultValues_passValidation() {
        // given
        AiProperties properties = new AiProperties();

        // when
        properties.validate();

        // then
        assertThat(properties.getSecrets().getBackend()).isEqualTo("vault");
        assertThat(properties.getChat().getFactory()).isEqualTo("openai");
        assertThat(properties.getDefaults().getDailyRequests()).isEqualTo(100);
        assertThat(properties.getDefaults().getMaxArticles()).isEqualTo(5);
    }

    @Test
    @DisplayName("max-size пула меньше core-size — ошибка конфигурации")
    void executor_maxSizeBelowCoreSize_fails() {
        // given
        AiProperties properties = new AiProperties();
        properties.getExecutor().setCoreSize(4);
        properties.getExecutor().setMaxSize(2);

        // when / then
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai.executor.max-size");
    }

    @Test
    @DisplayName("Месячный лимит токенов меньше дневного — ошибка конфигурации")
    void defaults_monthlyTokensBelowDaily_fails() {
        // given
        AiProperties properties = new AiProperties();
        properties.getDefaults().setDailyTokens(1000);
        properties.getDefaults().setMonthlyTokens(500);

        // when / then
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai.defaults.monthly-tokens");
    }

    @Test
    @DisplayName("Недопустимая температура — ошибка конфигурации")
    void defaults_temperatureOutOfRange_fails() {
        // given
        AiProperties properties = new AiProperties();
        properties.getDefaults().setTemperature(3.0);

        // when / then
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai.defaults.temperature");
    }

    @Test
    @DisplayName("Пустой префикс Vault-путей — ошибка конфигурации")
    void secrets_blankPathPrefix_fails() {
        // given
        AiProperties properties = new AiProperties();
        properties.getSecrets().setPathPrefix(" ");

        // when / then
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai.secrets.path-prefix");
    }

    @Test
    @DisplayName("Пустой бэкенд ключей — ошибка конфигурации")
    void secrets_blankBackend_fails() {
        // given
        AiProperties properties = new AiProperties();
        properties.getSecrets().setBackend("");

        // when / then
        assertThatCode(properties::validate).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai.secrets.backend");
    }
}
