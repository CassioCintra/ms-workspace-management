package io.github.cassiocintra.workspace_management;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
class ApplicationFlowTest {

    private static final List<String> CALLS = new CopyOnWriteArrayList<>();
    private static final Map<String, Integer> FAILURES = new ConcurrentHashMap<>();
    private static HttpServer otherServices;

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @MockitoBean JwtDecoder jwtDecoder;

    private UUID workspace;

    @DynamicPropertySource
    static void startOtherServices(DynamicPropertyRegistry registry) throws IOException {
        otherServices = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        otherServices.createContext("/", ApplicationFlowTest::answer);
        otherServices.start();
        var url = "http://localhost:" + otherServices.getAddress().getPort();
        registry.add("SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUERURI", () -> url);
        registry.add("MS_AUTH_URL", () -> url);
        registry.add("FEATURE_FLAGS_URL", () -> url + "/feature-flag/v1");
    }

    @AfterAll
    static void stopOtherServices() {
        otherServices.stop(0);
    }

    @BeforeEach
    void createWorkspace() {
        CALLS.clear();
        FAILURES.clear();
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none").subject(call.getArgument(0)).build());
        workspace = newWorkspace();
    }

    @Test
    void shouldCreateTheApplicationAndShowTheSecretOnlyOnce() throws Exception {
        var created = body(create("Checkout").andExpect(status().isCreated()));

        var clientId = JsonPath.<String>read(created, "$.clientId");
        assertThat(clientId).matches("app-[0-9a-f-]{36}");
        assertThat(JsonPath.<String>read(created, "$.clientSecret")).isEqualTo("first-secret");
        assertThat(CALLS).containsExactly(
                "PUT /feature-flag/v1/internal/workspaces/" + workspace + "/read-access Bearer service-token ",
                "POST /internal/applications Bearer service-token "
                        + "{\"clientId\":\"" + clientId + "\",\"workspaceId\":\"" + workspace + "\"}");

        var listed = body(list().andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Checkout"))
                .andExpect(jsonPath("$[0].clientId").value(clientId))
                .andExpect(jsonPath("$[0].createdBy").value("admin"))
                .andExpect(jsonPath("$[0].createdAt").exists()));
        assertThat(listed).doesNotContainIgnoringCase("secret");
    }

    @Test
    void shouldReturn409WhenAnActiveApplicationHasTheSameName() throws Exception {
        create("Checkout").andExpect(status().isCreated());
        CALLS.clear();

        create("Checkout").andExpect(status().isConflict());
        create(" checkout ").andExpect(status().isConflict());

        assertThat(CALLS).isEmpty();
    }

    @Test
    void shouldAllowTheSameNameInAnotherWorkspace() throws Exception {
        create("Checkout").andExpect(status().isCreated());
        workspace = newWorkspace();

        create("Checkout").andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void shouldReturn400WhenTheNameIsBlank(String name) throws Exception {
        create(name).andExpect(status().isBadRequest());

        assertThat(CALLS).isEmpty();
    }

    @Test
    void shouldNotCreateAnythingWhenTheReadAccessIsNotGranted() throws Exception {
        FAILURES.put("PUT", 500);

        create("Checkout").andExpect(status().isServiceUnavailable());

        assertThat(CALLS).noneMatch(call -> call.startsWith("POST"));
        list().andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldUndoTheRegistrationWhenTheClientIsNotCreated() throws Exception {
        FAILURES.put("POST", 500);

        create("Checkout").andExpect(status().isServiceUnavailable());

        assertThat(CALLS.getLast()).startsWith("DELETE /internal/applications/app-");
        list().andExpect(jsonPath("$.length()").value(0));
        FAILURES.clear();
        create("Checkout").andExpect(status().isCreated());
    }

    @Test
    void shouldRecoverFromAnExpiredServiceToken() throws Exception {
        FAILURES.put("PUT", 401);
        create("Checkout").andExpect(status().isServiceUnavailable());
        FAILURES.clear();

        create("Checkout").andExpect(status().isCreated());
    }

    @Test
    void shouldGenerateANewSecret() throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");

        perform(post("/workspaces/{id}/applications/{application}/secret", workspace, application))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(application))
                .andExpect(jsonPath("$.clientSecret").value("second-secret"));
    }

