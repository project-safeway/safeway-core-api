package com.safeway.tech.infra.location;

import java.time.Instant;
import java.util.UUID;

public record VehicleLocationSnapshot(
        UUID attendanceId,
        double latitude,
        double longitude,
        Double speedKmh,
        Instant updatedAt
) {
}
