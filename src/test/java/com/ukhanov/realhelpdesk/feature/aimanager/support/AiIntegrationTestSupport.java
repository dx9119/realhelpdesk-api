package com.ukhanov.realhelpdesk.feature.aimanager.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.ukhanov.realhelpdesk.config.TestAuthenticationConfiguration;
import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.core.security.user.model.UserRole;
import com.ukhanov.realhelpdesk.core.security.user.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * HTTP-обвязка интеграционных тестов ИИ-ассистента: реальный HTTP к поднятому приложению, тестовые bearer-токены
 * (Keycloak подменён {@link TestAuthenticationConfiguration}) и подготовка пользователей/порталов/заявок. Модель
 * провайдера в профиле test — fake {@code ChatModel}, сеть наружу не ходит.
 */
public final class AiIntegrationTestSupport {

    private static final int PORTAL_LIMIT = 100;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final String baseUrl;
    private final UserRepository userRepository;

    public AiIntegrationTestSupport(int port, UserRepository userRepository) {
        this.baseUrl = "http://localhost:" + port;
        this.userRepository = userRepository;
    }

    /** Создаёт или находит пользователя с нужной ролью и завышенным лимитом порталов (тесты создают порталы часто). */
    public UserModel ensureUser(String email, UserRole role) {
        UserModel user = userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            UserModel created = new UserModel();
            created.setEmail(email);
            created.setFirstName("Тест");
            created.setLastName("Тестов");
            created.setEmailVerified(true);
            return created;
        });
        user.setUserRole(role);
        user.setPortalCuntLimit(PORTAL_LIMIT);
        return userRepository.save(user);
    }

    public String token(String email) {
        return TestAuthenticationConfiguration.tokenFor(email);
    }

    public HttpResponse<String> get(String path, String bearer) throws Exception {
        return send(request(path, bearer).GET());
    }

    public HttpResponse<String> post(String path, Object body, String bearer) throws Exception {
        return send(request(path, bearer).POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
    }

    public HttpResponse<String> put(String path, Object body, String bearer) throws Exception {
        return send(request(path, bearer).PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
    }

    public JsonNode body(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body());
    }

    public long createPortal(String bearer, String name) throws Exception {
        HttpResponse<String> response = post("/api/v1/portals", Map.of("name", name, "description", "Описание"),
                bearer);
        assertThat(response.statusCode()).as("создание портала: %s", response.body()).isEqualTo(201);
        return body(response).get("id").asLong();
    }

    public long createTicket(String bearer, long portalId, String title) throws Exception {
        HttpResponse<String> response = post("/api/v1/portals/" + portalId + "/tickets",
                Map.of("title", title, "body", "Текст заявки"), bearer);
        assertThat(response.statusCode()).as("создание заявки: %s", response.body()).isEqualTo(201);
        return body(response).get("id").asLong();
    }

    public void addPortalUsers(String bearer, long portalId, Set<Long> userIds) throws Exception {
        HttpResponse<String> response = put("/api/v1/portals/" + portalId + "/settings/users",
                Map.of("userIds", userIds), bearer);
        assertThat(response.statusCode()).as("участники портала: %s", response.body()).isEqualTo(200);
    }

    public void setPortalPublic(String bearer, long portalId, boolean isPublic) throws Exception {
        HttpResponse<String> response = put("/api/v1/portals/" + portalId + "/settings/visibility",
                Map.of("isPublic", isPublic), bearer);
        assertThat(response.statusCode()).as("видимость портала: %s", response.body()).isEqualTo(204);
    }

    public void configureAssistant(String bearer, long portalId, Map<String, Object> settings) throws Exception {
        HttpResponse<String> response = put("/api/v1/portals/" + portalId + "/ai-assistant", settings, bearer);
        assertThat(response.statusCode()).as("настройки ассистента: %s", response.body()).isEqualTo(200);
    }

    public void enableAssistant(String bearer, long portalId) throws Exception {
        HttpResponse<String> response = post("/api/v1/portals/" + portalId + "/ai-assistant/enable", Map.of(),
                bearer);
        assertThat(response.statusCode()).as("включение ассистента: %s", response.body()).isEqualTo(200);
    }

    /** Полный набор обязательных настроек ассистента; тест меняет нужные поля и передаёт в PUT. */
    public static Map<String, Object> assistantSettings() {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("displayName", "Ассистент портала");
        settings.put("baseUrl", "http://provider.example.com/v1");
        settings.put("model", "test-model");
        settings.put("temperature", 0.2);
        settings.put("maxTokens", 1000);
        settings.put("timeoutSeconds", 60);
        settings.put("apiKey", "test-api-key");
        settings.put("replyMode", "DRAFT_ONLY");
        settings.put("knowledgeScope", "PORTAL_ONLY");
        settings.put("ticketScope", "ALL");
        settings.put("analyzeAttachments", false);
        settings.put("maskPii", true);
        settings.put("allowStatusChange", false);
        settings.put("allowPriorityChange", false);
        settings.put("allowChat", true);
        settings.put("autoAnalyzeOnCreate", false);
        settings.put("autoAnalyzeOnMessage", false);
        settings.put("maxArticles", 5);
        settings.put("maxKnowledgeChars", 8000);
        settings.put("maxInputChars", 12000);
        settings.put("maxAttachmentChars", 4000);
        settings.put("maxAttachmentBytes", 5242880);
        settings.put("dailyRequests", 100);
        settings.put("dailyTokens", 100000);
        settings.put("monthlyTokens", 2000000);
        settings.put("chatDailyRequests", 50);
        settings.put("batchDailyRequests", 10);
        settings.put("maxBatchSize", 50);
        settings.put("maxVariants", 1);
        return settings;
    }

    private HttpRequest.Builder request(String path, String bearer) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest");
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
