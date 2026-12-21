package io.github.cassiocintra.workspace_management.adapter.in.web.filter;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrelatorFilterTest {

    CorrelatorFilter sut = new CorrelatorFilter();

    @ParameterizedTest
    @ValueSource(strings = {"/users/v1/actuator/health", "/users/v1/actuator/prometheus"})
    @ExtendWith(OutputCaptureExtension.class)
    void shouldNotLogMonitoringRequests(String uri, CapturedOutput output) throws Exception {
        sut.doFilter(requestTo(uri), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(output).doesNotContain("/actuator/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users/v1/any/actuator/health", "/users/v1/actuator/health/other", "/users/v1/actuator/prometheus/other", "/users/v1/any"})
    @ExtendWith(OutputCaptureExtension.class)
    void shouldLogOtherRequests(String uri, CapturedOutput output) throws Exception {
        sut.doFilter(requestTo(uri), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(output).contains("→ GET " + uri, "← GET " + uri);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldNotLogTheInviteToken(CapturedOutput output) throws Exception {
        sut.doFilter(requestTo("/users/v1/invites/secret-token/info"), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(output)
                .contains("→ GET /users/v1/invites/***/info", "← GET /users/v1/invites/***/info")
                .doesNotContain("secret-token");
    }

    @Test
    void shouldNotHideFailures() {
        var failure = new ServletException("failure");

        assertThatThrownBy(() -> sut.doFilter(requestTo("/any"), new MockHttpServletResponse(), (request, response) -> {
            throw failure;
        })).isSameAs(failure);
    }

    private static MockHttpServletRequest requestTo(String uri) {
        var request = new MockHttpServletRequest("GET", uri);
        request.setContextPath("/users/v1");
        return request;
    }
}
