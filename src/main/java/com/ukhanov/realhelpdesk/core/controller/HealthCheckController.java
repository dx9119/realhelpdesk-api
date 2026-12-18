package com.ukhanov.realhelpdesk.core.controller;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;

@RestController
public class HealthCheckController {

    @Operation(summary = "Проверка работоспособности",
            description = "Публичная liveness-проба: приложение отвечает. Зависимости (БД, MinIO, SMTP) "
                    + "не проверяются — их состояние видно в /actuator/health.")
    @GetMapping("/api/v1/health")
    public HealthResponse checkHealth() {
        return new HealthResponse("UP", Instant.now());
    }
}
