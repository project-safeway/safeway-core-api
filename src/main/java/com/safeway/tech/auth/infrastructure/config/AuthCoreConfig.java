package com.safeway.tech.auth.infrastructure.config;

import com.safeway.tech.auth.core.application.LoginUseCase;
import com.safeway.tech.auth.core.application.PasswordResetUseCase;
import com.safeway.tech.auth.core.application.RefreshSessionUseCase;
import com.safeway.tech.auth.core.application.RegisterUserUseCase;
import com.safeway.tech.auth.core.port.LoadAuthUserPort;
import com.safeway.tech.auth.core.port.PasswordHasherPort;
import com.safeway.tech.auth.core.port.PasswordResetNotifierPort;
import com.safeway.tech.auth.core.port.PasswordResetTokenPort;
import com.safeway.tech.auth.core.port.PasswordVerifierPort;
import com.safeway.tech.auth.core.port.RefreshTokenPort;
import com.safeway.tech.auth.core.port.RegisterAuthUserPort;
import com.safeway.tech.auth.core.port.TokenIssuerPort;
import com.safeway.tech.auth.core.port.UpdateUserPasswordPort;
import com.safeway.tech.auth.infrastructure.persistence.InMemoryPasswordResetTokenAdapter;
import com.safeway.tech.auth.infrastructure.persistence.RedisPasswordResetTokenAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class AuthCoreConfig {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    public PasswordResetTokenPort redisPasswordResetTokenPort(StringRedisTemplate redisTemplate) {
        return new RedisPasswordResetTokenAdapter(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(PasswordResetTokenPort.class)
    public PasswordResetTokenPort inMemoryPasswordResetTokenPort() {
        return new InMemoryPasswordResetTokenAdapter();
    }

    @Bean
    public LoginUseCase loginUseCase(
            LoadAuthUserPort loadAuthUserPort,
            PasswordVerifierPort passwordVerifierPort,
            TokenIssuerPort tokenIssuerPort,
            RefreshTokenPort refreshTokenPort
    ) {
        return new LoginUseCase(loadAuthUserPort, passwordVerifierPort, tokenIssuerPort, refreshTokenPort);
    }

    @Bean
    public RefreshSessionUseCase refreshSessionUseCase(
            RefreshTokenPort refreshTokenPort,
            LoadAuthUserPort loadAuthUserPort,
            TokenIssuerPort tokenIssuerPort
    ) {
        return new RefreshSessionUseCase(refreshTokenPort, loadAuthUserPort, tokenIssuerPort);
    }

    @Bean
    public RegisterUserUseCase registerUserUseCase(
            RegisterAuthUserPort registerAuthUserPort,
            PasswordHasherPort passwordHasherPort
    ) {
        return new RegisterUserUseCase(registerAuthUserPort, passwordHasherPort);
    }

    @Bean
    public PasswordResetUseCase passwordResetUseCase(
            LoadAuthUserPort loadAuthUserPort,
            PasswordResetTokenPort tokenPort,
            PasswordResetNotifierPort notifierPort,
            PasswordHasherPort passwordHasherPort,
            UpdateUserPasswordPort updateUserPasswordPort
    ) {
        return new PasswordResetUseCase(
                loadAuthUserPort,
                tokenPort,
                notifierPort,
                passwordHasherPort,
                updateUserPasswordPort
        );
    }
}
