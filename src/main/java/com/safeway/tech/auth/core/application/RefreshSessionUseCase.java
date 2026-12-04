package com.safeway.tech.auth.core.application;

import com.safeway.tech.auth.core.exception.InvalidCredentialsException;
import com.safeway.tech.auth.core.model.AuthUser;
import com.safeway.tech.auth.core.model.IssuedToken;
import com.safeway.tech.auth.core.port.LoadAuthUserPort;
import com.safeway.tech.auth.core.port.RefreshTokenPort;
import com.safeway.tech.auth.core.port.TokenIssuerPort;

import java.util.UUID;

public class RefreshSessionUseCase {

    private final RefreshTokenPort refreshTokenPort;
    private final LoadAuthUserPort loadAuthUserPort;
    private final TokenIssuerPort tokenIssuerPort;

    public RefreshSessionUseCase(
            RefreshTokenPort refreshTokenPort,
            LoadAuthUserPort loadAuthUserPort,
            TokenIssuerPort tokenIssuerPort
    ) {
        this.refreshTokenPort = refreshTokenPort;
        this.loadAuthUserPort = loadAuthUserPort;
        this.tokenIssuerPort = tokenIssuerPort;
    }

    public LoginResult refresh(String rawRefreshToken) {
        UUID userId = refreshTokenPort.consumeAndValidate(rawRefreshToken)
                .orElseThrow(InvalidCredentialsException::new);

        AuthUser authUser = loadAuthUserPort.findById(userId)
                .orElseThrow(InvalidCredentialsException::new);

        IssuedToken accessToken = tokenIssuerPort.issueFor(authUser);
        IssuedToken rotatedRefreshToken = refreshTokenPort.issueFor(authUser.id());

        return new LoginResult(
                accessToken.value(),
                accessToken.expiresIn(),
                authUser.name(),
                authUser.id(),
                authUser.transportId(),
                rotatedRefreshToken.value(),
                rotatedRefreshToken.expiresIn()
        );
    }

    public void logout(String rawRefreshToken) {
        refreshTokenPort.revoke(rawRefreshToken);
    }
}
