package com.safeway.tech.infra.location;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryVehicleLocationStore implements VehicleLocationStore {

    private record Entry(VehicleLocationSnapshot snapshot, Instant expiresAt) {
    }

    private final Map<UUID, Entry> store = new ConcurrentHashMap<>();

    @Override
    public void save(UUID transportId, VehicleLocationSnapshot snapshot, Duration ttl) {
        if (transportId == null || snapshot == null) {
            return;
        }
        Duration effectiveTtl = ttl != null && !ttl.isZero() && !ttl.isNegative()
                ? ttl
                : Duration.ofSeconds(30);
        store.put(transportId, new Entry(snapshot, Instant.now().plus(effectiveTtl)));
    }

    @Override
    public Optional<VehicleLocationSnapshot> findByTransportId(UUID transportId) {
        if (transportId == null) {
            return Optional.empty();
        }
        Entry entry = store.get(transportId);
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now().isAfter(entry.expiresAt())) {
            store.remove(transportId, entry);
            return Optional.empty();
        }
        return Optional.of(entry.snapshot());
    }

    @Override
    public void clear(UUID transportId) {
        if (transportId != null) {
            store.remove(transportId);
        }
    }
}
