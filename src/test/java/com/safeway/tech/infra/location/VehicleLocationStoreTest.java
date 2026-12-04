package com.safeway.tech.infra.location;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleLocationStoreTest {

    @Test
    void encodesAndDecodesRedisSnapshotWithoutDataLoss() {
        UUID attendanceId = UUID.randomUUID();
        Instant now = Instant.ofEpochMilli(1764580000000L);
        VehicleLocationSnapshot original = new VehicleLocationSnapshot(
                attendanceId, -23.550520, -46.633308, 32.5, now);

        String encoded = RedisVehicleLocationStore.encode(original);
        Optional<VehicleLocationSnapshot> decoded = RedisVehicleLocationStore.decode(encoded);

        assertTrue(decoded.isPresent());
        assertEquals(attendanceId, decoded.get().attendanceId());
        assertEquals(-23.550520, decoded.get().latitude(), 0.000001);
        assertEquals(-46.633308, decoded.get().longitude(), 0.000001);
        assertEquals(32.5, decoded.get().speedKmh(), 0.01);
        assertEquals(now, decoded.get().updatedAt());
    }

    @Test
    void inMemoryStoreStoresClearsAndRespectsShortTtl() throws Exception {
        InMemoryVehicleLocationStore store = new InMemoryVehicleLocationStore();
        UUID transportId = UUID.randomUUID();
        VehicleLocationSnapshot snapshot = new VehicleLocationSnapshot(
                UUID.randomUUID(), -23.55, -46.63, null, Instant.now());

        store.save(transportId, snapshot, Duration.ofSeconds(30));
        assertTrue(store.findByTransportId(transportId).isPresent());

        store.clear(transportId);
        assertTrue(store.findByTransportId(transportId).isEmpty());

        store.save(transportId, snapshot, Duration.ofMillis(20));
        Thread.sleep(40);
        assertTrue(store.findByTransportId(transportId).isEmpty());
    }
}
