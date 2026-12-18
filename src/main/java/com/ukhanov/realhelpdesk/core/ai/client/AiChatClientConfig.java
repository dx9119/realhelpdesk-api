package com.ukhanov.realhelpdesk.core.ai.client;

import java.net.URI;
import java.time.Duration;

/**
 * Параметры OpenAI-совместимого провайдера одного портала. Валидируется на границе: небезопасная схема или пустой хост
 * в {@code baseUrl} отсекаются до создания HTTP-клиента.
 */
public record AiChatClientConfig(String baseUrl, String apiKey, String model, double temperature, int maxTokens,
        Duration timeout) {

    public AiChatClientConfig {
        baseUrl = requireHttpUrl(baseUrl);
        requireText(apiKey, "apiKey провайдера не должен быть пустым");
        requireText(model, "model провайдера не должен быть пустым");
        requireTemperature(temperature);
        requireMaxTokens(maxTokens);
        requireTimeout(timeout);
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static void requireTemperature(double temperature) {
        if (temperature < 0 || temperature > 2) {
            throw new IllegalArgumentException("temperature должен быть в диапазоне 0..2, получено " + temperature);
        }
    }

    private static void requireMaxTokens(int maxTokens) {
        if (maxTokens < 1) {
            throw new IllegalArgumentException("maxTokens должен быть положительным, получено " + maxTokens);
        }
    }

    private static void requireTimeout(Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout должен быть положительным");
        }
    }

    private static String requireHttpUrl(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("baseUrl провайдера не должен быть пустым");
        }
        URI uri;
        try {
            uri = URI.create(value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("baseUrl провайдера имеет неверный формат", e);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("baseUrl провайдера должен использовать http или https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("baseUrl провайдера должен содержать хост");
        }
        return value.trim();
    }
}
