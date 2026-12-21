package com.ukhanov.realhelpdesk.core.security.keycloak.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Bearer-токен SSE: query-параметр допустим только для GET /notifications/stream")
class SseBearerTokenResolverTest {

    private static final String TOKEN = "test-token";

    private final SseBearerTokenResolver resolver = new SseBearerTokenResolver();

    @Test
    @DisplayName("Заголовок Authorization на SSE-потоке — токен извлекается")
    void resolve_authorizationHeaderOnStream_returnsToken() {

        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", SseBearerTokenResolver.SSE_PATH);
        request.addHeader("Authorization", "Bearer " + TOKEN);

        // when
        String resolved = resolver.resolve(request);

        // then
        assertThat(resolved).isEqualTo(TOKEN);
    }

    @Test
    @DisplayName("access_token в query на GET /notifications/stream — токен извлекается")
    void resolve_accessTokenQueryOnStream_returnsToken() {

        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", SseBearerTokenResolver.SSE_PATH);
        request.setParameter("access_token", TOKEN);

        // when
        String resolved = resolver.resolve(request);

        // then
        assertThat(resolved).isEqualTo(TOKEN);
    }

    @Test
    @DisplayName("access_token в query на другом эндпоинте — токен не извлекается")
    void resolve_accessTokenQueryOutsideStream_returnsNull() {

        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/notifications/wait");
        request.setParameter("access_token", TOKEN);

        // when
        String resolved = resolver.resolve(request);

        // then
        assertThat(resolved).isNull();
    }

    @Test
    @DisplayName("access_token в query на не-GET запросе к /notifications/stream — токен не извлекается")
    void resolve_accessTokenQueryOnStreamWithoutGet_returnsNull() {

        // given
        MockHttpServletRequest request = new MockHttpServletRequest("POST", SseBearerTokenResolver.SSE_PATH);
        request.setParameter("access_token", TOKEN);

        // when
        String resolved = resolver.resolve(request);

        // then
        assertThat(resolved).isNull();
    }
}
