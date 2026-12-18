package com.ukhanov.realhelpdesk.domain.ai.service;

import java.util.Objects;
import java.util.Optional;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiAssistantRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Доступ к настройкам ИИ-ассистента портала и ленивое создание строки для существующих порталов. */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiAssistantDomainService {

    private static final String DEFAULT_DISPLAY_NAME = "ИИ-ассистент";

    private final AiAssistantRepository assistantRepository;
    private final AiProperties aiProperties;

    public Optional<AiAssistantModel> findActiveByPortalId(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        return assistantRepository.findByPortalIdAndIsDeletedFalse(portalId);
    }

    public AiAssistantModel getByPortalId(Long portalId) throws AiAssistantException {
        return findActiveByPortalId(portalId)
                .orElseThrow(() -> AiAssistantException.notFound("ИИ-ассистент портала " + portalId + " не найден"));
    }

    /** Создание ассистента при создании портала: выключен, без ключа и промтов. */
    @Transactional
    public AiAssistantModel createDefaultForPortal(Long portalId) {
        return findOrCreate(portalId);
    }

    /** Ленивое создание для порталов, появившихся до миграции 009. */
    @Transactional
    public AiAssistantModel getOrCreateByPortalId(Long portalId) {
        return findOrCreate(portalId);
    }

    @Transactional
    public AiAssistantModel save(AiAssistantModel assistant) {
        Objects.requireNonNull(assistant, "assistant не должен быть null");
        return assistantRepository.save(assistant);
    }

    private AiAssistantModel findOrCreate(Long portalId) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        return assistantRepository.findByPortalIdAndIsDeletedFalse(portalId)
                .orElseGet(() -> assistantRepository.save(defaultAssistant(portalId)));
    }

    private AiAssistantModel defaultAssistant(Long portalId) {
        AiProperties.Defaults defaults = aiProperties.getDefaults();
        AiAssistantModel assistant = new AiAssistantModel();
        assistant.setPortalId(portalId);
        assistant.setDisplayName(DEFAULT_DISPLAY_NAME);
        assistant.setTemperature(defaults.getTemperature());
        assistant.setMaxTokens(defaults.getMaxTokens());
        assistant.setTimeoutSeconds(defaults.getTimeoutSeconds());
        assistant.setMaxArticles(defaults.getMaxArticles());
        assistant.setMaxKnowledgeChars(defaults.getMaxKnowledgeChars());
        assistant.setMaxInputChars(defaults.getMaxInputChars());
        assistant.setMaxAttachmentChars(defaults.getMaxAttachmentChars());
        assistant.setMaxAttachmentBytes(defaults.getMaxAttachmentBytes());
        assistant.setDailyRequests(defaults.getDailyRequests());
        assistant.setDailyTokens(defaults.getDailyTokens());
        assistant.setMonthlyTokens(defaults.getMonthlyTokens());
        assistant.setChatDailyRequests(defaults.getChatDailyRequests());
        assistant.setBatchDailyRequests(defaults.getBatchDailyRequests());
        assistant.setMaxBatchSize(defaults.getMaxBatchSize());
        assistant.setMaxVariants(defaults.getMaxVariants());
        logger.debug("Создан ИИ-ассистент по умолчанию для портала {}", portalId);
        return assistant;
    }
}
