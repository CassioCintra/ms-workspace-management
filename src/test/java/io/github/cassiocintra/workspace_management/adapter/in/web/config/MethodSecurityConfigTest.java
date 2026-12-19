package io.github.cassiocintra.workspace_management.adapter.in.web.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MethodSecurityConfigTest {

    @Test
    void shouldGrantLowerRolesToHigherRoles() {
        assertThat(rolesReachableFrom("ROLE_ADMIN")).containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_EDITOR", "ROLE_VIEWER");
        assertThat(rolesReachableFrom("ROLE_EDITOR")).containsExactlyInAnyOrder("ROLE_EDITOR", "ROLE_VIEWER");
        assertThat(rolesReachableFrom("ROLE_VIEWER")).containsExactly("ROLE_VIEWER");
    }

    private static List<String> rolesReachableFrom(String role) {
        return MethodSecurityConfig.roleHierarchy()
                .getReachableGrantedAuthorities(AuthorityUtils.createAuthorityList(role)).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
