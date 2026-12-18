package com.ukhanov.realhelpdesk.core.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Инфраструктура ИИ-ассистента: отдельный ограниченный пул потоков для вызовов модели. Вызовы модели не должны
 * выполняться в HTTP-потоке и удерживать транзакцию; декоратор переносит контекст наблюдаемости (trace/span).
 */
@Configuration
@EnableAsync
public class AiConfig {

    public static final String AI_TASK_EXECUTOR = "aiTaskExecutor";

    @Bean(name = AI_TASK_EXECUTOR)
    public ThreadPoolTaskExecutor aiTaskExecutor(AiProperties aiProperties,
            TaskDecorator contextPropagatingDecorator) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(aiProperties.getExecutor().getCoreSize());
        executor.setMaxPoolSize(aiProperties.getExecutor().getMaxSize());
        executor.setQueueCapacity(aiProperties.getExecutor().getQueueCapacity());
        executor.setThreadNamePrefix("ai-");
        executor.setTaskDecorator(contextPropagatingDecorator);
        executor.initialize();
        return executor;
    }
}
