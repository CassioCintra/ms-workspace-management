package io.github.cassiocintra.workspace_management;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class RequestLogTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @BeforeEach
    void authenticate() {
        when(jwtDecoder.decode(anyString())).thenReturn(Jwt.withTokenValue("token")
                .header("alg", "none").subject("ana").claim("email", "ana@example.com").build());
    }

    @Test
    void shouldTellTheWholeStoryOfTheWorkspaceCreation(CapturedOutput output) throws Exception {
        var slug = "acme-" + UUID.randomUUID();

        var id = createWorkspace(slug);

        assertThat(messagesOf(output, "trace-create"))
                .map(message -> message.replaceFirst("eventId=[^,]+", "eventId=any"))
                .startsWith(
                        "→ POST /workspaces",
                        "Creating workspace [slug=" + slug + ", ownerId=ana]",
                        "Workspace persisted [workspaceId=" + id + ", slug=" + slug + "]",
                        "Member persisted [workspaceId=" + id + ", userId=ana, role=ADMIN]",
                        "Event stored in outbox [eventId=any, topic=workspace.events, action=WORKSPACE_CREATED, workspaceId=" + id
                                + ", resourceId=" + id + ", actorId=ana]",
                        "Workspace created [workspaceId=" + id + ", slug=" + slug + "]")
                .last().asString().startsWith("← POST /workspaces [Status:201");
    }

    @Test
    void shouldTellWhyTheLastAdminKeepsTheRole(CapturedOutput output) throws Exception {
        var id = createWorkspace("acme-" + UUID.randomUUID());

        mockMvc.perform(authenticated(patch("/workspaces/{id}/members/ana/role", id), "trace-role")
                .content("{\"role\": \"VIEWER\"}"));

        assertThat(messagesOf(output, "trace-role"))
                .contains("Changing member role [workspaceId=" + id + ", userId=ana, role=VIEWER]")
                .anyMatch(message -> message.startsWith("Workspace would lose its last admin"))
                .noneMatch(message -> message.startsWith("Member role changed"))
                .last().asString().contains("[Status:409");
    }

    @Test
    void shouldNotLogTheTokenOfAnUnknownInvite(CapturedOutput output) throws Exception {
        mockMvc.perform(authenticated(get("/invites/secret-token/info"), "trace-info"));
        mockMvc.perform(authenticated(post("/invites/accept"), "trace-accept").content("{\"token\": \"secret-token\"}"));

        assertThat(messagesOf(output, "trace-info")).last().asString().contains("[Status:404");
        assertThat(messagesOf(output, "trace-accept")).last().asString().contains("[Status:404");
        assertThat(messagesOf(output, "trace-info")).noneMatch(message -> message.contains("secret-token"));
        assertThat(messagesOf(output, "trace-accept")).noneMatch(message -> message.contains("secret-token"));
    }

    private String createWorkspace(String slug) throws Exception {
        var response = mockMvc.perform(authenticated(post("/workspaces"), "trace-create")
                        .content("{\"name\": \"Acme\", \"slug\": \"" + slug + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request, String correlator) {
        return request
                .header("Authorization", "Bearer token")
                .header("X-Correlator", correlator)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private static List<String> messagesOf(CapturedOutput output, String correlator) {
        return output.toString().lines()
                .filter(line -> line.contains("[" + correlator + "]"))
                .map(line -> line.substring(line.indexOf(" - ") + 3))
                .toList();
    }
}
