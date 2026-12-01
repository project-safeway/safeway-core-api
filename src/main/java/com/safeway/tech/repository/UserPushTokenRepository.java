package com.safeway.tech.repository;

import com.safeway.tech.domain.models.UserPushToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserPushTokenRepository extends JpaRepository<UserPushToken, UUID> {

    Optional<UserPushToken> findByToken(String token);

    List<UserPushToken> findByUserIdAndActiveTrue(UUID userId);

    List<UserPushToken> findByUserIdInAndActiveTrue(Collection<UUID> userIds);
}
