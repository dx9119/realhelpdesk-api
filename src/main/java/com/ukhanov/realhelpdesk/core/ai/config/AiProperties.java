package com.ukhanov.realhelpdesk.core.ai.config;

import jakarta.annotation.PostConstruct;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import com.ukhanov.realhelpdesk.core.config.ConfigValidator;

import lombok.Getter;
import lombok.Setter;

/**
 * Прикладные настройки ИИ-ассистента: пул фоновых вызовов модели, HTTP-таймауты, хранилище ключей, кэш клиентов и
 * значения по умолчанию для настроек агента портала.
 *
 * <p>
 * Дефолты продублированы в полях, а не только в {@code application.properties}: тестовый {@code application.properties}
 * затеняет основной конфиг целиком, и без дефолтов в коде контекст без профиля {@code test} не собирался бы.
 * </p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    private Executor executor = new Executor();
    private Http http = new Http();
    private Secrets secrets = new Secrets();
    private Cache cache = new Cache();
    private Chat chat = new Chat();
    private Prompt prompt = new Prompt();
    private Defaults defaults = new Defaults();

    @PostConstruct
    void validate() {
        ConfigValidator.requirePositive(executor.getCoreSize(), "ai.executor.core-size");
        ConfigValidator.requireAtLeast(executor.getMaxSize(), executor.getCoreSize(), "ai.executor.max-size");
        ConfigValidator.requireAtLeast(executor.getQueueCapacity(), 0, "ai.executor.queue-capacity");
        ConfigValidator.requirePositive(Math.toIntExact(http.getConnectTimeoutMs()), "ai.http.connect-timeout-ms");
        ConfigValidator.requirePositive(Math.toIntExact(http.getReadTimeoutMs()), "ai.http.read-timeout-ms");
        ConfigValidator.requireNonBlank(secrets.getBackend(), "ai.secrets.backend");
        ConfigValidator.requireNonBlank(secrets.getPathPrefix(), "ai.secrets.path-prefix");
        ConfigValidator.requirePositive(cache.getMaxSize(), "ai.cache.max-size");
        ConfigValidator.requirePositive(cache.getTtlMinutes(), "ai.cache.ttl-minutes");
        ConfigValidator.requireNonBlank(chat.getFactory(), "ai.chat.factory");
        ConfigValidator.requirePositive(prompt.getMaxLength(), "ai.prompt.max-length");

        if (defaults.getTemperature() < 0 || defaults.getTemperature() > 2) {
            throw new IllegalStateException("ai.defaults.temperature должен быть в диапазоне 0..2, получено "
                    + defaults.getTemperature());
        }
        ConfigValidator.requirePositive(defaults.getMaxTokens(), "ai.defaults.max-tokens");
        ConfigValidator.requirePositive(defaults.getTimeoutSeconds(), "ai.defaults.timeout-seconds");
        ConfigValidator.requirePositive(defaults.getDailyRequests(), "ai.defaults.daily-requests");
        ConfigValidator.requirePositive(Math.toIntExact(defaults.getDailyTokens()), "ai.defaults.daily-tokens");
        ConfigValidator.requirePositive(Math.toIntExact(defaults.getMonthlyTokens()), "ai.defaults.monthly-tokens");
        if (defaults.getMonthlyTokens() < defaults.getDailyTokens()) {
            throw new IllegalStateException("ai.defaults.monthly-tokens не может быть меньше ai.defaults.daily-tokens");
        }
        ConfigValidator.requirePositive(defaults.getMaxInputChars(), "ai.defaults.max-input-chars");
        ConfigValidator.requirePositive(defaults.getChatDailyRequests(), "ai.defaults.chat-daily-requests");
        ConfigValidator.requirePositive(defaults.getBatchDailyRequests(), "ai.defaults.batch-daily-requests");
        ConfigValidator.requirePositive(defaults.getMaxBatchSize(), "ai.defaults.max-batch-size");
        ConfigValidator.requirePositive(defaults.getMaxArticles(), "ai.defaults.max-articles");
        ConfigValidator.requirePositive(defaults.getMaxKnowledgeChars(), "ai.defaults.max-knowledge-chars");
        ConfigValidator.requirePositive(defaults.getMaxAttachmentChars(), "ai.defaults.max-attachment-chars");
        ConfigValidator.requirePositive(Math.toIntExact(defaults.getMaxAttachmentBytes()),
                "ai.defaults.max-attachment-bytes");
        ConfigValidator.requirePositive(defaults.getMaxVariants(), "ai.defaults.max-variants");
    }

    @Getter
    @Setter
    public static class Executor {

        private int coreSize = 2;
        private int maxSize = 4;
        private int queueCapacity = 100;
    }

    @Getter
    @Setter
    public static class Http {

        private long connectTimeoutMs = 5_000L;
        private long readTimeoutMs = 60_000L;
    }

    @Getter
    @Setter
    public static class Secrets {

        /** Бэкенд хранения ключей провайдера: {@code vault} (боевой) или {@code memory} (тесты, локальный запуск). */
        private String backend = "vault";

        /** Префикс путей KV v2 без mount: полный путь — {@code secret/data/<prefix>/<portalId>/ai}. */
        private String pathPrefix = "realhelpdesk/portals";
    }

    @Getter
    @Setter
    public static class Cache {

        private int maxSize = 100;
        private int ttlMinutes = 30;
    }

    @Getter
    @Setter
    public static class Chat {

        /** Реализация фабрики ChatClient: {@code openai} (OpenAI-совместимый API) или {@code fake} (тесты). */
        private String factory = "openai";
    }

    @Getter
    @Setter
    public static class Prompt {

        private int maxLength = 20_000;
    }

    @Getter
    @Setter
    public static class Defaults {

        private double temperature = 0.2;
        private int maxTokens = 1_000;
        private int timeoutSeconds = 60;
        private int dailyRequests = 100;
        private long dailyTokens = 100_000L;
        private long monthlyTokens = 2_000_000L;
        private int maxInputChars = 12_000;
        private int chatDailyRequests = 50;
        private int batchDailyRequests = 10;
        private int maxBatchSize = 50;
        private int maxArticles = 5;
        private int maxKnowledgeChars = 8_000;
        private int maxAttachmentChars = 4_000;
        private long maxAttachmentBytes = 5_242_880L;
        private int maxVariants = 1;
    }
}
