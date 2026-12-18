package com.ukhanov.realhelpdesk.feature.aimanager.controller;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ukhanov.realhelpdesk.core.http.EntityTag;
import com.ukhanov.realhelpdesk.core.pagination.dto.PageResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiActivityLogResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAssistantResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferenceResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationPreferencesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRulesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiSettingsHistoryResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.PatchAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.UpdateAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAssistantHistoryService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiAssistantSettingsService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiNotificationPreferenceService;
import com.ukhanov.realhelpdesk.feature.aimanager.service.AiNotificationRuleService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/portals/{portalId}/ai-assistant")
public class AiAssistantController {

    private static final String ACCESS_EXPRESSION = "@aiAssistantAccessValidationService.canManage(#portalId)";
    private static final String ETAG_RESOURCE = "ai-assistant";

    private final AiAssistantSettingsService settingsService;
    private final AiAssistantHistoryService historyService;
    private final AiNotificationRuleService ruleService;
    private final AiNotificationPreferenceService preferenceService;

    @Operation(summary = "Настройки ИИ-ассистента портала",
            description = "Возвращает настройки агента. Доступно владельцу, доверенным пользователям портала и "
                    + "оператору; API-ключ не возвращается, только флаг apiKeySet.")
    @GetMapping
    @PreAuthorize(ACCESS_EXPRESSION)
    public ResponseEntity<AiAssistantResponse> getAssistant(@PathVariable Long portalId) {
        AiAssistantResponse response = settingsService.get(portalId);
        return ResponseEntity.ok().eTag(EntityTag.of(ETAG_RESOURCE, response.version())).body(response);
    }

    @Operation(summary = "Полная замена настроек ИИ-ассистента",
            description = "Заменяет настройки целиком. If-Match с версией из GET защищает от потери чужого изменения. "
                    + "apiKey — write-only: сохраняется в хранилище секретов и в ответе не возвращается.")
    @PutMapping
    @PreAuthorize(ACCESS_EXPRESSION)
    public ResponseEntity<AiAssistantResponse> replaceAssistant(@PathVariable Long portalId,
            @Valid @RequestBody UpdateAiAssistantRequest request,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch)
            throws AiAssistantException {
        AiAssistantResponse response = settingsService.replace(portalId, request, ifMatch);
        return ResponseEntity.ok().eTag(EntityTag.of(ETAG_RESOURCE, response.version())).body(response);
    }

    @Operation(summary = "Частичное обновление настроек ИИ-ассистента (PATCH)",
            description = "Меняет только переданные поля (null — не трогать). If-Match с версией из GET обязателен "
                    + "для защиты от потери чужого изменения.")
    @PatchMapping
    @PreAuthorize(ACCESS_EXPRESSION)
    public ResponseEntity<AiAssistantResponse> patchAssistant(@PathVariable Long portalId,
            @Valid @RequestBody PatchAiAssistantRequest request,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch)
            throws AiAssistantException {
        AiAssistantResponse response = settingsService.patch(portalId, request, ifMatch);
        return ResponseEntity.ok().eTag(EntityTag.of(ETAG_RESOURCE, response.version())).body(response);
    }

    @Operation(summary = "Включение ИИ-ассистента",
            description = "Включает агента после заполнения обязательных настроек: провайдер, ключ, область знаний "
                    + "и лимиты. Промты не обязательны.")
    @PostMapping("/enable")
    @PreAuthorize(ACCESS_EXPRESSION)
    public ResponseEntity<AiAssistantResponse> enableAssistant(@PathVariable Long portalId)
            throws AiAssistantException {
        AiAssistantResponse response = settingsService.enable(portalId);
        return ResponseEntity.ok().eTag(EntityTag.of(ETAG_RESOURCE, response.version())).body(response);
    }

    @Operation(summary = "Отключение ИИ-ассистента",
            description = "Отключает агента; настройки и история сохраняются.")
    @PostMapping("/disable")
    @PreAuthorize(ACCESS_EXPRESSION)
    public ResponseEntity<AiAssistantResponse> disableAssistant(@PathVariable Long portalId)
            throws AiAssistantException {
        AiAssistantResponse response = settingsService.disable(portalId);
        return ResponseEntity.ok().eTag(EntityTag.of(ETAG_RESOURCE, response.version())).body(response);
    }

    @Operation(summary = "История изменений настроек ИИ-ассистента",
            description = "Пагинированный журнал изменений полей настроек; значения API-ключа замаскированы.")
    @GetMapping("/settings-history")
    @PreAuthorize(ACCESS_EXPRESSION)
    public PageResponse<AiSettingsHistoryResponse> getSettingsHistory(@PathVariable Long portalId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "changedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String order) {
        return historyService.getSettingsHistory(portalId, page, size, sortBy, order);
    }

    @Operation(summary = "Журнал взаимодействий ИИ-ассистента",
            description = "Пагинированный журнал операций агента с моделью: промты, ответы, токены, ошибки.")
    @GetMapping("/activity-log")
    @PreAuthorize(ACCESS_EXPRESSION)
    public PageResponse<AiActivityLogResponse> getActivityLog(@PathVariable Long portalId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String order) {
        return historyService.getActivityLog(portalId, page, size, sortBy, order);
    }

    @Operation(summary = "Правила оповещений ИИ-ассистента",
            description = "Возвращает список правил оповещений портала: имя, промт условия и флаг активности.")
    @GetMapping("/notification-rules")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiNotificationRuleResponse> getNotificationRules(@PathVariable Long portalId) {
        return ruleService.getRules(portalId);
    }

    @Operation(summary = "Замена правил оповещений ИИ-ассистента",
            description = "Полностью заменяет список правил оповещений портала.")
    @PutMapping("/notification-rules")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiNotificationRuleResponse> replaceNotificationRules(@PathVariable Long portalId,
            @Valid @RequestBody AiNotificationRulesRequest request) throws AiAssistantException {
        return ruleService.replaceRules(portalId, request);
    }

    @Operation(summary = "Персональные настройки ИИ-оповещений",
            description = "Возвращает настройки каналов in-app/email текущего пользователя по событиям ИИ-ассистента "
                    + "в этом портале.")
    @GetMapping("/notification-preferences")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiNotificationPreferenceResponse> getNotificationPreferences(@PathVariable Long portalId) {
        return preferenceService.getPreferences(portalId);
    }

    @Operation(summary = "Замена персональных настроек ИИ-оповещений",
            description = "Полностью заменяет настройки каналов in-app/email текущего пользователя по событиям "
                    + "ИИ-ассистента в этом портале.")
    @PutMapping("/notification-preferences")
    @PreAuthorize(ACCESS_EXPRESSION)
    public List<AiNotificationPreferenceResponse> replaceNotificationPreferences(@PathVariable Long portalId,
            @Valid @RequestBody AiNotificationPreferencesRequest request) throws AiAssistantException {
        return preferenceService.updatePreferences(portalId, request);
    }
}
