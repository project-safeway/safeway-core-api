package com.safeway.tech.auth.infrastructure.entrypoint.http;

import com.safeway.tech.auth.core.application.LoginCommand;
import com.safeway.tech.auth.core.application.LoginResult;
import com.safeway.tech.auth.core.application.LoginUseCase;
import com.safeway.tech.auth.core.application.PasswordResetUseCase;
import com.safeway.tech.auth.core.application.RefreshSessionUseCase;
import com.safeway.tech.auth.core.application.RegisterTransportCommand;
import com.safeway.tech.auth.core.application.RegisterUserCommand;
import com.safeway.tech.auth.core.application.RegisterUserUseCase;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.AuthResponseV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.ForgotPasswordRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.LoginRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.RefreshTokenRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.RegisterRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.ResetPasswordRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.ServiceTokenRequestV2;
import com.safeway.tech.auth.infrastructure.entrypoint.dto.ServiceTokenResponseV2;
import com.safeway.tech.auth.infrastructure.security.ServiceJwtTokenIssuer;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/auth/v2", "/auth"})
@RequiredArgsConstructor
public class AuthV2Controller {

    private final LoginUseCase loginUseCase;
    private final RefreshSessionUseCase refreshSessionUseCase;
    private final RegisterUserUseCase registerUserUseCase;
    private final PasswordResetUseCase passwordResetUseCase;
    private final ServiceJwtTokenIssuer serviceJwtTokenIssuer;

    @Value("${auth.v2.service-token.client-id:safeway-core}")
    private String serviceClientId;

    @Value("${auth.v2.service-token.client-secret:change-me}")
    private String serviceClientSecret;

    @PostMapping("/register")
    public ResponseEntity<String> register(@Valid @RequestBody RegisterRequestV2 request) {
        RegisterUserCommand command = new RegisterUserCommand(
                request.name(),
                request.email(),
                request.password(),
                request.phoneNumber(),
                new RegisterTransportCommand(
                        request.transport().licensePlate(),
                        request.transport().model(),
                        request.transport().capacity()
                )
        );

        registerUserUseCase.execute(command);
        return ResponseEntity.ok("User registered successfully!");
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponseV2> login(@Valid @RequestBody LoginRequestV2 request) {
        LoginResult result = loginUseCase.execute(new LoginCommand(request.email(), request.password()));
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseV2> refresh(@Valid @RequestBody RefreshTokenRequestV2 request) {
        LoginResult result = refreshSessionUseCase.refresh(request.refreshToken());
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequestV2 request) {
        refreshSessionUseCase.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    private AuthResponseV2 toAuthResponse(LoginResult result) {
        return new AuthResponseV2(
                result.accessToken(),
                result.expiresIn(),
                result.username(),
                result.userId(),
                result.transportId(),
                result.refreshToken(),
                result.refreshExpiresIn()
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<String> forgotPassword(@Valid @RequestBody ForgotPasswordRequestV2 request) {
        passwordResetUseCase.requestReset(request.email());
        return ResponseEntity.ok("Se o e-mail estiver cadastrado, enviamos um código de recuperação.");
    }

    @PostMapping("/reset-password")
    public ResponseEntity<String> resetPassword(@Valid @RequestBody ResetPasswordRequestV2 request) {
        passwordResetUseCase.resetPassword(request.email(), request.code(), request.newPassword());
        return ResponseEntity.ok("Senha redefinida com sucesso!");
    }

    @PostMapping("/token/service")
    public ResponseEntity<ServiceTokenResponseV2> issueServiceToken(@Valid @RequestBody ServiceTokenRequestV2 request) {
        if (!serviceClientId.equals(request.clientId()) || !serviceClientSecret.equals(request.clientSecret())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid service credentials");
        }

        var issuedToken = serviceJwtTokenIssuer.issueFor(request.clientId());
        return ResponseEntity.ok(new ServiceTokenResponseV2(issuedToken.value(), issuedToken.expiresIn()));
    }
}
