package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.guardianportal.GuardianStudentSummaryResponse;
import com.safeway.tech.api.dto.guardianportal.StudentAbsenceRequest;
import com.safeway.tech.api.dto.guardianportal.StudentAbsenceResponse;
import com.safeway.tech.domain.enums.AttendanceStatusEnum;
import com.safeway.tech.domain.enums.PresenceStatusEnum;
import com.safeway.tech.domain.enums.RouteTypeEnum;
import com.safeway.tech.domain.enums.UserRole;
import com.safeway.tech.domain.models.Address;
import com.safeway.tech.domain.models.Attendance;
import com.safeway.tech.domain.models.AttendanceStudent;
import com.safeway.tech.domain.models.Guardian;
import com.safeway.tech.domain.models.GuardianStudent;
import com.safeway.tech.domain.models.Route;
import com.safeway.tech.domain.models.RouteStudent;
import com.safeway.tech.domain.models.School;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.domain.models.StudentAbsence;
import com.safeway.tech.domain.models.Transport;
import com.safeway.tech.domain.models.User;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.infra.location.VehicleLocationSnapshot;
import com.safeway.tech.infra.location.VehicleLocationStore;
import com.safeway.tech.repository.AttendanceRepository;
import com.safeway.tech.repository.AttendanceStudentRepository;
import com.safeway.tech.repository.GuardianStudentRepository;
import com.safeway.tech.repository.RouteStudentRepository;
import com.safeway.tech.repository.StudentAbsenceRepository;
import com.safeway.tech.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuardianPortalServiceTest {

    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private UserService userService;
    @Mock
    private RouteService routeService;
    @Mock
    private GuardianStudentRepository guardianStudentRepository;
    @Mock
    private AttendanceStudentRepository attendanceStudentRepository;
    @Mock
    private AttendanceRepository attendanceRepository;
    @Mock
    private RouteStudentRepository routeStudentRepository;
    @Mock
    private StudentAbsenceRepository studentAbsenceRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PushNotificationService pushNotificationService;
    @Mock
    private VehicleLocationStore vehicleLocationStore;
    @InjectMocks
    private GuardianPortalService service;

    @Test
    void listsGuardianStudentsWithLiveTripStatusAndDriverPix() {
        UUID guardianUserId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());
        Student student = student(UUID.randomUUID(), "Enzo Silva", transport);
        GuardianStudent link = link(student);

        User driver = new User();
        driver.setName("Carlos Motorista");
        driver.setPrimaryPhoneNumber("11988887777");
        driver.setPixKey("carlos@pix.com");

        Route route = new Route();
        route.setId(UUID.randomUUID());
        route.setName("Manhã Ida");
        route.setRouteType(RouteTypeEnum.TO_SCHOOL);

        Address schoolAddr = new Address();
        schoolAddr.setLatitude(new BigDecimal("-23.561414"));
        schoolAddr.setLongitude(new BigDecimal("-46.655881"));
        student.getSchool().setAddress(schoolAddr);

        Attendance attendance = new Attendance();
        attendance.setId(UUID.randomUUID());
        attendance.setRoute(route);
        attendance.setStatus(AttendanceStatusEnum.IN_PROGRESS);

        AttendanceStudent record = new AttendanceStudent();
        record.setAttendance(attendance);
        record.setStudent(student);
        record.setPresence(PresenceStatusEnum.PRESENT);
        record.setDate(LocalDateTime.now());

        VehicleLocationSnapshot vanPos = new VehicleLocationSnapshot(
                attendance.getId(), -23.550520, -46.633308, 30.0, Instant.now());

        when(currentUserService.getCurrentUserId()).thenReturn(guardianUserId);
        when(guardianStudentRepository.findActiveLinksByGuardianUserId(guardianUserId)).thenReturn(List.of(link));
        when(studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(
                eq(List.of(student.getId())), any(LocalDate.class))).thenReturn(List.of());
        when(userRepository.findFirstByTransportIdAndRoleAndActiveTrue(transport.getId(), UserRole.DRIVER))
                .thenReturn(Optional.of(driver));
        when(attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(eq(student.getId()), any()))
                .thenReturn(List.of(record));
        when(vehicleLocationStore.findByTransportId(transport.getId())).thenReturn(Optional.of(vanPos));

        List<GuardianStudentSummaryResponse> result = service.listMyStudents();

        assertEquals(1, result.size());
        GuardianStudentSummaryResponse item = result.get(0);
        assertEquals("Enzo Silva", item.studentName());
        assertEquals("PRESENT", item.todayStatus());
        assertEquals("Carlos Motorista", item.driverName());
        assertEquals("carlos@pix.com", item.driverPixKey());
        assertFalse(item.todayAbsenceReported());
        assertEquals(-23.550520, item.vanLatitude());
        assertTrue(item.vanDistanceMeters() != null && item.vanDistanceMeters() > 2000);
        assertTrue(item.vanEtaMinutes() != null && item.vanEtaMinutes() >= 4);
    }

    @Test
    void reportsAbsenceForTodayAndMarksAbsentOnActiveAttendance() {
        UUID guardianUserId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());
        Student student = student(UUID.randomUUID(), "Enzo Silva", transport);
        GuardianStudent link = link(student);
        User guardianUser = new User();
        guardianUser.setId(guardianUserId);
        guardianUser.setName("Maria Silva");

        Route route = new Route();
        route.setId(UUID.randomUUID());
        RouteStudent routeStudent = new RouteStudent();
        routeStudent.setRoute(route);
        routeStudent.setStudent(student);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(UUID.randomUUID());
        activeAttendance.setRoute(route);
        activeAttendance.setStatus(AttendanceStatusEnum.IN_PROGRESS);

        LocalDate today = LocalDate.now();
        when(currentUserService.getCurrentUserId()).thenReturn(guardianUserId);
        when(guardianStudentRepository.findActiveLinksByGuardianUserId(guardianUserId)).thenReturn(List.of(link));
        when(userService.findCurrentUser()).thenReturn(guardianUser);
        when(studentAbsenceRepository.findByStudentIdAndAbsenceDate(student.getId(), today))
                .thenReturn(Optional.empty());
        when(studentAbsenceRepository.save(any(StudentAbsence.class))).thenAnswer(inv -> {
            StudentAbsence saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(routeStudentRepository.findActiveByStudentId(student.getId())).thenReturn(List.of(routeStudent));
        when(attendanceRepository.findByRouteIdInAndStatus(List.of(route.getId()), AttendanceStatusEnum.IN_PROGRESS))
                .thenReturn(List.of(activeAttendance));
        when(attendanceStudentRepository.findByAttendanceAndStudent(activeAttendance, student))
                .thenReturn(Optional.empty());

        StudentAbsenceResponse response = service.reportAbsence(
                student.getId(), new StudentAbsenceRequest(today, "Consulta médica"));

        assertEquals("Consulta médica", response.reason());
        assertEquals("Maria Silva", response.reportedByName());

        ArgumentCaptor<AttendanceStudent> captor = ArgumentCaptor.forClass(AttendanceStudent.class);
        verify(attendanceStudentRepository).save(captor.capture());
        assertEquals(PresenceStatusEnum.ABSENT, captor.getValue().getPresence());
        verify(pushNotificationService).notifyDriverStudentAbsenceToday(eq(student), any(StudentAbsence.class));
    }

    @Test
    void rejectsPastDateAndUnlinkedStudents() {
        UUID guardianUserId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());
        Student student = student(UUID.randomUUID(), "Enzo Silva", transport);
        when(currentUserService.getCurrentUserId()).thenReturn(guardianUserId);
        when(guardianStudentRepository.findActiveLinksByGuardianUserId(guardianUserId))
                .thenReturn(List.of(link(student)));

        assertThrows(IllegalArgumentException.class, () -> service.reportAbsence(
                student.getId(), new StudentAbsenceRequest(LocalDate.now().minusDays(1), "Ontem")));

        assertThrows(EntityNotFoundException.class, () -> service.reportAbsence(
                UUID.randomUUID(), new StudentAbsenceRequest(LocalDate.now(), "Outro aluno")));
    }

    @Test
    void listsRouteAbsencesForDriver() {
        UUID routeId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());
        Student student = student(UUID.randomUUID(), "Enzo Silva", transport);
        RouteStudent rs = new RouteStudent();
        rs.setStudent(student);
        rs.setActive(true);

        StudentAbsence absence = new StudentAbsence();
        absence.setId(UUID.randomUUID());
        absence.setStudent(student);
        absence.setAbsenceDate(LocalDate.now());
        absence.setReason("Viagem");

        when(routeStudentRepository.findByRouteId(routeId)).thenReturn(List.of(rs));
        when(studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(
                eq(List.of(student.getId())), any(LocalDate.class))).thenReturn(List.of(absence));

        List<StudentAbsenceResponse> list = service.listRouteAbsencesForDate(routeId, LocalDate.now());

        assertEquals(1, list.size());
        assertEquals("Enzo Silva", list.get(0).studentName());
        assertTrue(list.get(0).reason().contains("Viagem"));
    }

    private Transport transport(UUID id) {
        Transport t = new Transport();
        t.setId(id);
        t.setModel("Sprinter");
        t.setLicensePlate("ABC1D23");
        return t;
    }

    private Student student(UUID id, String name, Transport transport) {
        School school = new School();
        school.setName("Colégio Sol");
        Student s = new Student();
        s.setId(id);
        s.setName(name);
        s.setSchool(school);
        s.setClassroom("3A");
        s.setMonthlyFee(new BigDecimal("450.00"));
        s.setDueDate(10);
        s.setTransport(transport);
        s.setActive(true);
        return s;
    }

    private GuardianStudent link(Student student) {
        Guardian g = new Guardian();
        g.setId(UUID.randomUUID());
        g.setName("Maria Silva");
        GuardianStudent gs = new GuardianStudent();
        gs.setGuardian(g);
        gs.setStudent(student);
        gs.setActive(true);
        return gs;
    }
}
