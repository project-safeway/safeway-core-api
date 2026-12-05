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
import static org.junit.jupiter.api.Assertions.assertNull;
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

        Address homeAddr = new Address();
        homeAddr.setLatitude(new BigDecimal("-23.548900"));
        homeAddr.setLongitude(new BigDecimal("-46.638800"));
        link.getGuardian().setAddress(homeAddr);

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
        assertEquals("TO_SCHOOL", item.todayRouteType());
        assertEquals(-23.548900, item.homeLatitude());
        assertEquals(-46.638800, item.homeLongitude());
        assertEquals(-23.561414, item.schoolLatitude());
        assertEquals(-46.655881, item.schoolLongitude());
    }

    @Test
    void activeAfternoonTripOverridesFinishedMorningDeliveryAndTargetsSchoolThenHome() {
        UUID guardianUserId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());
        Student student = student(UUID.randomUUID(), "Enzo Silva", transport);
        GuardianStudent link = link(student);

        Address homeAddr = new Address();
        homeAddr.setLatitude(new BigDecimal("-23.540000"));
        homeAddr.setLongitude(new BigDecimal("-46.630000"));
        link.getGuardian().setAddress(homeAddr);

        Address schoolAddr = new Address();
        schoolAddr.setLatitude(new BigDecimal("-23.561414"));
        schoolAddr.setLongitude(new BigDecimal("-46.655881"));
        student.getSchool().setAddress(schoolAddr);

        Route morningRoute = new Route();
        morningRoute.setId(UUID.randomUUID());
        morningRoute.setName("Manhã Ida");
        morningRoute.setRouteType(RouteTypeEnum.TO_SCHOOL);

        Attendance morningAttendance = new Attendance();
        morningAttendance.setId(UUID.randomUUID());
        morningAttendance.setRoute(morningRoute);
        morningAttendance.setStatus(AttendanceStatusEnum.FINISHED);

        AttendanceStudent morningDelivered = new AttendanceStudent();
        morningDelivered.setAttendance(morningAttendance);
        morningDelivered.setStudent(student);
        morningDelivered.setPresence(PresenceStatusEnum.DELIVERED);
        morningDelivered.setDate(LocalDateTime.now().minusHours(4));

        Route afternoonRoute = new Route();
        afternoonRoute.setId(UUID.randomUUID());
        afternoonRoute.setName("Tarde Volta");
        afternoonRoute.setRouteType(RouteTypeEnum.FROM_SCHOOL);

        RouteStudent routeStudent = new RouteStudent();
        routeStudent.setRoute(afternoonRoute);
        routeStudent.setStudent(student);
        routeStudent.setActive(true);

        Attendance afternoonAttendance = new Attendance();
        afternoonAttendance.setId(UUID.randomUUID());
        afternoonAttendance.setRoute(afternoonRoute);
        afternoonAttendance.setStatus(AttendanceStatusEnum.IN_PROGRESS);

        VehicleLocationSnapshot vanNearSchool = new VehicleLocationSnapshot(
                afternoonAttendance.getId(), -23.560000, -46.654000, 25.0, Instant.now());

        when(currentUserService.getCurrentUserId()).thenReturn(guardianUserId);
        when(guardianStudentRepository.findActiveLinksByGuardianUserId(guardianUserId)).thenReturn(List.of(link));
        when(studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(
                eq(List.of(student.getId())), any(LocalDate.class))).thenReturn(List.of());
        when(routeStudentRepository.findActiveByStudentIds(List.of(student.getId())))
                .thenReturn(List.of(routeStudent));
        when(attendanceRepository.findByRouteIdInAndStatus(
                List.of(afternoonRoute.getId()), AttendanceStatusEnum.IN_PROGRESS))
                .thenReturn(List.of(afternoonAttendance));
        when(attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(eq(student.getId()), any()))
                .thenReturn(List.of(morningDelivered));
        when(vehicleLocationStore.findByTransportId(transport.getId())).thenReturn(Optional.of(vanNearSchool));

        GuardianStudentSummaryResponse waitingReturn = service.listMyStudents().get(0);
        assertEquals("WAITING", waitingReturn.todayStatus());
        assertEquals("IN_PROGRESS", waitingReturn.todayAttendanceStatus());
        assertEquals("Tarde Volta", waitingReturn.todayRouteName());
        assertEquals("FROM_SCHOOL", waitingReturn.todayRouteType());
        assertEquals(-23.560000, waitingReturn.vanLatitude());
        assertTrue(waitingReturn.vanDistanceMeters() != null && waitingReturn.vanDistanceMeters() < 600);

        AttendanceStudent afternoonBoarded = new AttendanceStudent();
        afternoonBoarded.setAttendance(afternoonAttendance);
        afternoonBoarded.setStudent(student);
        afternoonBoarded.setPresence(PresenceStatusEnum.PRESENT);
        afternoonBoarded.setDate(LocalDateTime.now());
        when(attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(eq(student.getId()), any()))
                .thenReturn(List.of(afternoonBoarded, morningDelivered));

        GuardianStudentSummaryResponse boardedReturn = service.listMyStudents().get(0);
        assertEquals("PRESENT", boardedReturn.todayStatus());
        assertEquals(-23.560000, boardedReturn.vanLatitude());
        assertTrue(boardedReturn.vanDistanceMeters() != null && boardedReturn.vanDistanceMeters() > 2500);

        afternoonBoarded.setPresence(PresenceStatusEnum.DELIVERED);
        GuardianStudentSummaryResponse deliveredReturn = service.listMyStudents().get(0);
        assertEquals("DELIVERED", deliveredReturn.todayStatus());
        assertNull(deliveredReturn.vanLatitude());
        assertNull(deliveredReturn.vanUpdatedAt());
        assertEquals(Boolean.FALSE, deliveredReturn.liveTrackingAllowed());
    }

    @Test
    void unlocksLiveMapOnlyWhenStudentIsNextForPickupAndKeepsItUntilDelivered() {
        UUID guardianUserId = UUID.randomUUID();
        Transport transport = transport(UUID.randomUUID());

        Student ana = student(UUID.randomUUID(), "Ana Silva", transport);
        Student bruno = student(UUID.randomUUID(), "Bruno Souza", transport);
        Student carlos = student(UUID.randomUUID(), "Carlos Lima", transport);

        Address addrAna = addressWithId("-23.541000", "-46.631000");
        Address addrBruno = addressWithId("-23.545000", "-46.635000");
        Address addrCarlos = addressWithId("-23.549000", "-46.639000");
        Address schoolAddr = addressWithId("-23.561414", "-46.655881");
        ana.getSchool().setAddress(schoolAddr);
        bruno.getSchool().setAddress(schoolAddr);
        carlos.getSchool().setAddress(schoolAddr);

        GuardianStudent linkBruno = link(bruno);
        linkBruno.getGuardian().setAddress(addrBruno);

        Route route = new Route();
        route.setId(UUID.randomUUID());
        route.setName("Manhã Ida");
        route.setRouteType(RouteTypeEnum.TO_SCHOOL);

        RouteStudent rsAna = routeStudent(route, ana, addrAna, 1);
        RouteStudent rsBruno = routeStudent(route, bruno, addrBruno, 2);
        RouteStudent rsCarlos = routeStudent(route, carlos, addrCarlos, 3);

        Attendance activeAttendance = new Attendance();
        activeAttendance.setId(UUID.randomUUID());
        activeAttendance.setRoute(route);
        activeAttendance.setStatus(AttendanceStatusEnum.IN_PROGRESS);

        VehicleLocationSnapshot vanPos = new VehicleLocationSnapshot(
                activeAttendance.getId(), -23.540000, -46.630000, 28.0, Instant.now());

        when(currentUserService.getCurrentUserId()).thenReturn(guardianUserId);
        when(guardianStudentRepository.findActiveLinksByGuardianUserId(guardianUserId))
                .thenReturn(List.of(linkBruno));
        when(studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(
                eq(List.of(bruno.getId())), any(LocalDate.class))).thenReturn(List.of());
        when(routeStudentRepository.findActiveByStudentIds(List.of(bruno.getId())))
                .thenReturn(List.of(rsBruno));
        when(attendanceRepository.findByRouteIdInAndStatus(
                List.of(route.getId()), AttendanceStatusEnum.IN_PROGRESS))
                .thenReturn(List.of(activeAttendance));
        when(routeStudentRepository.findByRouteId(route.getId()))
                .thenReturn(List.of(rsCarlos, rsAna, rsBruno));
        when(attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(eq(bruno.getId()), any()))
                .thenReturn(List.of());
        when(attendanceStudentRepository.findByAttendanceId(activeAttendance.getId()))
                .thenReturn(List.of());

        // 1) Ana ainda nao embarcou: Bruno (2o) NAO pode ver o mapa ainda
        GuardianStudentSummaryResponse beforeAna = service.listMyStudents().get(0);
        assertEquals("WAITING", beforeAna.todayStatus());
        assertEquals(Boolean.FALSE, beforeAna.liveTrackingAllowed());
        assertEquals(1, beforeAna.stopsBeforeStudent());
        assertNull(beforeAna.vanLatitude());
        assertNull(beforeAna.vanUpdatedAt());

        // 2) Ana embarcou (PRESENT): agora Bruno eh o proximo -> mapa libera!
        AttendanceStudent anaPresent = new AttendanceStudent();
        anaPresent.setAttendance(activeAttendance);
        anaPresent.setStudent(ana);
        anaPresent.setPresence(PresenceStatusEnum.PRESENT);
        when(attendanceStudentRepository.findByAttendanceId(activeAttendance.getId()))
                .thenReturn(List.of(anaPresent));
        when(vehicleLocationStore.findByTransportId(transport.getId()))
                .thenReturn(Optional.of(vanPos));

        GuardianStudentSummaryResponse brunoNext = service.listMyStudents().get(0);
        assertEquals("WAITING", brunoNext.todayStatus());
        assertEquals(Boolean.TRUE, brunoNext.liveTrackingAllowed());
        assertEquals(0, brunoNext.stopsBeforeStudent());
        assertEquals(-23.540000, brunoNext.vanLatitude());

        // 3) Bruno embarcou (PRESENT): segue liberado ate a escola!
        AttendanceStudent brunoPresent = new AttendanceStudent();
        brunoPresent.setAttendance(activeAttendance);
        brunoPresent.setStudent(bruno);
        brunoPresent.setPresence(PresenceStatusEnum.PRESENT);
        brunoPresent.setDate(LocalDateTime.now());
        when(attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(eq(bruno.getId()), any()))
                .thenReturn(List.of(brunoPresent));

        GuardianStudentSummaryResponse brunoOnBoard = service.listMyStudents().get(0);
        assertEquals("PRESENT", brunoOnBoard.todayStatus());
        assertEquals(Boolean.TRUE, brunoOnBoard.liveTrackingAllowed());
        assertEquals(-23.540000, brunoOnBoard.vanLatitude());

        // 4) Bruno entregue (DELIVERED): mapa encerra!
        brunoPresent.setPresence(PresenceStatusEnum.DELIVERED);
        GuardianStudentSummaryResponse brunoDelivered = service.listMyStudents().get(0);
        assertEquals("DELIVERED", brunoDelivered.todayStatus());
        assertEquals(Boolean.FALSE, brunoDelivered.liveTrackingAllowed());
        assertNull(brunoDelivered.vanLatitude());
    }

    private Address addressWithId(String lat, String lng) {
        Address addr = new Address();
        addr.setId(UUID.randomUUID());
        addr.setLatitude(new BigDecimal(lat));
        addr.setLongitude(new BigDecimal(lng));
        return addr;
    }

    private RouteStudent routeStudent(Route route, Student student, Address address, int order) {
        RouteStudent rs = new RouteStudent();
        rs.setId(UUID.randomUUID());
        rs.setRoute(route);
        rs.setStudent(student);
        rs.setAddress(address);
        rs.setGeneralOrder(order);
        rs.setBoardingOrder(order);
        rs.setActive(true);
        return rs;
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
