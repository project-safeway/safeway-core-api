package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.user.UserProfileRequest;
import com.safeway.tech.api.dto.user.UserResponse;
import com.safeway.tech.domain.enums.UserRole;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.repository.TransportRepository;
import com.safeway.tech.repository.UserRepository;
import com.safeway.tech.service.mappers.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceProfileTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TransportRepository transportRepository;
    @Mock
    private CurrentUserService currentUserService;
    @InjectMocks
    private UserService userService;

    @Test
    void savesTrimmedPixKeyAndMapsToUserResponse() {
        UUID userId = UUID.randomUUID();
        User user = baseUser(userId);
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("carlos@safeway.com", userId)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User updated = userService.updateCurrentUser(new UserProfileRequest(
                "Carlos Silva",
                "carlos@safeway.com",
                "11999998888",
                null,
                null,
                "  carlos@pix.com.br  "));

        assertEquals("carlos@pix.com.br", updated.getPixKey());
        UserResponse response = UserMapper.toResponse(updated, false);
        assertEquals("carlos@pix.com.br", response.pixKey());
    }

    @Test
    void clearsPixKeyWhenBlankStringIsProvided() {
        UUID userId = UUID.randomUUID();
        User user = baseUser(userId);
        user.setPixKey("11999998888");
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("carlos@safeway.com", userId)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User updated = userService.updateCurrentUser(new UserProfileRequest(
                "Carlos Silva",
                "carlos@safeway.com",
                "11999998888",
                null,
                null,
                "   "));

        assertNull(updated.getPixKey());
    }

    @Test
    void preservesExistingPixKeyWhenOmittedInRequest() {
        UUID userId = UUID.randomUUID();
        User user = baseUser(userId);
        user.setPixKey("chave-existente@pix.com");
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.existsByEmailAndIdNot("carlos@safeway.com", userId)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User updated = userService.updateCurrentUser(new UserProfileRequest(
                "Carlos Silva",
                "carlos@safeway.com",
                "11999998888",
                null,
                null,
                null));

        assertEquals("chave-existente@pix.com", updated.getPixKey());
    }

    private User baseUser(UUID id) {
        User user = new User();
        user.setId(id);
        user.setName("Carlos");
        user.setEmail("carlos@safeway.com");
        user.setPrimaryPhoneNumber("11999998888");
        user.setRole(UserRole.DRIVER);
        return user;
    }
}
