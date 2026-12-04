package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.user.PushTokenRequest;
import com.safeway.tech.domain.enums.PresenceStatusEnum;
import com.safeway.tech.domain.enums.RouteTypeEnum;
import com.safeway.tech.domain.enums.UserRole;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.domain.models.StudentAbsence;
import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.domain.models.UserPushToken;
import com.safeway.tech.infra.push.ExpoPushClient;
import com.safeway.tech.infra.push.ExpoPushMessage;
import com.safeway.tech.repository.GuardianStudentRepository;
import com.safeway.tech.repository.UserPushTokenRepository;
import com.safeway.tech.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushNotificationServiceTest {

    @Mock
    private UserService userService;
    @Mock
    private UserPushTokenRepository userPushTokenRepository;
    @Mock
    private GuardianStudentRepository guardianStudentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ExpoPushClient expoPushClient;

    @InjectMocks
    private PushNotificationService service;

    @Test
    void registersAndReassignsValidExpoPushTokenAndRejectsInvalidFormat() {
        User currentUser = new User();
        currentUser.setId(UUID.randomUUID());

        UserPushToken existing = new UserPushToken();
        existing.setToken("ExponentPushToken[abc123]");
        existing.markDeleted();

        when(userService.findCurrentUser()).thenReturn(currentUser);
        when(userPushTokenRepository.findByToken("ExponentPushToken[abc123]")).thenReturn(Optional.of(existing));

        service.registerToken(new PushTokenRequest("  ExponentPushToken[abc123]  ", "ANDROID"));

        ArgumentCaptor<UserPushToken> captor = ArgumentCaptor.forClass(UserPushToken.class);
        verify(userPushTokenRepository).save(captor.capture());
        assertEquals(currentUser, captor.getValue().getUser());
        assertEquals("android", captor.getValue().getPlatform());
        assertTrue(captor.getValue().isActive());

        assertThrows(IllegalArgumentException.class,
                () -> service.registerToken(new PushTokenRequest("token-invalido", "android")));
    }

    @Test
    void removesSingleTokenOwnedByCurrentUser() {
        User currentUser = new User();
        currentUser.setId(UUID.randomUUID());
        UserPushToken existing = new UserPushToken();
        existing.setUser(currentUser);
        existing.setToken("ExponentPushToken[xyz]");

        when(userService.findCurrentUser()).thenReturn(currentUser);
        when(userPushTokenRepository.findByToken("ExponentPushToken[xyz]")).thenReturn(Optional.of(existing));

        service.removeToken("ExponentPushToken[xyz]");

        assertFalse(existing.isActive());
        verify(userPushTokenRepository).save(existing);
    }

    @Test
    @SuppressWarnings("unchecked")
    void notifiesGuardiansOnPresentAndDeliveredOnlyWhenStatusChanges() {
        Student student = new Student();
        student.setId(UUID.randomUUID());
        student.setName("Enzo Silva");

        UUID guardianUserId = UUID.randomUUID();
        UserPushToken token = new UserPushToken();
        token.setToken("ExponentPushToken[guardian-1]");

        when(guardianStudentRepository.findActiveGuardianUserIdsByStudentId(student.getId()))
                .thenReturn(List.of(guardianUserId));
        when(userPushTokenRepository.findByUserIdInAndActiveTrue(List.of(guardianUserId)))
                .thenReturn(List.of(token));

        service.notifyPresenceChanged(student, null, PresenceStatusEnum.PRESENT, RouteTypeEnum.TO_SCHOOL);
        service.notifyPresenceChanged(student, PresenceStatusEnum.PRESENT, PresenceStatusEnum.DELIVERED,
                RouteTypeEnum.TO_SCHOOL);
        service.notifyPresenceChanged(student, PresenceStatusEnum.PRESENT, PresenceStatusEnum.DELIVERED,
                RouteTypeEnum.FROM_SCHOOL);

        // Status repetido ou ABSENT não dispara notificação
        service.notifyPresenceChanged(student, PresenceStatusEnum.PRESENT, PresenceStatusEnum.PRESENT,
                RouteTypeEnum.TO_SCHOOL);
        service.notifyPresenceChanged(student, null, PresenceStatusEnum.ABSENT, RouteTypeEnum.TO_SCHOOL);

        ArgumentCaptor<List<ExpoPushMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(expoPushClient, org.mockito.Mockito.times(3)).send(captor.capture());

        List<List<ExpoPushMessage>> sent = captor.getAllValues();
        assertEquals("Enzo embarcou na van.", sent.get(0).get(0).body());
        assertEquals("Enzo foi entregue na escola.", sent.get(1).get(0).body());
        assertEquals("Enzo foi entregue em casa.", sent.get(2).get(0).body());
    }

    @Test
    @SuppressWarnings("unchecked")
    void notifiesDriverOnTodayAbsenceAndSwallowsDeliveryErrors() {
        Transport transport = new Transport();
        transport.setId(UUID.randomUUID());
        Student student = new Student();
        student.setId(UUID.randomUUID());
        student.setName("Enzo Silva");
        student.setTransport(transport);

        User driver = new User();
        driver.setId(UUID.randomUUID());
        UserPushToken driverToken = new UserPushToken();
        driverToken.setToken("ExponentPushToken[driver-1]");

        StudentAbsence absence = new StudentAbsence();
        absence.setAbsenceDate(LocalDate.now());
        absence.setReason("Consulta médica");

        when(userRepository.findFirstByTransportIdAndRoleAndActiveTrue(transport.getId(), UserRole.DRIVER))
                .thenReturn(Optional.of(driver));
        when(userPushTokenRepository.findByUserIdAndActiveTrue(driver.getId())).thenReturn(List.of(driverToken));
        doThrow(new RuntimeException("Expo timeout")).when(expoPushClient).send(any());

        assertDoesNotThrow(() -> service.notifyDriverStudentAbsenceToday(student, absence));

        ArgumentCaptor<List<ExpoPushMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(expoPushClient).send(captor.capture());
        ExpoPushMessage msg = captor.getValue().get(0);
        assertEquals("ExponentPushToken[driver-1]", msg.to());
        assertEquals("Aviso de falta hoje", msg.title());
        assertTrue(msg.body().contains("Enzo Silva"));
        assertTrue(msg.body().contains("Consulta médica"));
        verify(userPushTokenRepository, never()).save(any());
    }
}
