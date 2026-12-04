package com.safeway.tech.api.dto.route.google;

import com.fasterxml.jackson.annotation.JsonAlias;

public record Vehicle(
        String id,
        @JsonAlias("intialLocation")
        Location initialLocation,
        Location finalLocation
) {
}
