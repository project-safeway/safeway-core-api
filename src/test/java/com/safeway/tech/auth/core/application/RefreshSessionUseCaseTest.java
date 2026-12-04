package com.safeway.tech.auth.core.application;

import com.safeway.tech.auth.core.exception.InvalidCredentialsException;
import com.safeway.tech.auth.core.model.AuthUser;
import com.safeway.tech.auth.core.model.IssuedToken;
import com.safeway.tech.auth.core.port.LoadAuthUserPort;
import com.safeway.tech.auth.core.port.RefreshTokenPort;
import com.safeway.tech.auth.core.port.TokenIssuerPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshSessionUseCaseTest {

    @Mock
    private RefreshTokenPort refreshTokenPort;
    @Mock
    private LoadAuthUserPort loadAuthUserPort;
    @Mock
    private TokenIssuerPort tokenIssuerPort;

    @InjectMocks
    private RefreshSessionUseCase useCase;

    @Test
    void rotatesRefreshTokenAndIssuesFreshAccessTokenForActiveUser() {
        UUID userId = UUID.randomUUID();
        UUID transportId = UUID.randomUUID();
        AuthUser user = new AuthUser(userId, "Carlos", "carlos@safeway.com", "hash", "DRIVER", transportId);

        when(refreshTokenPort.consumeAndValidate("rt-old")).thenReturn(Optional.of(userId));
        when(loadAuthUserPort.findById(userId)).thenReturn(Optional.of(user));
        when(tokenIssuerPort.issueFor(user)).thenReturn(new IssuedToken("jwt-new", 82800L));
        when(refreshTokenPort.issueFor(userId)).thenReturn(new IssuedToken("rt-new", 2592000L));

        LoginResult result = useCase.refresh("rt-old");

        assertEquals("jwt-new", result.accessToken());
        assertEquals(82800L, result.expiresIn());
        assertEquals("rt-new", result.refreshToken());
        assertEquals(2592000L, result.refreshExpiresIn());
        assertEquals(userId, result.userId());
        assertEquals(transportId, result.transportId());
    }

    @Test
    void rejectsInvalidExpiredOrRevokedRefreshTokenAndInactiveUser() {
        when(refreshTokenPort.consumeAndValidate("rt-bad")).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class, () -> useCase.refresh("rt-bad"));

        UUID inactiveUserId = UUID.randomUUID();
        when(refreshTokenPort.consumeAndValidate("rt-inactive")).thenReturn(Optional.of(inactiveUserId));
        when(loadAuthUserPort.findById(inactiveUserId)).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class, () -> useCase.refresh("rt-inactive"));
    }

    @Test
    void revokesRefreshTokenOnLogout() {
        useCase.logout("rt-active");
        verify(refreshTokenPort).revoke("rt-active");
    }
}
