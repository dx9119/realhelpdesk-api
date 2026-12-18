package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.core.pagination.service.PaginationAdapter;
import com.ukhanov.realhelpdesk.domain.ai.service.AiActivityLogService;
import com.ukhanov.realhelpdesk.domain.ai.service.AiSettingsHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiActivityLogResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiSettingsHistoryResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Чтение истории настроек и журнала взаимодействий ИИ-ассистента портала с пагинацией. */
@Slf4j
@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class AiAssistantHistoryService {

    private static final Set<String> SORTABLE_HISTORY_FIELDS = Set.of("changedAt", "fieldName", "id");
    private static final Set<String> SORTABLE_ACTIVITY_FIELDS = Set.of("createdAt", "operation", "status", "id");

    private final AiSettingsHistoryService settingsHistoryService;
    private final AiActivityLogService activityLogService;
    private final PaginationAdapter paginationAdapter;
    private final AiAssistantMapper mapper;

    public PageResponse<AiSettingsHistoryResponse> getSettingsHistory(Long portalId, int page, int size,
            String sortBy, String order) {
        PageRequest pageRequest = paginationAdapter.buildPageRequest(page, size, sortBy, order,
                SORTABLE_HISTORY_FIELDS);
        Page<AiSettingsHistoryResponse> result = settingsHistoryService.getPage(portalId, pageRequest)
                .map(mapper::toHistoryResponse);
        return paginationAdapter.mapToResponse(result, sortBy, order);
    }

    public PageResponse<AiActivityLogResponse> getActivityLog(Long portalId, int page, int size, String sortBy,
            String order) {
        PageRequest pageRequest = paginationAdapter.buildPageRequest(page, size, sortBy, order,
                SORTABLE_ACTIVITY_FIELDS);
        Page<AiActivityLogResponse> result = activityLogService.getPage(portalId, pageRequest)
                .map(mapper::toActivityResponse);
        return paginationAdapter.mapToResponse(result, sortBy, order);
    }
}
