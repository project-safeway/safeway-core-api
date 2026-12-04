package com.safeway.tech.auth.core.port;

import com.safeway.tech.auth.core.model.IssuedToken;

import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenPort {

    IssuedToken issueFor(UUID userId);

    Optional<UUID> consumeAndValidate(String rawToken);

    void revoke(String rawToken);

    void revokeAllForUser(UUID userId);
}
