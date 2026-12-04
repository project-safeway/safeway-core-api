package com.safeway.tech.api.controllers;

import com.safeway.tech.api.dto.user.PushTokenRequest;
import com.safeway.tech.api.dto.user.UserFeignResponse;
import com.safeway.tech.api.dto.user.UserProfileRequest;
import com.safeway.tech.api.dto.user.UserResponse;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.service.mappers.UserMapper;
import com.safeway.tech.service.services.PushNotificationService;
import com.safeway.tech.service.services.UserService;
import com.safeway.tech.service.services.UserPhotoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserPhotoService photoService;
    private final PushNotificationService pushNotificationService;

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser() {
        return ResponseEntity.ok(UserMapper.toResponse(userService.findCurrentUser(), photoService.hasCurrentUserPhoto()));
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponse> updateCurrentUser(@Valid @RequestBody UserProfileRequest request) {
        return ResponseEntity.ok(UserMapper.toResponse(userService.updateCurrentUser(request), photoService.hasCurrentUserPhoto()));
    }

    @PostMapping("/me/push-token")
    public ResponseEntity<Void> registerPushToken(@Valid @RequestBody PushTokenRequest request) {
        pushNotificationService.registerToken(request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me/push-token")
    public ResponseEntity<Void> removePushToken(@RequestParam(required = false) String token) {
        pushNotificationService.removeToken(token);
        return ResponseEntity.noContent().build();
    }

    /*

        Methods used by the Feign client.

     */

    @GetMapping("/feign/{userId}")
    public UserFeignResponse getUser(@PathVariable UUID userId) {
        User user = userService.findByIdForFeign(userId);
        return UserMapper.toFeignResponse(user);
    }
}
