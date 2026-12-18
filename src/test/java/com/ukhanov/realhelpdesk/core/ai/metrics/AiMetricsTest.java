package com.ukhanov.realhelpdesk.core.ai.metrics;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ukhanov.realhelpdesk.core.mail.model.NotificationEvent;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityStatus;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DisplayName("Метрики ИИ-ассистента (AiMetrics)")
class AiMetricsTest {

    private SimpleMeterRegistry registry;
    private AiMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new AiMetrics(registry);
    }

    @Test
    @DisplayName("request: счётчик ai.requests тегируется операцией и статусом")
    void request_validArgs_incrementsCounter() {

        // given
        // when
        metrics.request(AiActivityOperation.ANALYSIS, AiActivityStatus.SUCCESS);

        // then
        assertThat(registry.counter("ai.requests", "operation", "ANALYSIS", "status", "SUCCESS").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("request: null-аргументы игнорируются")
    void request_nullArgs_doesNothing() {

        // given
        // when
        metrics.request(null, AiActivityStatus.SUCCESS);
        metrics.request(AiActivityOperation.CHAT, null);

        // then
        assertThat(registry.getMeters()).isEmpty();
    }

    @Test
    @DisplayName("latency: таймер ai.latency фиксирует длительность, отрицательные значения пропускаются")
    void latency_validAndNegative_recordsOnlyValid() {

        // given
        // when
        metrics.latency(AiActivityOperation.CHAT, 150L);
        metrics.latency(AiActivityOperation.CHAT, -1L);

        // then
        assertThat(registry.get("ai.latency").tag("operation", "CHAT").timer().count()).isEqualTo(1L);
    }

    @Test
    @DisplayName("tokens: распределение ai.tokens по типам prompt и completion")
    void tokens_bothValues_recordsTwoSummaries() {

        // given
        // when
        metrics.tokens(AiActivityOperation.REPLY_GENERATED, 100, 50);

        // then
        assertThat(registry.get("ai.tokens")
                .tag("operation", "REPLY_GENERATED")
                .tag("type", "prompt")
                .summary()
                .totalAmount()).isEqualTo(100.0);
        assertThat(registry.get("ai.tokens")
                .tag("operation", "REPLY_GENERATED")
                .tag("type", "completion")
                .summary()
                .totalAmount()).isEqualTo(50.0);
    }

    @Test
    @DisplayName("tokens: null и отрицательные значения пропускаются")
    void tokens_invalidValues_doesNothing() {

        // given
        // when
        metrics.tokens(AiActivityOperation.CHAT, null, -5);

        // then
        assertThat(registry.getMeters()).isEmpty();
    }

    @Test
    @DisplayName("error: счётчик ai.errors с причиной")
    void error_validArgs_incrementsCounter() {

        // given
        // when
        metrics.error(AiActivityOperation.ANALYSIS, "provider");

        // then
        assertThat(registry.counter("ai.errors", "operation", "ANALYSIS", "reason", "provider").count())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("limitExceeded и notificationTriggered: счётчики с тегами")
    void limitAndNotification_validArgs_incrementCounters() {

        // given
        // when
        metrics.limitExceeded(AiActivityOperation.CHAT);
        metrics.notificationTriggered(NotificationEvent.AI_LIMIT_REACHED);

        // then
        assertThat(registry.counter("ai.limit.exceeded", "operation", "CHAT").count()).isEqualTo(1.0);
        assertThat(registry.counter("ai.notifications.triggered", "event", "AI_LIMIT_REACHED").count()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("limitExceeded и notificationTriggered: null-аргументы игнорируются")
    void limitAndNotification_nullArgs_doNothing() {

        // given
        // when
        metrics.limitExceeded(null);
        metrics.notificationTriggered(null);

        // then
        assertThat(registry.getMeters()).isEmpty();
    }
}
