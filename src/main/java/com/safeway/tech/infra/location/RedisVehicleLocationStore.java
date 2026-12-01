package com.safeway.tech.infra.location;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
public class RedisVehicleLocationStore implements VehicleLocationStore {

    private static final String KEY_PREFIX = "safeway:live-van:";

    private final StringRedisTemplate redisTemplate;

    public RedisVehicleLocationStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate);
    }

    @Override
    public void save(UUID transportId, VehicleLocationSnapshot snapshot, Duration ttl) {
        if (transportId == null || snapshot == null) {
            return;
        }
        Duration effectiveTtl = ttl != null && !ttl.isZero() && !ttl.isNegative()
                ? ttl
                : Duration.ofSeconds(30);
        try {
            redisTemplate.opsForValue().set(key(transportId), encode(snapshot), effectiveTtl);
        } catch (Exception ex) {
            log.warn("Failed to store live vehicle location in Redis: {}", ex.getMessage());
        }
    }

    @Override
    public Optional<VehicleLocationSnapshot> findByTransportId(UUID transportId) {
        if (transportId == null) {
            return Optional.empty();
        }
        try {
            String raw = redisTemplate.opsForValue().get(key(transportId));
            return decode(raw);
        } catch (Exception ex) {
            log.warn("Failed to read live vehicle location from Redis: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void clear(UUID transportId) {
        if (transportId == null) {
            return;
        }
        try {
            redisTemplate.delete(key(transportId));
        } catch (Exception ex) {
            log.warn("Failed to clear live vehicle location in Redis: {}", ex.getMessage());
        }
    }

    private String key(UUID transportId) {
        return KEY_PREFIX + transportId;
    }

    static String encode(VehicleLocationSnapshot s) {
        String speed = s.speedKmh() != null ? String.format(Locale.ROOT, "%.2f", s.speedKmh()) : "";
        return String.format(
                Locale.ROOT,
                "%s|%.6f|%.6f|%s|%d",
                s.attendanceId(),
                s.latitude(),
                s.longitude(),
                speed,
                s.updatedAt().toEpochMilli()
        );
    }

    static Optional<VehicleLocationSnapshot> decode(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String[] parts = raw.split("\\|", -1);
        if (parts.length != 5) {
            return Optional.empty();
        }
        try {
            UUID attendanceId = UUID.fromString(parts[0]);
            double lat = Double.parseDouble(parts[1]);
            double lng = Double.parseDouble(parts[2]);
            Double speed = parts[3].isBlank() ? null : Double.parseDouble(parts[3]);
            Instant updatedAt = Instant.ofEpochMilli(Long.parseLong(parts[4]));
            return Optional.of(new VehicleLocationSnapshot(attendanceId, lat, lng, speed, updatedAt));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
