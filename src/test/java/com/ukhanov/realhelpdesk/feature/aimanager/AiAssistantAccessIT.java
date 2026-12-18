package com.ukhanov.realhelpdesk.feature.aimanager;

import java.net.http.HttpResponse;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.core.security.user.repository.UserRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AbstractAiAssistantIT;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiIntegrationTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Доступ к эндпоинтам ИИ-ассистента по реальному HTTP: владелец, доверенный пользователь портала, оператор, публичный
 * пользователь, посторонний и анонимный. Публичный доступ к порталу не даёт прав на ассистента.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=test", "email.notify=admin@example.com",
                "email.from=noreply@example.com", "email.domain=example.com"})
@DisplayName("ИИ-ассистент: права доступа (HTTP)")
class AiAssistantAccessIT extends AbstractAiAssistantIT {

    private static final String OWNER_EMAIL = "ai-access-owner@example.com";
    private static final String TRUSTED_EMAIL = "ai-access-trusted@example.com";
    private static final String OPERATOR_EMAIL = "ai-access-operator@example.com";
    private static final String PUBLIC_EMAIL = "ai-access-public@example.com";
    private static final String STRANGER_EMAIL = "ai-access-stranger@example.com";

    @LocalServerPort
    private int serverPort;

    @Autowired
    private UserRepository userRepository;

    private AiIntegrationTestSupport support;
    private long publicPortalId;
    private long privatePortalId;
    private String ownerToken;

    @BeforeEach
    void setUp() throws Exception {
        support = new AiIntegrationTestSupport(serverPort, userRepository);
        support.ensureUser(OWNER_EMAIL, UserRole.ROLE_USER);
        UserModel trusted = support.ensureUser(TRUSTED_EMAIL, UserRole.ROLE_USER);
        support.ensureUser(OPERATOR_EMAIL, UserRole.ROLE_OPERATOR);
        support.ensureUser(PUBLIC_EMAIL, UserRole.ROLE_USER);
        support.ensureUser(STRANGER_EMAIL, UserRole.ROLE_USER);
        ownerToken = support.token(OWNER_EMAIL);
        publicPortalId = support.createPortal(ownerToken, "Портал доступа " + System.nanoTime());
        support.addPortalUsers(ownerToken, publicPortalId, Set.of(trusted.getId()));
        support.setPortalPublic(ownerToken, publicPortalId, true);
        privatePortalId = support.createPortal(ownerToken, "Приватный портал " + System.nanoTime());
    }

    @Test
    @DisplayName("GET настроек владельцем → 200")
    void getAssistant_owner_returnsOk() throws Exception {

        // given
        String path = assistantPath(publicPortalId);

        // when
        HttpResponse<String> response = support.get(path, ownerToken);

        // then
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    @Test
    @DisplayName("GET настроек доверенным пользователем → 200")
    void getAssistant_trusted_returnsOk() throws Exception {

        // given
        String trustedToken = support.token(TRUSTED_EMAIL);

        // when
        HttpResponse<String> response = support.get(assistantPath(publicPortalId), trustedToken);

        // then
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    @Test
    @DisplayName("GET настроек оператором → 200")
    void getAssistant_operator_returnsOk() throws Exception {

        // given
        String operatorToken = support.token(OPERATOR_EMAIL);

        // when
        HttpResponse<String> response = support.get(assistantPath(privatePortalId), operatorToken);

        // then
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    @Test
    @DisplayName("GET настроек публичным пользователем публичного портала → 403")
    void getAssistant_publicUser_returnsForbidden() throws Exception {

        // given
        String publicToken = support.token(PUBLIC_EMAIL);

        // when
        HttpResponse<String> response = support.get(assistantPath(publicPortalId), publicToken);

        // then
        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("GET настроек посторонним на приватном портале → 403")
    void getAssistant_strangerPrivatePortal_returnsForbidden() throws Exception {

        // given
        String strangerToken = support.token(STRANGER_EMAIL);

        // when
        HttpResponse<String> response = support.get(assistantPath(privatePortalId), strangerToken);

        // then
        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("GET настроек без токена → 401")
    void getAssistant_anonymous_returnsUnauthorized() throws Exception {

        // given
        // when
        HttpResponse<String> response = support.get(assistantPath(publicPortalId), null);

        // then
        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("PUT настроек публичным пользователем → 403")
    void putAssistant_publicUser_returnsForbidden() throws Exception {

        // given
        String publicToken = support.token(PUBLIC_EMAIL);

        // when
        HttpResponse<String> response = support.put(assistantPath(publicPortalId),
                AiIntegrationTestSupport.assistantSettings(), publicToken);

        // then
        assertThat(response.statusCode()).isEqualTo(403);
    }

    private String assistantPath(long portalId) {
        return "/api/v1/portals/" + portalId + "/ai-assistant";
    }
}
