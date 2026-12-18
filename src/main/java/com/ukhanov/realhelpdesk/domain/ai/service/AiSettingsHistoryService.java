package com.ukhanov.realhelpdesk.domain.ai.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsChangeCommand;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsHistoryModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiSettingsHistoryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * История изменений настроек ИИ-ассистента. Значения API-ключа маскируются здесь, а не только вызывающим: сырой секрет
 * не должен попасть в БД даже по ошибке нового вызывающего.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiSettingsHistoryService {

    public static final String MASK = "***";

    private final AiSettingsHistoryRepository historyRepository;

    public void record(AiSettingsChangeCommand command) {
        AiSettingsHistoryModel entry = new AiSettingsHistoryModel();
        entry.setAssistantId(command.assistantId());
        entry.setPortalId(command.portalId());
        entry.setActorId(command.actorId());
        entry.setFieldName(command.fieldName());
        entry.setOldValue(mask(command.fieldName(), command.oldValue()));
        entry.setNewValue(mask(command.fieldName(), command.newValue()));
        historyRepository.save(entry);
        logger.debug("История ИИ-ассистента {}: поле {} изменено (актор {})", command.portalId(),
                command.fieldName(), command.actorId());
    }

    public Page<AiSettingsHistoryModel> getPage(Long portalId, Pageable pageable) {
        return historyRepository.findByPortalId(portalId, pageable);
    }

    private String mask(String fieldName, String value) {
        if ("apiKey".equals(fieldName) && value != null && !MASK.equals(value)) {
            return MASK;
        }
        return value;
    }
}
