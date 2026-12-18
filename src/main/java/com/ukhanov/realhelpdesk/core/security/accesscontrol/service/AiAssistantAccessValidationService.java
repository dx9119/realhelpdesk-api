package com.ukhanov.realhelpdesk.core.security.accesscontrol.service;

import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.feature.portalmanager.exception.PortalException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Права на настройки ИИ-ассистента портала для выражений {@code @PreAuthorize}: владелец, доверенные пользователи
 * портала ({@code allowedUserIds}) или {@code ROLE_OPERATOR}. Публичный доступ ({@code isPublic}) права на ассистента
 * не даёт — публичный пользователь получает только ответ ИИ в заявке.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AiAssistantAccessValidationService {

    private final AccessValidationService accessValidationService;
    private final CurrentUserProvider currentUserProvider;

    public boolean canManage(Long portalId) throws PortalException {
        if (accessValidationService.hasPortalManageAccess(portalId)) {
            return true;
        }
        UserModel user = currentUserProvider.getCurrentUserModel();
        boolean operator = user.getUserRole() == UserRole.ROLE_OPERATOR;
        if (!operator) {
            logger.warn("Доступ запрещён: пользователь {} не имеет прав на ИИ-ассистента портала {}", user.getId(),
                    portalId);
        }
        return operator;
    }
}
