package com.safeway.tech.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigAuthoritiesTest {

    private SecurityConfig securityConfig;

    @BeforeEach
    void setUp() {
        securityConfig = new SecurityConfig();
        ReflectionTestUtils.setField(securityConfig, "serviceClientId", "safeway-core");
    }

    @Test
    void extractsRoleAuthorityFromUserJwt() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("role", "DRIVER")
                .build();

        Collection<GrantedAuthority> authorities = securityConfig.extractAuthorities(jwt);

        assertEquals(1, authorities.size());
        assertEquals("ROLE_DRIVER", authorities.iterator().next().getAuthority());
    }

    @Test
    void extractsServiceAuthorityForConfiguredServiceToken() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject("safeway-core")
                .claim("tokenType", "service")
                .build();

        Collection<GrantedAuthority> authorities = securityConfig.extractAuthorities(jwt);

        assertEquals(1, authorities.size());
        assertEquals("ROLE_SERVICE", authorities.iterator().next().getAuthority());
    }

    @Test
    void grantsNoAuthoritiesForUnknownServiceClient() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject("other-client")
                .claim("tokenType", "service")
                .build();

        Collection<GrantedAuthority> authorities = securityConfig.extractAuthorities(jwt);

        assertTrue(authorities.isEmpty());
    }
}
