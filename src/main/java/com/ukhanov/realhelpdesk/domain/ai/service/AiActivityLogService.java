package com.ukhanov.realhelpdesk.domain.ai.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityRecordCommand;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiActivityLogRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Журнал взаимодействий с ИИ-ассистентом: операции, промты/ответы, токены, ошибки. Хранится бессрочно. */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiActivityLogService {

    private final AiActivityLogRepository activityLogRepository;

    public AiActivityLogModel record(AiActivityRecordCommand command) {
        AiActivityLogModel entry = new AiActivityLogModel();
        entry.setAssistantId(command.assistantId());
        entry.setPortalId(command.portalId());
        entry.setActorId(command.actorId());
        entry.setOperation(command.operation());
        entry.setStatus(command.status());
        entry.setTicketId(command.ticketId());
        entry.setDraftId(command.draftId());
        entry.setChatMessageId(command.chatMessageId());
        entry.setModel(command.model());
        entry.setPrompt(command.prompt());
        entry.setResponse(command.response());
        entry.setCallParams(command.callParams());
        entry.setPromptTokens(command.promptTokens());
        entry.setCompletionTokens(command.completionTokens());
        entry.setTotalTokens(command.totalTokens());
        entry.setDurationMs(command.durationMs());
        entry.setErrorMessage(command.errorMessage());
        AiActivityLogModel saved = activityLogRepository.save(entry);
        logger.debug("Журнал ИИ-ассистента {}: {} {} (id={})", command.portalId(), command.operation(),
                command.status(), saved.getId());
        return saved;
    }

    public Page<AiActivityLogModel> getPage(Long portalId, Pageable pageable) {
        return activityLogRepository.findByPortalId(portalId, pageable);
    }
}