    @Test
    void shouldKeepTheHistoryAndFreeTheNameWhenTheApplicationIsRevoked() throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");

        revoke(application).andExpect(status().isNoContent());

        assertThat(CALLS.getLast()).startsWith("DELETE /internal/applications/app-");
        list().andExpect(jsonPath("$.length()").value(0));
        revoke(application).andExpect(status().isNotFound());
        perform(post("/workspaces/{id}/applications/{application}/secret", workspace, application))
                .andExpect(status().isNotFound());
        create("Checkout").andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM applications WHERE workspace_id = ? AND revoked_at IS NOT NULL", Integer.class, workspace))
                .isEqualTo(1);
    }

    @Test
    void shouldStayActiveWhenTheRevocationFails() throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");
        FAILURES.put("DELETE", 500);

        revoke(application).andExpect(status().isServiceUnavailable());

        list().andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void shouldRevokeWhenTheClientNoLongerExists() throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");
        FAILURES.put("DELETE", 404);

        revoke(application).andExpect(status().isNoContent());
    }

    @Test
    void shouldReturn404ForAnApplicationOfAnotherWorkspace() throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");
        workspace = newWorkspace();
        CALLS.clear();

        revoke(application).andExpect(status().isNotFound());
        perform(post("/workspaces/{id}/applications/{application}/secret", workspace, application))
                .andExpect(status().isNotFound());

        assertThat(CALLS).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"editor", "viewer", "stranger"})
    void shouldReturn403WhenTheUserIsNotAnAdmin(String user) throws Exception {
        var application = JsonPath.<String>read(body(create("Checkout")), "$.id");
        CALLS.clear();

        for (var request : List.of(
                post("/workspaces/{id}/applications", workspace).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Other\"}"),
                get("/workspaces/{id}/applications", workspace),
                post("/workspaces/{id}/applications/{application}/secret", workspace, application),
                delete("/workspaces/{id}/applications/{application}", workspace, application))) {
            mockMvc.perform(request.header("Authorization", "Bearer " + user)).andExpect(status().isForbidden());
        }

        assertThat(CALLS).isEmpty();
    }

    private UUID newWorkspace() {
        var id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO workspaces (id, name, slug, owner_id) VALUES (?, 'Test', ?, 'admin')", id, "test-" + id);
        for (var role : List.of("ADMIN", "EDITOR", "VIEWER")) {
            jdbcTemplate.update("INSERT INTO workspace_members (workspace_id, user_id, role) VALUES (?, ?, ?)",
                    id, role.toLowerCase(), role);
        }
        return id;
    }

    private ResultActions create(String name) throws Exception {
        return perform(post("/workspaces/{id}/applications", workspace)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"));
    }

    private ResultActions list() throws Exception {
        return perform(get("/workspaces/{id}/applications", workspace));
    }

    private ResultActions revoke(String application) throws Exception {
        return perform(delete("/workspaces/{id}/applications/{application}", workspace, application));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer admin"));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static void answer(HttpExchange exchange) throws IOException {
        var method = exchange.getRequestMethod();
        var path = exchange.getRequestURI().getPath();
        var requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (path.equals("/oauth2/token")) {
            respond(exchange, 200, "{\"access_token\":\"service-token\",\"token_type\":\"Bearer\",\"expires_in\":300}");
            return;
        }
        CALLS.add(method + " " + path + " " + exchange.getRequestHeaders().getFirst("Authorization") + " " + requestBody);
        if (FAILURES.containsKey(method)) respond(exchange, FAILURES.get(method), "{}");
        else if (path.equals("/internal/applications")) respond(exchange, 201, "{\"clientSecret\":\"first-secret\"}");
        else if (path.endsWith("/secret")) respond(exchange, 200, "{\"clientSecret\":\"second-secret\"}");
        else respond(exchange, 204, "");
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
