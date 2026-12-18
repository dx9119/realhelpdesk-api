package com.ukhanov.realhelpdesk.core.ai.metrics;

import java.time.Duration;

import org.springframework.stereotype.Component;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Метрики ИИ-ассистента: запросы к модели, задержка, токены, ошибки, срабатывания лимитов и оповещения.
 *
 * <p>
 * Теги — только конечные значения enum'ов (операция, статус, событие): portalId и ticketId высококардинальные и
 * содержат ссылки на бизнес-данные, для них есть OTel-спаны. Вызов метрики не роняет сценарий: null и отрицательные
 * значения пропускаются.
 * </p>
 */
@Component
public class AiMetrics {

    private static final String REQUESTS = "ai.requests";
    private static final String LATENCY = "ai.latency";
    private static final String TOKENS = "ai.tokens";
    private static final String ERRORS = "ai.errors";
    private static final String LIMIT_EXCEEDED = "ai.limit.exceeded";
    private static final String NOTIFICATIONS_TRIGGERED = "ai.notifications.triggered";

    private static final String DESCRIPTION_REQUESTS = "Запросы к ИИ-модели по операции и статусу";
    private static final String DESCRIPTION_LATENCY = "Задержка вызовов ИИ-модели";
    private static final String DESCRIPTION_TOKENS = "Токены ИИ-модели по типу (prompt/completion)";
    private static final String DESCRIPTION_ERRORS = "Ошибки ИИ-ассистента по операции и причине";
    private static final String DESCRIPTION_LIMIT_EXCEEDED = "Срабатывания лимитов ИИ-ассистента";
    private static final String DESCRIPTION_NOTIFICATIONS = "Оповещения ИИ-ассистента по событию";

    private final MeterRegistry meterRegistry;

    public AiMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /** ai.requests: итог вызова модели (успех/ошибка/отмена). */
    public void request(AiActivityOperation operation, AiActivityStatus status) {
        if (operation == null || status == null) {
            return;
        }
        Counter.builder(REQUESTS)
                .description(DESCRIPTION_REQUESTS)
                .tag("operation", operation.name())
                .tag("status", status.name())
                .register(meterRegistry)
                .increment();
    }

    /** ai.latency: длительность вызова модели; отрицательные значения игнорируются. */
    public void latency(AiActivityOperation operation, long durationMs) {
        if (operation == null || durationMs < 0) {
            return;
        }
        Timer.builder(LATENCY)
                .description(DESCRIPTION_LATENCY)
                .tag("operation", operation.name())
                .register(meterRegistry)
                .record(Duration.ofMillis(durationMs));
    }

    /** ai.tokens: количество токенов вызова; null и отрицательные значения пропускаются. */
    public void tokens(AiActivityOperation operation, Integer promptTokens, Integer completionTokens) {
        if (operation == null) {
            return;
        }
        recordTokens(operation, "prompt", promptTokens);
        recordTokens(operation, "completion", completionTokens);
    }

    private void recordTokens(AiActivityOperation operation, String type, Integer tokens) {
        if (tokens == null || tokens < 0) {
            return;
        }
        DistributionSummary.builder(TOKENS)
                .description(DESCRIPTION_TOKENS)
                .tag("operation", operation.name())
                .tag("type", type)
                .register(meterRegistry)
                .record(tokens);
    }

    /** ai.errors: причина — конечный набор (timeout, provider, config, validation). */
    public void error(AiActivityOperation operation, String reason) {
        if (operation == null || reason == null) {
            return;
        }
        Counter.builder(ERRORS)
                .description(DESCRIPTION_ERRORS)
                .tag("operation", operation.name())
                .tag("reason", reason)
                .register(meterRegistry)
                .increment();
    }

    /** ai.limit.exceeded: срабатывание лимита по операции. */
    public void limitExceeded(AiActivityOperation operation) {
        if (operation == null) {
            return;
        }
        Counter.builder(LIMIT_EXCEEDED)
                .description(DESCRIPTION_LIMIT_EXCEEDED)
                .tag("operation", operation.name())
                .register(meterRegistry)
                .increment();
    }

    /** ai.notifications.triggered: порождённое оповещение ИИ по событию. */
    public void notificationTriggered(NotificationEvent event) {
        if (event == null) {
            return;
        }
        Counter.builder(NOTIFICATIONS_TRIGGERED)
                .description(DESCRIPTION_NOTIFICATIONS)
                .tag("event", event.name())
                .register(meterRegistry)
                .increment();
    }
}
