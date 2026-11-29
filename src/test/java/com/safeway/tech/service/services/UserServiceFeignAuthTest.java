package com.safeway.tech.service.services;

import com.safeway.tech.domain.enums.UserRole;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.repository.TransportRepository;
import com.safeway.tech.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceFeignAuthTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TransportRepository transportRepository;
    @Mock
    private CurrentUserService currentUserService;
    @InjectMocks
    private UserService userService;

    private final UUID currentUserId = UUID.randomUUID();
    private final UUID otherUserId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(userService, "serviceClientId", "safeway-core");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsUserToQueryOwnRecord() {
        authenticate(userJwt(currentUserId, UserRole.DRIVER));
        User user = userWithId(currentUserId);
        when(currentUserService.getCurrentUserId()).thenReturn(currentUserId);
        when(userRepository.findById(currentUserId)).thenReturn(Optional.of(user));

        assertEquals(user, userService.findByIdForFeign(currentUserId));
    }

    @Test
    void rejectsUserQueryingAnotherUser() {
        authenticate(userJwt(currentUserId, UserRole.GUARDIAN));
        when(currentUserService.getCurrentUserId()).thenReturn(currentUserId);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> userService.findByIdForFeign(otherUserId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(userRepository);
    }

    @Test
    void allowsAdminToQueryAnyUser() {
        authenticate(userJwt(currentUserId, UserRole.ADMIN));
        User target = userWithId(otherUserId);
        when(currentUserService.getCurrentUserId()).thenReturn(currentUserId);
        when(userRepository.findById(otherUserId)).thenReturn(Optional.of(target));

        assertEquals(target, userService.findByIdForFeign(otherUserId));
    }

    @Test
    void allowsConfiguredServiceTokenToQueryAnyUser() {
        authenticate(Jwt.withTokenValue("svc-token").header("alg", "RS256")
                .subject("safeway-core").claim("tokenType", "service").build());
        User target = userWithId(otherUserId);
        when(userRepository.findById(otherUserId)).thenReturn(Optional.of(target));

        assertEquals(target, userService.findByIdForFeign(otherUserId));
        verifyNoInteractions(currentUserService);
    }

    @Test
    void rejectsServiceTokenWithUnknownClientId() {
        authenticate(Jwt.withTokenValue("svc-token").header("alg", "RS256")
                .subject("unknown-client").claim("tokenType", "service").build());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> userService.findByIdForFeign(otherUserId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsUnauthenticatedRequest() {
        SecurityContextHolder.clearContext();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> userService.findByIdForFeign(otherUserId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(userRepository);
    }

    private Jwt userJwt(UUID userId, UserRole role) {
        return Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(userId.toString()).claim("role", role.name()).build();
    }

    private void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    private User userWithId(UUID id) {
        User user = new User();
        user.setId(id);
        user.setName("Test User");
        return user;
    }
}
