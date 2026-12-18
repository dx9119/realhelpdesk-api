package com.ukhanov.realhelpdesk.core.security.accesscontrol;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ukhanov.realhelpdesk.core.security.accesscontrol.service.AccessValidationService;
import com.ukhanov.realhelpdesk.core.security.accesscontrol.service.AiAssistantAccessValidationService;
import com.ukhanov.realhelpdesk.core.security.user.CurrentUserProvider;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Доступ к настройкам ИИ-ассистента (AiAssistantAccessValidationService)")
class AiAssistantAccessValidationServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;

    @Mock
    private AccessValidationService accessValidationService;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private AiAssistantAccessValidationService service;

    @BeforeEach
    void setUp() {
        service = new AiAssistantAccessValidationService(accessValidationService, currentUserProvider);
    }

    @Test
    @DisplayName("canManage: владелец или доверенный пользователь → доступ разрешён")
    void canManage_manageAccessTrue_returnsTrue() throws Exception {

        // given
        when(accessValidationService.hasPortalManageAccess(PORTAL_ID)).thenReturn(true);

        // when
        boolean allowed = service.canManage(PORTAL_ID);

        // then
        assertThat(allowed).isTrue();
    }

    @Test
    @DisplayName("canManage: нет доступа к порталу, но роль оператора → доступ разрешён")
    void canManage_noManageAccessOperator_returnsTrue() throws Exception {

        // given
        when(accessValidationService.hasPortalManageAccess(PORTAL_ID)).thenReturn(false);
        when(currentUserProvider.getCurrentUserModel()).thenReturn(user(UserRole.ROLE_OPERATOR));

        // when
        boolean allowed = service.canManage(PORTAL_ID);

        // then
        assertThat(allowed).isTrue();
    }

    @Test
    @DisplayName("canManage: нет доступа к порталу и роль пользователя → доступ запрещён")
    void canManage_noManageAccessUser_returnsFalse() throws Exception {

        // given
        when(accessValidationService.hasPortalManageAccess(PORTAL_ID)).thenReturn(false);
        when(currentUserProvider.getCurrentUserModel()).thenReturn(user(UserRole.ROLE_USER));

        // when
        boolean allowed = service.canManage(PORTAL_ID);

        // then
        assertThat(allowed).isFalse();
    }

    private UserModel user(UserRole role) {
        UserModel user = new UserModel();
        user.setId(AiTestFixtures.ACTOR_ID);
        user.setUserRole(role);
        return user;
    }
}
