package com.safeway.tech.auth.core.port;

import com.safeway.tech.auth.core.model.AuthUser;

import java.util.Optional;
import java.util.UUID;

public interface LoadAuthUserPort {

    Optional<AuthUser> findByEmail(String email);

    Optional<AuthUser> findById(UUID id);
}
