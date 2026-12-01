package com.safeway.tech.auth.core.application;

import com.safeway.tech.auth.core.exception.InvalidCredentialsException;
import com.safeway.tech.auth.core.model.AuthUser;
import com.safeway.tech.auth.core.model.IssuedToken;
import com.safeway.tech.auth.core.port.LoadAuthUserPort;
import com.safeway.tech.auth.core.port.PasswordVerifierPort;
import com.safeway.tech.auth.core.port.RefreshTokenPort;
import com.safeway.tech.auth.core.port.TokenIssuerPort;

public class LoginUseCase {

    private final LoadAuthUserPort loadAuthUserPort;
    private final PasswordVerifierPort passwordVerifierPort;
    private final TokenIssuerPort tokenIssuerPort;
    private final RefreshTokenPort refreshTokenPort;

    public LoginUseCase(
            LoadAuthUserPort loadAuthUserPort,
            PasswordVerifierPort passwordVerifierPort,
            TokenIssuerPort tokenIssuerPort,
            RefreshTokenPort refreshTokenPort
    ) {
        this.loadAuthUserPort = loadAuthUserPort;
        this.passwordVerifierPort = passwordVerifierPort;
        this.tokenIssuerPort = tokenIssuerPort;
        this.refreshTokenPort = refreshTokenPort;
    }

    public LoginResult execute(LoginCommand command) {
        AuthUser authUser = loadAuthUserPort.findByEmail(command.email())
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordVerifierPort.matches(command.password(), authUser.passwordHash())) {
            throw new InvalidCredentialsException();
        }

        IssuedToken accessToken = tokenIssuerPort.issueFor(authUser);
        IssuedToken refreshToken = refreshTokenPort.issueFor(authUser.id());

        return new LoginResult(
                accessToken.value(),
                accessToken.expiresIn(),
                authUser.name(),
                authUser.id(),
                authUser.transportId(),
                refreshToken.value(),
                refreshToken.expiresIn()
        );
    }
}

