package com.safeway.tech.infra.location;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public interface VehicleLocationStore {

    void save(UUID transportId, VehicleLocationSnapshot snapshot, Duration ttl);

    Optional<VehicleLocationSnapshot> findByTransportId(UUID transportId);

    void clear(UUID transportId);
}
