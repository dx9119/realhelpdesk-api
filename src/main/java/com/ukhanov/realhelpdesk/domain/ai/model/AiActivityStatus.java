package com.ukhanov.realhelpdesk.domain.ai.model;

/** Итог операции в журнале взаимодействий: успех, ошибка провайдера или отмена лимитом. */
public enum AiActivityStatus {
    SUCCESS, FAILED, CANCELLED
}
