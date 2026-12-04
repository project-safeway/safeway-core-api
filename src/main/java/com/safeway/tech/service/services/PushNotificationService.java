package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.user.PushTokenRequest;
import com.safeway.tech.domain.enums.PresenceStatusEnum;
import com.safeway.tech.domain.enums.RouteTypeEnum;
import com.safeway.tech.domain.enums.UserRole;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.domain.models.StudentAbsence;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.domain.models.UserPushToken;
import com.safeway.tech.infra.push.ExpoPushClient;
import com.safeway.tech.infra.push.ExpoPushMessage;
import com.safeway.tech.repository.GuardianStudentRepository;
import com.safeway.tech.repository.UserPushTokenRepository;
import com.safeway.tech.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushNotificationService {

    private static final String DEFAULT_CHANNEL = "default";
    private static final String DEFAULT_SOUND = "default";

    private final UserService userService;
    private final UserPushTokenRepository userPushTokenRepository;
    private final GuardianStudentRepository guardianStudentRepository;
    private final UserRepository userRepository;
    private final ExpoPushClient expoPushClient;

    @Transactional
    public void registerToken(PushTokenRequest request) {
        String token = request.token().trim();
        if (!isValidExpoPushToken(token)) {
            throw new IllegalArgumentException("Invalid Expo push token format");
        }

        User currentUser = userService.findCurrentUser();
        UserPushToken entity = userPushTokenRepository.findByToken(token)
                .orElseGet(UserPushToken::new);
        entity.setUser(currentUser);
        entity.setToken(token);
        entity.setPlatform(normalizePlatform(request.platform()));
        entity.restore();
        userPushTokenRepository.save(entity);
    }

    @Transactional
    public void removeToken(String token) {
        User currentUser = userService.findCurrentUser();
        if (token != null && !token.isBlank()) {
            userPushTokenRepository.findByToken(token.trim())
                    .filter(existing -> existing.getUser().getId().equals(currentUser.getId()))
                    .ifPresent(existing -> {
                        existing.markDeleted();
                        userPushTokenRepository.save(existing);
                    });
            return;
        }

        List<UserPushToken> activeTokens = userPushTokenRepository.findByUserIdAndActiveTrue(currentUser.getId());
        for (UserPushToken existing : activeTokens) {
            existing.markDeleted();
        }
        if (!activeTokens.isEmpty()) {
            userPushTokenRepository.saveAll(activeTokens);
        }
    }

    public void notifyPresenceChanged(
            Student student,
            PresenceStatusEnum previousStatus,
            PresenceStatusEnum newStatus,
            RouteTypeEnum routeType) {
        if (student == null || newStatus == null || Objects.equals(previousStatus, newStatus)) {
            return;
        }
        if (newStatus != PresenceStatusEnum.PRESENT && newStatus != PresenceStatusEnum.DELIVERED) {
            return;
        }

        List<UUID> guardianUserIds = guardianStudentRepository.findActiveGuardianUserIdsByStudentId(student.getId());
        if (guardianUserIds.isEmpty()) {
            return;
        }
        List<UserPushToken> tokens = userPushTokenRepository.findByUserIdInAndActiveTrue(guardianUserIds);
        if (tokens.isEmpty()) {
            return;
        }

        String firstName = firstName(student.getName());
        String title;
        String body;
        if (newStatus == PresenceStatusEnum.PRESENT) {
            title = "Embarque confirmado";
            body = firstName + " embarcou na van.";
        } else if (routeType == RouteTypeEnum.FROM_SCHOOL) {
            title = "Desembarque confirmado";
            body = firstName + " foi entregue em casa.";
        } else {
            title = "Entrega na escola";
            body = firstName + " foi entregue na escola.";
        }

        Map<String, Object> data = Map.of(
                "type", "ATTENDANCE_STATUS",
                "studentId", student.getId().toString(),
                "status", newStatus.name()
        );
        sendQuietly(tokens, title, body, data);
    }

    public void notifyDriverStudentAbsenceToday(Student student, StudentAbsence absence) {
        if (student == null || student.getTransport() == null || absence == null) {
            return;
        }
        User driver = userRepository
                .findFirstByTransportIdAndRoleAndActiveTrue(student.getTransport().getId(), UserRole.DRIVER)
                .orElse(null);
        if (driver == null) {
            return;
        }
        List<UserPushToken> tokens = userPushTokenRepository.findByUserIdAndActiveTrue(driver.getId());
        if (tokens.isEmpty()) {
            return;
        }

        String reason = absence.getReason();
        String body = student.getName() + " não vai na van hoje."
                + (reason != null && !reason.isBlank() ? " Motivo: " + reason : "");
        Map<String, Object> data = Map.of(
                "type", "STUDENT_ABSENCE",
                "studentId", student.getId().toString(),
                "absenceDate", absence.getAbsenceDate().toString()
        );
        sendQuietly(tokens, "Aviso de falta hoje", body, data);
    }

    static boolean isValidExpoPushToken(String token) {
        return token != null
                && ((token.startsWith("ExponentPushToken[") && token.endsWith("]"))
                || (token.startsWith("ExpoPushToken[") && token.endsWith("]")));
    }

    private void sendQuietly(List<UserPushToken> tokens, String title, String body, Map<String, Object> data) {
        List<ExpoPushMessage> messages = tokens.stream()
                .map(UserPushToken::getToken)
                .distinct()
                .map(t -> new ExpoPushMessage(t, title, body, DEFAULT_SOUND, DEFAULT_CHANNEL, data))
                .toList();
        if (messages.isEmpty()) {
            return;
        }
        try {
            expoPushClient.send(messages);
        } catch (Exception ex) {
            log.warn("Failed to deliver {} Expo push notification(s): {}", messages.size(), ex.getMessage());
        }
    }

    private String normalizePlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return null;
        }
        return platform.trim().toLowerCase(Locale.ROOT);
    }

    private String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Aluno";
        }
        return fullName.trim().split("\\s+")[0];
    }
}
