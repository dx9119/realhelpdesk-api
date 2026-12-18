package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRulesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Правила оповещений ИИ-ассистента: чтение и полная замена списка правил портала. */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiNotificationRuleService {

    private final AiAssistantDomainService assistantDomainService;
    private final AiNotificationRuleRepository ruleRepository;
    private final AiProperties aiProperties;
    private final AiAssistantMapper mapper;

    @Transactional(readOnly = true)
    public List<AiNotificationRuleResponse> getRules(Long portalId) {
        return mapper.toRuleResponses(ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(portalId));
    }

    @Transactional
    public List<AiNotificationRuleResponse> replaceRules(Long portalId, AiNotificationRulesRequest request)
            throws AiAssistantException {
        Objects.requireNonNull(request, "AiNotificationRulesRequest не должен быть null");
        AiAssistantModel assistant = assistantDomainService.getOrCreateByPortalId(portalId);
        validatePrompts(request.rules());

        Instant now = Instant.now();
        softDeleteExisting(portalId, now);
        List<AiNotificationRuleModel> created = new ArrayList<>();
        for (AiNotificationRuleRequest item : request.rules()) {
            AiNotificationRuleModel rule = new AiNotificationRuleModel();
            rule.setAssistantId(assistant.getId());
            rule.setPortalId(portalId);
            rule.setName(item.name());
            rule.setConditionPrompt(item.conditionPrompt());
            rule.setEnabled(item.enabled());
            created.add(rule);
        }
        List<AiNotificationRuleModel> saved = ruleRepository.saveAll(created);
        logger.info("Правила ИИ-оповещений портала {} заменены: {}", portalId, saved.size());
        return mapper.toRuleResponses(saved);
    }

    private void softDeleteExisting(Long portalId, Instant now) {
        List<AiNotificationRuleModel> existing = ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(portalId);
        for (AiNotificationRuleModel rule : existing) {
            rule.setDeleted(true);
            rule.setTimeDelete(now);
            rule.setUpdatedAt(now);
        }
        ruleRepository.saveAll(existing);
    }

    private void validatePrompts(List<AiNotificationRuleRequest> rules) throws AiAssistantException {
        int maxLength = aiProperties.getPrompt().getMaxLength();
        for (AiNotificationRuleRequest rule : rules) {
            if (rule.conditionPrompt() != null && rule.conditionPrompt().length() > maxLength) {
                throw AiAssistantException.badRequest(
                        "Длина промта условия не может превышать " + maxLength + " символов");
            }
        }
    }
}
