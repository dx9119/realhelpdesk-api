package com.ukhanov.realhelpdesk.domain.ai.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.ai.client.AiChatClientConfig;
import com.ukhanov.realhelpdesk.core.ai.secret.AiSecretStore;
import com.ukhanov.realhelpdesk.core.exception.SafeSideEffectExecutor;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiChatMessageModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsChangeCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiTicketScope;
import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;
import com.ukhanov.realhelpdesk.domain.ai.model.UserAiNotificationPreferencesModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiChatMessageRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiReplyDraftRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.TicketAiAnalysisRepository;
import com.ukhanov.realhelpdesk.domain.ai.repository.UserAiNotificationPreferencesRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Жизненный цикл ИИ-ассистента: включение после заполнения обязательных настроек, отключение, смена/очистка ключа
 * провайдера и мягкое удаление вместе с порталом. Включение возможно только при валидном URL/модели и наличии ключа в
 * хранилище; промты не обязательны.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiAssistantLifecycleService {

    private static final String VALIDATION_API_KEY = "validation-placeholder";
    private static final String MASK = AiSettingsHistoryService.MASK;

    private final AiAssistantDomainService assistantDomainService;
    private final AiSecretStore secretStore;
    private final AiSettingsHistoryService settingsHistoryService;
    private final AiActivityLogService activityLogService;
    private final TicketAiAnalysisRepository analysisRepository;
    private final AiReplyDraftRepository draftRepository;
    private final AiChatMessageRepository chatMessageRepository;
    private final AiNotificationRuleRepository ruleRepository;
    private final UserAiNotificationPreferencesRepository preferencesRepository;

    @Transactional
    public AiAssistantModel enable(Long portalId, Long actorId) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.getOrCreateByPortalId(portalId);
        validateEnablePrerequisites(assistant);
        if (!assistant.isEnabled()) {
            assistant.setEnabled(true);
            assistant.setEnabledAt(Instant.now());
            assistant.setUpdatedAt(Instant.now());
            assistantDomainService.save(assistant);
            settingsHistoryService.record(new AiSettingsChangeCommand(assistant.getId(), portalId, actorId,
                    "enabled", "false", "true"));
            activityLogService.record(AiActivityRecordCommand.success(assistant.getId(), portalId, actorId,
                    AiActivityOperation.ASSISTANT_ENABLED));
        }
        return assistant;
    }

    @Transactional
    public AiAssistantModel disable(Long portalId, Long actorId) throws AiAssistantException {
        AiAssistantModel assistant = assistantDomainService.getOrCreateByPortalId(portalId);
        if (assistant.isEnabled()) {
            assistant.setEnabled(false);
            assistant.setUpdatedAt(Instant.now());
            assistantDomainService.save(assistant);
            settingsHistoryService.record(new AiSettingsChangeCommand(assistant.getId(), portalId, actorId,
                    "enabled", "true", "false"));
            activityLogService.record(AiActivityRecordCommand.success(assistant.getId(), portalId, actorId,
                    AiActivityOperation.ASSISTANT_DISABLED));
        }
        return assistant;
    }

    /** Сохранение ключа провайдера: в историю и журнал пишется только факт смены, не сам секрет. */
    @Transactional
    public void saveApiKey(AiAssistantModel assistant, String apiKey, Long actorId) throws AiAssistantException {
        if (apiKey == null || apiKey.isBlank()) {
            throw AiAssistantException.badRequest("API-ключ провайдера не должен быть пустым");
        }
        secretStore.saveApiKey(assistant.getPortalId(), apiKey.trim());
        boolean wasSet = assistant.isApiKeySet();
        assistant.setApiKeySet(true);
        assistant.setUpdatedAt(Instant.now());
        assistantDomainService.save(assistant);
        settingsHistoryService.record(new AiSettingsChangeCommand(assistant.getId(), assistant.getPortalId(), actorId,
                "apiKey", wasSet ? MASK : null, MASK));
        activityLogService.record(AiActivityRecordCommand.success(assistant.getId(), assistant.getPortalId(), actorId,
                AiActivityOperation.KEY_UPDATED));
    }

    /**
     * Передача портала: ключ прежнего владельца очищается, новый владелец вводит свой. Возвращает true, если ключ
     * действительно был и очищен (нужно для уведомления).
     */
    @Transactional
    public boolean clearApiKeyOnOwnerTransfer(Long portalId, Long actorId) {
        Optional<AiAssistantModel> found = assistantDomainService.findActiveByPortalId(portalId);
        if (found.isEmpty()) {
            return false;
        }
        AiAssistantModel assistant = found.get();
        boolean hadKey = SafeSideEffectExecutor.callSafely(
                () -> assistant.isApiKeySet() || secretStore.findApiKey(portalId).isPresent(),
                e -> {
                    logger.warn("Не удалось проверить ключ ИИ-ассистента портала {}: {}", portalId, e.getMessage());
                    return assistant.isApiKeySet();
                });
        if (!hadKey) {
            return false;
        }
        deleteSecretSafely(portalId);
        assistant.setApiKeySet(false);
        assistant.setUpdatedAt(Instant.now());
        assistantDomainService.save(assistant);
        settingsHistoryService.record(new AiSettingsChangeCommand(assistant.getId(), portalId, actorId, "apiKey",
                MASK, null));
        activityLogService.record(AiActivityRecordCommand.success(assistant.getId(), portalId, actorId,
                AiActivityOperation.KEY_CLEARED));
        return true;
    }

    /** Мягкое каскадное удаление ассистента вместе с порталом: строка остаётся, ключ из хранилища удаляется. */
    @Transactional
    public void softDeleteForPortal(Long portalId, Instant timeDelete) {
        softDeletePortalData(portalId, timeDelete);
        Optional<AiAssistantModel> found = assistantDomainService.findActiveByPortalId(portalId);
        if (found.isEmpty()) {
            return;
        }
        AiAssistantModel assistant = found.get();
        deleteSecretSafely(portalId);
        assistant.setApiKeySet(false);
        assistant.setEnabled(false);
        assistant.setDeleted(true);
        assistant.setTimeDelete(timeDelete);
        assistant.setUpdatedAt(timeDelete);
        assistantDomainService.save(assistant);
    }

    /** Каскад флагов видимости по данным портала: журналы остаются бессрочно, скрываются результаты и настройки. */
    private void softDeletePortalData(Long portalId, Instant timeDelete) {
        softDeleteAnalyses(portalId, timeDelete);
        softDeleteDrafts(portalId, timeDelete);
        softDeleteChatMessages(portalId, timeDelete);
        softDeleteRules(portalId, timeDelete);
        softDeletePreferences(portalId, timeDelete);
    }

    private void softDeleteAnalyses(Long portalId, Instant timeDelete) {
        List<TicketAiAnalysisModel> analyses = analysisRepository.findByPortalIdAndIsDeletedFalse(portalId);
        for (TicketAiAnalysisModel analysis : analyses) {
            analysis.setDeleted(true);
            analysis.setTimeDelete(timeDelete);
        }
        analysisRepository.saveAll(analyses);
    }

    private void softDeleteDrafts(Long portalId, Instant timeDelete) {
        List<AiReplyDraftModel> drafts = draftRepository.findByPortalIdAndIsDeletedFalse(portalId);
        for (AiReplyDraftModel draft : drafts) {
            draft.setDeleted(true);
            draft.setTimeDelete(timeDelete);
        }
        draftRepository.saveAll(drafts);
    }

    private void softDeleteChatMessages(Long portalId, Instant timeDelete) {
        List<AiChatMessageModel> messages = chatMessageRepository.findByPortalIdAndIsDeletedFalse(portalId);
        for (AiChatMessageModel message : messages) {
            message.setDeleted(true);
            message.setTimeDelete(timeDelete);
        }
        chatMessageRepository.saveAll(messages);
    }

    private void softDeleteRules(Long portalId, Instant timeDelete) {
        List<AiNotificationRuleModel> rules = ruleRepository.findByPortalIdAndIsDeletedFalse(portalId);
        for (AiNotificationRuleModel rule : rules) {
            rule.setDeleted(true);
            rule.setTimeDelete(timeDelete);
        }
        ruleRepository.saveAll(rules);
    }

    private void softDeletePreferences(Long portalId, Instant timeDelete) {
        List<UserAiNotificationPreferencesModel> preferences = preferencesRepository
                .findByPortalIdAndIsDeletedFalse(portalId);
        for (UserAiNotificationPreferencesModel preference : preferences) {
            preference.setDeleted(true);
            preference.setTimeDelete(timeDelete);
        }
        preferencesRepository.saveAll(preferences);
    }

    /** Обязательные настройки для включения: провайдер, ключ, область знаний/заявок и положительные лимиты. */
    public void validateEnablePrerequisites(AiAssistantModel assistant) throws AiAssistantException {
        List<String> problems = new ArrayList<>();
        collectProviderProblems(assistant, problems);
        collectScopeProblems(assistant, problems);
        collectKnowledgeLimitProblems(assistant, problems);
        collectRateLimitProblems(assistant, problems);
        if (!problems.isEmpty()) {
            throw AiAssistantException.badRequest(
                    "Для включения ИИ-ассистента заполните обязательные настройки: " + String.join(", ", problems));
        }
        validateProviderConfig(assistant);
        requireStoredApiKey(assistant);
    }

    private void collectProviderProblems(AiAssistantModel assistant, List<String> problems) {
        if (isBlank(assistant.getDisplayName())) {
            problems.add("displayName");
        }
        if (isBlank(assistant.getBaseUrl())) {
            problems.add("baseUrl");
        }
        if (isBlank(assistant.getModel())) {
            problems.add("model");
        }
        if (assistant.getTemperature() < 0 || assistant.getTemperature() > 2) {
            problems.add("temperature");
        }
        if (assistant.getMaxTokens() <= 0) {
            problems.add("maxTokens");
        }
        if (assistant.getTimeoutSeconds() <= 0) {
            problems.add("timeoutSeconds");
        }
        if (!assistant.isApiKeySet()) {
            problems.add("apiKey");
        }
    }

    private void collectScopeProblems(AiAssistantModel assistant, List<String> problems) {
        if (assistant.getReplyMode() == null) {
            problems.add("replyMode");
        }
        if (assistant.getKnowledgeScope() == null) {
            problems.add("knowledgeScope");
        }
        if (assistant.getTicketScope() == null) {
            problems.add("ticketScope");
        }
        if (assistant.getTicketScope() == AiTicketScope.FROM_DATE && assistant.getTicketsFrom() == null) {
            problems.add("ticketsFrom");
        }
    }

    private void collectKnowledgeLimitProblems(AiAssistantModel assistant, List<String> problems) {
        if (assistant.getMaxArticles() <= 0) {
            problems.add("maxArticles");
        }
        if (assistant.getMaxKnowledgeChars() <= 0) {
            problems.add("maxKnowledgeChars");
        }
        if (assistant.getMaxInputChars() <= 0) {
            problems.add("maxInputChars");
        }
        if (assistant.getMaxAttachmentChars() < 0) {
            problems.add("maxAttachmentChars");
        }
        if (assistant.getMaxAttachmentBytes() < 0) {
            problems.add("maxAttachmentBytes");
        }
    }

    private void collectRateLimitProblems(AiAssistantModel assistant, List<String> problems) {
        if (assistant.getDailyRequests() <= 0) {
            problems.add("dailyRequests");
        }
        if (assistant.getDailyTokens() <= 0) {
            problems.add("dailyTokens");
        }
        if (assistant.getMonthlyTokens() <= 0) {
            problems.add("monthlyTokens");
        }
        if (assistant.getChatDailyRequests() <= 0) {
            problems.add("chatDailyRequests");
        }
        if (assistant.getBatchDailyRequests() <= 0) {
            problems.add("batchDailyRequests");
        }
        if (assistant.getMaxBatchSize() <= 0) {
            problems.add("maxBatchSize");
        }
        if (assistant.getMaxVariants() <= 0) {
            problems.add("maxVariants");
        }
    }

    private void validateProviderConfig(AiAssistantModel assistant) throws AiAssistantException {
        try {
            new AiChatClientConfig(assistant.getBaseUrl(), VALIDATION_API_KEY, assistant.getModel(),
                    assistant.getTemperature(), assistant.getMaxTokens(),
                    Duration.ofSeconds(assistant.getTimeoutSeconds()));
        } catch (IllegalArgumentException e) {
            throw AiAssistantException.badRequest(e.getMessage());
        }
    }

    private void requireStoredApiKey(AiAssistantModel assistant) throws AiAssistantException {
        if (secretStore.findApiKey(assistant.getPortalId()).isEmpty()) {
            throw AiAssistantException.badRequest(
                    "API-ключ провайдера не найден в хранилище — сохраните ключ заново");
        }
    }

    private void deleteSecretSafely(Long portalId) {
        SafeSideEffectExecutor.runSafely(() -> {
            secretStore.deleteApiKey(portalId);
            return null;
        }, e -> logger.warn("Не удалось удалить API-ключ ИИ-ассистента портала {}: {}", portalId, e.getMessage()));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
