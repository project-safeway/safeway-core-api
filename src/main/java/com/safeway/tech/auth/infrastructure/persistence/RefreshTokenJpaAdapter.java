package com.safeway.tech.auth.infrastructure.persistence;

import com.safeway.tech.auth.core.model.IssuedToken;
import com.safeway.tech.auth.core.port.RefreshTokenPort;
import com.safeway.tech.domain.models.RefreshToken;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.repository.RefreshTokenRepository;
import com.safeway.tech.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RefreshTokenJpaAdapter implements RefreshTokenPort {

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;

    @Value("${auth.v2.refresh-token.expires-in-seconds:2592000}")
    private long expiresInSeconds = 2592000L;

    @Override
    @Transactional
    public IssuedToken issueFor(UUID userId) {
        User user = userRepository.getReferenceById(userId);
        String rawToken = generateRawToken();

        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setTokenHash(sha256Hex(rawToken));
        entity.setExpiresAt(Instant.now().plusSeconds(expiresInSeconds));
        refreshTokenRepository.save(entity);

        return new IssuedToken(rawToken, expiresInSeconds);
    }

    @Override
    @Transactional
    public Optional<UUID> consumeAndValidate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String hash = sha256Hex(rawToken.trim());
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        RefreshToken entity = found.get();
        Instant now = Instant.now();
        if (!entity.isActive() || entity.getRevokedAt() != null || !entity.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }

        entity.revoke();
        refreshTokenRepository.save(entity);
        return Optional.of(entity.getUser().getId());
    }

    @Override
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(sha256Hex(rawToken.trim()))
                .filter(RefreshToken::isActive)
                .ifPresent(entity -> {
                    entity.revoke();
                    refreshTokenRepository.save(entity);
                });
    }

    @Override
    @Transactional
    public void revokeAllForUser(UUID userId) {
        List<RefreshToken> active = refreshTokenRepository.findByUserIdAndActiveTrue(userId);
        for (RefreshToken entity : active) {
            entity.revoke();
        }
        if (!active.isEmpty()) {
            refreshTokenRepository.saveAll(active);
        }
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
