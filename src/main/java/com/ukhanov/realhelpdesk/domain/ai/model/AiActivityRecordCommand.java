package com.ukhanov.realhelpdesk.domain.ai.model;

/** Команда записи операции ИИ-ассистента в журнал взаимодействий. */
public record AiActivityRecordCommand(Long assistantId, Long portalId, Long actorId, AiActivityOperation operation,
        AiActivityStatus status, Long ticketId, Long draftId, Long chatMessageId, String model, String prompt,
        String response, String callParams, Integer promptTokens, Integer completionTokens, Integer totalTokens,
        Long durationMs, String errorMessage) {

    public static AiActivityRecordCommand success(Long assistantId, Long portalId, Long actorId,
            AiActivityOperation operation) {
        return new AiActivityRecordCommand(assistantId, portalId, actorId, operation, AiActivityStatus.SUCCESS, null,
                null, null, null, null, null, null, null, null, null, null, null);
    }

    public static AiActivityRecordCommand failure(Long assistantId, Long portalId, Long actorId,
            AiActivityOperation operation, String errorMessage) {
        return new AiActivityRecordCommand(assistantId, portalId, actorId, operation, AiActivityStatus.FAILED, null,
                null, null, null, null, null, null, null, null, null, null, errorMessage);
    }

    /** Отмена вызова до модели из-за исчерпания лимита: статус CANCELLED, операция LIMIT_REACHED. */
    public static AiActivityRecordCommand limitExceeded(Long assistantId, Long portalId, Long actorId,
            String errorMessage) {
        return new AiActivityRecordCommand(assistantId, portalId, actorId, AiActivityOperation.LIMIT_REACHED,
                AiActivityStatus.CANCELLED, null, null, null, null, null, null, null, null, null, null, null,
                errorMessage);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Билдер для подробной записи вызова модели: промт, ответ, токены, длительность, привязки к сущностям. */
    public static final class Builder {

        private Long assistantId;
        private Long portalId;
        private Long actorId;
        private AiActivityOperation operation;
        private AiActivityStatus status;
        private Long ticketId;
        private Long draftId;
        private Long chatMessageId;
        private String model;
        private String prompt;
        private String response;
        private String callParams;
        private Integer promptTokens;
        private Integer completionTokens;
        private Integer totalTokens;
        private Long durationMs;
        private String errorMessage;

        private Builder() {
        }

        public Builder assistantId(Long value) {
            this.assistantId = value;
            return this;
        }

        public Builder portalId(Long value) {
            this.portalId = value;
            return this;
        }

        public Builder actorId(Long value) {
            this.actorId = value;
            return this;
        }

        public Builder operation(AiActivityOperation value) {
            this.operation = value;
            return this;
        }

        public Builder status(AiActivityStatus value) {
            this.status = value;
            return this;
        }

        public Builder ticketId(Long value) {
            this.ticketId = value;
            return this;
        }

        public Builder draftId(Long value) {
            this.draftId = value;
            return this;
        }

        public Builder chatMessageId(Long value) {
            this.chatMessageId = value;
            return this;
        }

        public Builder model(String value) {
            this.model = value;
            return this;
        }

        public Builder prompt(String value) {
            this.prompt = value;
            return this;
        }

        public Builder response(String value) {
            this.response = value;
            return this;
        }

        public Builder callParams(String value) {
            this.callParams = value;
            return this;
        }

        public Builder promptTokens(Integer value) {
            this.promptTokens = value;
            return this;
        }

        public Builder completionTokens(Integer value) {
            this.completionTokens = value;
            return this;
        }

        public Builder totalTokens(Integer value) {
            this.totalTokens = value;
            return this;
        }

        public Builder durationMs(Long value) {
            this.durationMs = value;
            return this;
        }

        public Builder errorMessage(String value) {
            this.errorMessage = value;
            return this;
        }

        public AiActivityRecordCommand build() {
            return new AiActivityRecordCommand(assistantId, portalId, actorId, operation, status, ticketId, draftId,
                    chatMessageId, model, prompt, response, callParams, promptTokens, completionTokens, totalTokens,
                    durationMs, errorMessage);
        }
    }
}
