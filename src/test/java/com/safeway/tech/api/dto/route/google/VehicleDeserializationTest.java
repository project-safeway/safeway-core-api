package com.safeway.tech.api.dto.route.google;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class VehicleDeserializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void deserializesCanonicalInitialLocationField() throws Exception {
        String json = """
                {
                  "id": "v1",
                  "initialLocation": { "lat": -23.61, "lng": -46.55 },
                  "finalLocation": { "lat": -23.63, "lng": -46.56 }
                }
                """;

        Vehicle vehicle = objectMapper.readValue(json, Vehicle.class);

        assertNotNull(vehicle.initialLocation());
        assertEquals(-23.61, vehicle.initialLocation().lat());
        assertEquals(-46.55, vehicle.initialLocation().lng());
    }

    @Test
    void deserializesLegacyIntialLocationAliasForBackwardsCompatibility() throws Exception {
        String json = """
                {
                  "id": "v1",
                  "intialLocation": { "lat": -23.61, "lng": -46.55 },
                  "finalLocation": { "lat": -23.63, "lng": -46.56 }
                }
                """;

        Vehicle vehicle = objectMapper.readValue(json, Vehicle.class);

        assertNotNull(vehicle.initialLocation());
        assertEquals(-23.61, vehicle.initialLocation().lat());
        assertEquals(-46.55, vehicle.initialLocation().lng());
    }
}
