package com.safeway.tech.auth.infrastructure.persistence;

import com.safeway.tech.auth.core.port.PasswordResetTokenPort;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public class RedisPasswordResetTokenAdapter implements PasswordResetTokenPort {

    private static final String KEY_PREFIX = "safeway:pwd-reset:";
    private static final int MAX_ATTEMPTS = 5;

    private final StringRedisTemplate redisTemplate;

    public RedisPasswordResetTokenAdapter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate);
    }

    @Override
    public void storeCode(String normalizedEmail, String codeHash, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isZero() || ttl.isNegative()) {
            ttl = Duration.ofSeconds(1);
        }
        String payload = encode(codeHash, expiresAt, 0);
        redisTemplate.opsForValue().set(key(normalizedEmail), payload, ttl);
    }

    @Override
    public boolean verifyAndConsume(String normalizedEmail, String codeHash, Instant now) {
        String redisKey = key(normalizedEmail);
        String raw = redisTemplate.opsForValue().get(redisKey);
        if (raw == null) {
            return false;
        }

        String[] parts = raw.split("\\|", 3);
        if (parts.length != 3) {
            redisTemplate.delete(redisKey);
            return false;
        }

        String storedHash = parts[0];
        Instant expiresAt = Instant.ofEpochMilli(Long.parseLong(parts[1]));
        int attempts = Integer.parseInt(parts[2]);

        if (now.isAfter(expiresAt)) {
            redisTemplate.delete(redisKey);
            return false;
        }

        if (MessageDigest.isEqual(
                storedHash.getBytes(StandardCharsets.UTF_8),
                codeHash.getBytes(StandardCharsets.UTF_8)
        )) {
            redisTemplate.delete(redisKey);
            return true;
        }

        int nextAttempts = attempts + 1;
        if (nextAttempts >= MAX_ATTEMPTS) {
            redisTemplate.delete(redisKey);
            return false;
        }

        Duration remaining = Duration.between(now, expiresAt);
        if (remaining.isZero() || remaining.isNegative()) {
            redisTemplate.delete(redisKey);
            return false;
        }
        redisTemplate.opsForValue().set(redisKey, encode(storedHash, expiresAt, nextAttempts), remaining);
        return false;
    }

    private String key(String normalizedEmail) {
        return KEY_PREFIX + normalizedEmail;
    }

    private String encode(String codeHash, Instant expiresAt, int attempts) {
        return codeHash + "|" + expiresAt.toEpochMilli() + "|" + attempts;
    }
}
