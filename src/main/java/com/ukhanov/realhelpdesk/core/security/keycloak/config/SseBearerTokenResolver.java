package com.ukhanov.realhelpdesk.core.security.keycloak.config;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/**
 * Bearer-токен для SSE-потока оповещений: браузерный {@code EventSource} не умеет передавать заголовок
 * {@code Authorization}, поэтому только на {@code GET /api/v1/notifications/stream} допускается query-параметр
 * {@code access_token}. На остальных запросах действует стандартный резолвер — только заголовок.
 */
public final class SseBearerTokenResolver implements BearerTokenResolver {

    /** Путь SSE-потока: единственное место, где токен принимается в query-параметре. */
    public static final String SSE_PATH = "/api/v1/notifications/stream";

    private final BearerTokenResolver headerOnly = new DefaultBearerTokenResolver();
    private final DefaultBearerTokenResolver headerOrQuery = new DefaultBearerTokenResolver();

    public SseBearerTokenResolver() {
        headerOrQuery.setAllowUriQueryParameter(true);
    }

    @Override
    public String resolve(HttpServletRequest request) {
        if ("GET".equalsIgnoreCase(request.getMethod()) && SSE_PATH.equals(request.getRequestURI())) {
            return headerOrQuery.resolve(request);
        }
        return headerOnly.resolve(request);
    }
}
