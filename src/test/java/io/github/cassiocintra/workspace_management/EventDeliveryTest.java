package io.github.cassiocintra.workspace_management;

import com.jayway.jsonpath.JsonPath;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
class EventDeliveryTest {

    private static final String TOPIC = "workspace.events";

    private final UUID workspace = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired KafkaContainer kafka;
    @Autowired EventPublisher eventPublisher;
    @Autowired TransactionTemplate transaction;
    @MockitoBean JwtDecoder jwtDecoder;

    @BeforeEach
    void createWorkspace() {
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none").subject(call.getArgument(0)).claim("name", "Ana Lima").build());
        jdbcTemplate.update("INSERT INTO workspaces (id, name, slug, owner_id) VALUES (?, 'Test', ?, 'ana')", workspace, "test-" + workspace);
        for (var member : Map.of("ana", "ADMIN", "bob", "VIEWER").entrySet()) {
            jdbcTemplate.update("INSERT INTO workspace_members (workspace_id, user_id, name, role) VALUES (?, ?, ?, ?)",
                    workspace, member.getKey(), member.getKey().equals("bob") ? "Bob Reis" : "Ana Lima", member.getValue());
        }
    }

    @Test
    void shouldSendTheEventsAfterKafkaReturns() throws Exception {
        var docker = kafka.getDockerClient();
        docker.pauseContainerCmd(kafka.getContainerId()).exec();
        try {
            changeBobToEditor();
            mockMvc.perform(delete("/workspaces/{id}/members/bob", workspace)
                            .header("Authorization", "Bearer ana").header("X-Correlator", "my-correlator"))
                    .andExpect(status().isNoContent());
            assertThat(pendingEvents()).isEqualTo(2);
        } finally {
            docker.unpauseContainerCmd(kafka.getContainerId()).exec();
        }

        var events = receivedEvents(2);
        assertThat(events).extracting(event -> JsonPath.<String>read(event, "$.action"))
                .containsExactly("MEMBER_ROLE_CHANGED", "MEMBER_REMOVED");
        assertThat(events).allSatisfy(event -> {
            assertThat(JsonPath.<String>read(event, "$.correlator")).isEqualTo("my-correlator");
            assertThat(JsonPath.<String>read(event, "$.actorId")).isEqualTo("ana");
            assertThat(JsonPath.<String>read(event, "$.actorName")).isEqualTo("Ana Lima");
            assertThat(JsonPath.<String>read(event, "$.details.memberName")).isEqualTo("Bob Reis");
            assertThat(JsonPath.<String>read(event, "$.resourceId")).isEqualTo("bob");
            assertThat(JsonPath.<String>read(event, "$.occurredAt")).isNotBlank();
        });
        assertThat(JsonPath.<Map<String, String>>read(events.getFirst(), "$.details"))
                .isEqualTo(Map.of("memberName", "Bob Reis", "previousRole", "VIEWER", "role", "EDITOR"));
        await().atMost(Duration.ofSeconds(30)).until(() -> pendingEvents() == 0);
    }

    @Test
    void shouldDiscardTheEventWhenTheChangeIsUndone() {
        transaction.executeWithoutResult(status -> {
            eventPublisher.publish(WorkspaceAction.MEMBER_REMOVED, workspace, "ana", "bob", Map.of());
            status.setRollbackOnly();
        });

        assertThat(pendingEvents()).isZero();
    }

    @Test
    void shouldRefuseAnEventOutsideOfATransaction() {
        assertThatThrownBy(() -> eventPublisher.publish(WorkspaceAction.MEMBER_REMOVED, workspace, "ana", "bob", Map.of()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void changeBobToEditor() throws Exception {
        mockMvc.perform(patch("/workspaces/{id}/members/bob/role", workspace)
                        .header("Authorization", "Bearer ana").header("X-Correlator", "my-correlator")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"EDITOR\"}"))
                .andExpect(status().isNoContent());
    }

    private int pendingEvents() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM event_outbox WHERE message_key = ?", Integer.class, workspace.toString());
    }

    private List<String> receivedEvents(int expected) {
        var events = new LinkedHashMap<String, String>();
        try (var consumer = new KafkaConsumer<String, String>(Map.of(
                "bootstrap.servers", kafka.getBootstrapServers(), "group.id", "test-" + workspace,
                "auto.offset.reset", "earliest"), new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            await().atMost(Duration.ofSeconds(60)).until(() -> {
                consumer.poll(Duration.ofMillis(200)).forEach(event -> {
                    if (workspace.toString().equals(event.key())) {
                        events.putIfAbsent(JsonPath.read(event.value(), "$.eventId"), event.value());
                    }
                });
                return events.size() >= expected;
            });
        }
        return List.copyOf(events.values());
    }
}
