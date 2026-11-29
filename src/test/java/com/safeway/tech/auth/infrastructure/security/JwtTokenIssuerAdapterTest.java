package com.safeway.tech.auth.infrastructure.security;

import com.safeway.tech.auth.core.model.AuthUser;
import com.safeway.tech.auth.core.model.IssuedToken;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtTokenIssuerAdapterTest {

    @Test
    void issuesTokenWithRoleNomeUsuarioAndTransportClaims() {
        JwtEncoder encoder = mock(JwtEncoder.class);
        Jwt mockJwt = Jwt.withTokenValue("signed-jwt")
                .header("alg", "RS256")
                .subject("sub")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(encoder.encode(any(JwtEncoderParameters.class))).thenReturn(mockJwt);

        JwtTokenIssuerAdapter adapter = new JwtTokenIssuerAdapter(encoder);
        UUID userId = UUID.randomUUID();
        UUID transportId = UUID.randomUUID();
        AuthUser authUser = new AuthUser(userId, "Carlos Silva", "carlos@safeway.com", "hash", "DRIVER", transportId);

        IssuedToken issued = adapter.issueFor(authUser);

        assertEquals("signed-jwt", issued.value());

        ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(encoder).encode(captor.capture());
        JwtClaimsSet claims = captor.getValue().getClaims();

        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("DRIVER", claims.getClaimAsString("role"));
        assertEquals("Carlos Silva", claims.getClaimAsString("nomeUsuario"));
        assertEquals(transportId.toString(), claims.getClaimAsString("transport"));
    }
}
