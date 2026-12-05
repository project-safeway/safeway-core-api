package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.guardianportal.GuardianAttendanceItemResponse;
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
import com.safeway.tech.domain.models.GuardianStudent;
import com.safeway.tech.domain.models.RouteStudent;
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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GuardianPortalService {

    private final CurrentUserService currentUserService;
    private final UserService userService;
    private final RouteService routeService;
    private final GuardianStudentRepository guardianStudentRepository;
    private final AttendanceStudentRepository attendanceStudentRepository;
    private final AttendanceRepository attendanceRepository;
    private final RouteStudentRepository routeStudentRepository;
    private final StudentAbsenceRepository studentAbsenceRepository;
    private final UserRepository userRepository;
    private final PushNotificationService pushNotificationService;
    private final VehicleLocationStore vehicleLocationStore;

    @Transactional(readOnly = true)
    public List<GuardianStudentSummaryResponse> listMyStudents() {
        UUID userId = currentUserService.getCurrentUserId();
        List<GuardianStudent> links = guardianStudentRepository.findActiveLinksByGuardianUserId(userId);
        if (links.isEmpty()) {
            return List.of();
        }

        LocalDate today = LocalDate.now();
        LocalDateTime startOfDay = today.atStartOfDay();
        List<UUID> studentIds = links.stream().map(link -> link.getStudent().getId()).toList();
        Map<UUID, StudentAbsence> todayAbsences = new HashMap<>();
        for (StudentAbsence absence : studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(
                studentIds, today)) {
            todayAbsences.put(absence.getStudent().getId(), absence);
        }

        Map<UUID, Attendance> activeAttendanceByStudent = resolveActiveAttendancesByStudent(studentIds);
        Map<UUID, List<RouteStudent>> routeStudentsByRoute = new HashMap<>();
        Map<UUID, Set<UUID>> markedStudentsByAttendance = new HashMap<>();
        Map<UUID, User> driverByTransport = new HashMap<>();
        return links.stream()
                .map(link -> toStudentSummary(
                        link,
                        startOfDay,
                        todayAbsences,
                        activeAttendanceByStudent,
                        routeStudentsByRoute,
                        markedStudentsByAttendance,
                        driverByTransport))
                .toList();
    }

    private Map<UUID, Attendance> resolveActiveAttendancesByStudent(List<UUID> studentIds) {
        List<RouteStudent> routeLinks = routeStudentRepository.findActiveByStudentIds(studentIds);
        if (routeLinks == null || routeLinks.isEmpty()) {
            return Map.of();
        }
        List<UUID> routeIds = routeLinks.stream()
                .map(RouteStudent::getRoute)
                .filter(route -> route != null && route.getId() != null)
                .map(route -> route.getId())
                .distinct()
                .toList();
        if (routeIds.isEmpty()) {
            return Map.of();
        }
        List<Attendance> activeAttendances = attendanceRepository.findByRouteIdInAndStatus(
                routeIds, AttendanceStatusEnum.IN_PROGRESS);
        if (activeAttendances == null || activeAttendances.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Attendance> attendanceByRouteId = new HashMap<>();
        for (Attendance attendance : activeAttendances) {
            if (attendance.getRoute() != null && attendance.getRoute().getId() != null) {
                attendanceByRouteId.putIfAbsent(attendance.getRoute().getId(), attendance);
            }
        }
        Map<UUID, Attendance> activeByStudent = new HashMap<>();
        for (RouteStudent rs : routeLinks) {
            if (rs.getStudent() == null || rs.getRoute() == null) {
                continue;
            }
            Attendance active = attendanceByRouteId.get(rs.getRoute().getId());
            if (active != null) {
                activeByStudent.putIfAbsent(rs.getStudent().getId(), active);
            }
        }
        return activeByStudent;
    }

    private GuardianStudentSummaryResponse toStudentSummary(
            GuardianStudent link,
            LocalDateTime startOfDay,
            Map<UUID, StudentAbsence> todayAbsences,
            Map<UUID, Attendance> activeAttendanceByStudent,
            Map<UUID, List<RouteStudent>> routeStudentsByRoute,
            Map<UUID, Set<UUID>> markedStudentsByAttendance,
            Map<UUID, User> driverByTransport) {
        Student student = link.getStudent();
        Transport transport = student.getTransport();
        User driver = resolveDriver(transport, driverByTransport);
        List<AttendanceStudent> todayRecords =
                attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(student.getId(), startOfDay);
        StudentAbsence todayAbsence = todayAbsences.get(student.getId());
        Attendance activeAttendance = activeAttendanceByStudent.get(student.getId());

        TripContext trip = resolveTripContext(todayRecords, activeAttendance, todayAbsence);
        TrackingEligibility eligibility = resolveTrackingEligibility(
                student.getId(), activeAttendance, trip, routeStudentsByRoute, markedStudentsByAttendance);
        GuardianLiveTrackingCalculator.LiveEtaInfo liveEta = eligibility.allowed()
                ? computeLiveEta(link, transport, trip)
                : GuardianLiveTrackingCalculator.LiveEtaInfo.EMPTY;

        Address homeAddress = link.getGuardian() != null ? link.getGuardian().getAddress() : null;
        Address schoolAddress = student.getSchool() != null ? student.getSchool().getAddress() : null;

        return new GuardianStudentSummaryResponse(
                student.getId(), student.getName(),
                student.getSchool() != null ? student.getSchool().getName() : null,
                student.getClassroom(), student.getMonthlyFee(), student.getDueDate(),
                driver != null ? driver.getName() : null,
                driver != null ? driver.getPrimaryPhoneNumber() : null,
                driver != null ? driver.getPixKey() : null,
                transport != null ? transport.getModel() : null,
                transport != null ? transport.getLicensePlate() : null,
                trip.todayStatus(), trip.attendanceStatus(), trip.routeName(), trip.updatedAt(),
                todayAbsence != null,
                todayAbsence != null ? todayAbsence.getId() : null,
                todayAbsence != null ? todayAbsence.getReason() : null,
                liveEta.latitude(), liveEta.longitude(),
                liveEta.distanceMeters(), liveEta.etaMinutes(), liveEta.updatedAt(),
                trip.routeType() != null ? trip.routeType().name() : null,
                toCoordinate(homeAddress != null ? homeAddress.getLatitude() : null),
                toCoordinate(homeAddress != null ? homeAddress.getLongitude() : null),
                toCoordinate(schoolAddress != null ? schoolAddress.getLatitude() : null),
                toCoordinate(schoolAddress != null ? schoolAddress.getLongitude() : null),
                eligibility.allowed(),
                eligibility.stopsBeforeStudent()
        );
    }

    private TrackingEligibility resolveTrackingEligibility(
            UUID studentId,
            Attendance activeAttendance,
            TripContext trip,
            Map<UUID, List<RouteStudent>> routeStudentsByRoute,
            Map<UUID, Set<UUID>> markedStudentsByAttendance) {
        if (PresenceStatusEnum.DELIVERED.name().equals(trip.todayStatus())
                || PresenceStatusEnum.ABSENT.name().equals(trip.todayStatus())) {
            return new TrackingEligibility(false, null);
        }
        if (trip.attendanceStatus() != null
                && !AttendanceStatusEnum.IN_PROGRESS.name().equals(trip.attendanceStatus())) {
            return new TrackingEligibility(false, null);
        }
        if (PresenceStatusEnum.PRESENT.name().equals(trip.todayStatus())) {
            return new TrackingEligibility(true, 0);
        }
        if (activeAttendance == null || activeAttendance.getRoute() == null) {
            boolean activeByStatus = AttendanceStatusEnum.IN_PROGRESS.name().equals(trip.attendanceStatus());
            return new TrackingEligibility(activeByStatus, activeByStatus ? 0 : null);
        }

        int stopsBefore = countPendingStopsBefore(
                studentId, activeAttendance, routeStudentsByRoute, markedStudentsByAttendance);
        return new TrackingEligibility(stopsBefore == 0, stopsBefore);
    }

    private int countPendingStopsBefore(
            UUID studentId,
            Attendance activeAttendance,
            Map<UUID, List<RouteStudent>> routeStudentsByRoute,
            Map<UUID, Set<UUID>> markedStudentsByAttendance) {
        UUID routeId = activeAttendance.getRoute().getId();
        List<RouteStudent> orderedStudents = routeStudentsByRoute.computeIfAbsent(routeId,
                id -> GuardianLiveTrackingCalculator.sortActiveRouteStudents(routeStudentRepository.findByRouteId(id)));
        Set<UUID> markedIds = markedStudentsByAttendance.computeIfAbsent(activeAttendance.getId(),
                id -> GuardianLiveTrackingCalculator.extractMarkedStudentIds(
                        attendanceStudentRepository.findByAttendanceId(id)));
        return GuardianLiveTrackingCalculator.countPendingStopsBefore(studentId, orderedStudents, markedIds);
    }

    private record TrackingEligibility(boolean allowed, Integer stopsBeforeStudent) {
    }

    private TripContext resolveTripContext(
            List<AttendanceStudent> todayRecords,
            Attendance activeAttendance,
            StudentAbsence todayAbsence) {
        if (activeAttendance != null) {
            AttendanceStudent activeRecord = todayRecords.stream()
                    .filter(r -> r.getAttendance() != null
                            && activeAttendance.getId().equals(r.getAttendance().getId()))
                    .findFirst()
                    .orElse(null);
            String todayStatus = activeRecord != null
                    ? activeRecord.getPresence().name()
                    : (todayAbsence != null ? PresenceStatusEnum.ABSENT.name() : "WAITING");
            String routeName = activeAttendance.getRoute() != null
                    ? activeAttendance.getRoute().getName()
                    : null;
            RouteTypeEnum routeType = activeAttendance.getRoute() != null
                    ? activeAttendance.getRoute().getRouteType()
                    : null;
            return new TripContext(
                    activeAttendance.getId(),
                    todayStatus,
                    AttendanceStatusEnum.IN_PROGRESS.name(),
                    routeName,
                    routeType,
                    activeRecord != null ? activeRecord.getDate() : null);
        }

        AttendanceStudent latestToday = todayRecords.isEmpty() ? null : todayRecords.get(0);
        String todayStatus = latestToday != null
                ? latestToday.getPresence().name()
                : (todayAbsence != null ? PresenceStatusEnum.ABSENT.name() : "WAITING");
        String attendanceStatus = latestToday != null && latestToday.getAttendance().getStatus() != null
                ? latestToday.getAttendance().getStatus().name()
                : null;
        String routeName = latestToday != null && latestToday.getAttendance().getRoute() != null
                ? latestToday.getAttendance().getRoute().getName()
                : null;
        RouteTypeEnum routeType = latestToday != null && latestToday.getAttendance().getRoute() != null
                ? latestToday.getAttendance().getRoute().getRouteType()
                : null;
        UUID attendanceId = latestToday != null && latestToday.getAttendance() != null
                ? latestToday.getAttendance().getId()
                : null;
        return new TripContext(
                attendanceId,
                todayStatus,
                attendanceStatus,
                routeName,
                routeType,
                latestToday != null ? latestToday.getDate() : null);
    }

    private static Double toCoordinate(BigDecimal value) {
        return value != null ? value.doubleValue() : null;
    }

    private User resolveDriver(Transport transport, Map<UUID, User> driverByTransport) {
        if (transport == null) {
            return null;
        }
        return driverByTransport.computeIfAbsent(transport.getId(), tid ->
                userRepository.findFirstByTransportIdAndRoleAndActiveTrue(tid, UserRole.DRIVER)
                        .orElse(null));
    }

    private GuardianLiveTrackingCalculator.LiveEtaInfo computeLiveEta(
            GuardianStudent link,
            Transport transport,
            TripContext trip) {
        if (transport == null
                || PresenceStatusEnum.DELIVERED.name().equals(trip.todayStatus())
                || PresenceStatusEnum.ABSENT.name().equals(trip.todayStatus())) {
            return GuardianLiveTrackingCalculator.LiveEtaInfo.EMPTY;
        }
        if (trip.attendanceStatus() != null
                && !AttendanceStatusEnum.IN_PROGRESS.name().equals(trip.attendanceStatus())) {
            return GuardianLiveTrackingCalculator.LiveEtaInfo.EMPTY;
        }
        VehicleLocationSnapshot snapshot = vehicleLocationStore.findByTransportId(transport.getId()).orElse(null);
        if (snapshot == null) {
            return GuardianLiveTrackingCalculator.LiveEtaInfo.EMPTY;
        }
        if (trip.attendanceId() != null
                && snapshot.attendanceId() != null
                && !trip.attendanceId().equals(snapshot.attendanceId())) {
            return GuardianLiveTrackingCalculator.LiveEtaInfo.EMPTY;
        }
        return GuardianLiveTrackingCalculator.buildLiveEta(link, snapshot, trip.todayStatus(), trip.routeType());
    }

    private record TripContext(
            UUID attendanceId,
            String todayStatus,
            String attendanceStatus,
            String routeName,
            RouteTypeEnum routeType,
            LocalDateTime updatedAt
    ) {
    }

    @Transactional(readOnly = true)
    public Page<GuardianAttendanceItemResponse> listStudentAttendanceHistory(UUID studentId, Pageable pageable) {
        requireLinkedStudent(studentId);
        return attendanceStudentRepository.findHistoryByStudentId(studentId, pageable)
                .map(record -> new GuardianAttendanceItemResponse(
                        record.getAttendance().getId(),
                        record.getAttendance().getRoute() != null ? record.getAttendance().getRoute().getName() : null,
                        record.getAttendance().getRoute() != null && record.getAttendance().getRoute().getRouteType() != null
                                ? record.getAttendance().getRoute().getRouteType().name()
                                : null,
                        record.getAttendance().getStatus() != null ? record.getAttendance().getStatus().name() : null,
                        record.getPresence() != null ? record.getPresence().name() : null,
                        record.getDate()
                ));
    }

    @Transactional(readOnly = true)
    public List<StudentAbsenceResponse> listStudentAbsences(UUID studentId) {
        requireLinkedStudent(studentId);
        return studentAbsenceRepository
                .findByStudentIdAndActiveTrueAndAbsenceDateGreaterThanEqualOrderByAbsenceDateAsc(
                        studentId, LocalDate.now())
                .stream()
                .map(GuardianPortalService::toAbsenceResponse)
                .toList();
    }

    @Transactional
    public StudentAbsenceResponse reportAbsence(UUID studentId, StudentAbsenceRequest request) {
        Student student = requireLinkedStudent(studentId);
        LocalDate today = LocalDate.now();
        if (request.absenceDate().isBefore(today)) {
            throw new IllegalArgumentException("Absence date cannot be in the past");
        }

        User reporter = userService.findCurrentUser();
        StudentAbsence absence = studentAbsenceRepository
                .findByStudentIdAndAbsenceDate(studentId, request.absenceDate())
                .orElseGet(() -> {
                    StudentAbsence created = new StudentAbsence();
                    created.setStudent(student);
                    created.setTransport(student.getTransport());
                    created.setAbsenceDate(request.absenceDate());
                    return created;
                });

        absence.restore();
        absence.setReportedBy(reporter);
        String reason = request.reason();
        absence.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        StudentAbsence saved = studentAbsenceRepository.save(absence);

        if (request.absenceDate().equals(today)) {
            markAbsentInActiveAttendances(student);
            pushNotificationService.notifyDriverStudentAbsenceToday(student, saved);
        }

        return toAbsenceResponse(saved);
    }

    @Transactional
    public void cancelAbsence(UUID studentId, UUID absenceId) {
        requireLinkedStudent(studentId);
        StudentAbsence absence = studentAbsenceRepository.findByIdAndStudentIdAndActiveTrue(absenceId, studentId)
                .orElseThrow(() -> new EntityNotFoundException("Student absence notice was not found"));
        absence.markDeleted();
        studentAbsenceRepository.save(absence);
    }

    @Transactional(readOnly = true)
    public List<StudentAbsenceResponse> listRouteAbsencesForDate(UUID routeId, LocalDate date) {
        routeService.findById(routeId);
        LocalDate targetDate = date != null ? date : LocalDate.now();
        List<UUID> studentIds = routeStudentRepository.findByRouteId(routeId).stream()
                .filter(rs -> rs.isActive() && rs.getStudent() != null && rs.getStudent().isActive())
                .map(rs -> rs.getStudent().getId())
                .toList();
        if (studentIds.isEmpty()) {
            return List.of();
        }
        return studentAbsenceRepository.findByStudentIdInAndAbsenceDateAndActiveTrue(studentIds, targetDate)
                .stream()
                .map(GuardianPortalService::toAbsenceResponse)
                .toList();
    }

    private Student requireLinkedStudent(UUID studentId) {
        UUID userId = currentUserService.getCurrentUserId();
        return guardianStudentRepository.findActiveLinksByGuardianUserId(userId).stream()
                .map(GuardianStudent::getStudent)
                .filter(student -> student.getId().equals(studentId))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Student was not found for this guardian"));
    }

    private void markAbsentInActiveAttendances(Student student) {
        List<UUID> routeIds = routeStudentRepository.findActiveByStudentId(student.getId()).stream()
                .map(RouteStudent::getRoute)
                .filter(route -> route != null && route.getId() != null)
                .map(route -> route.getId())
                .toList();
        if (routeIds.isEmpty()) {
            return;
        }
        List<Attendance> activeAttendances = attendanceRepository.findByRouteIdInAndStatus(
                routeIds, AttendanceStatusEnum.IN_PROGRESS);
        for (Attendance attendance : activeAttendances) {
            AttendanceStudent record = attendanceStudentRepository
                    .findByAttendanceAndStudent(attendance, student)
                    .orElseGet(() -> {
                        AttendanceStudent created = new AttendanceStudent();
                        created.setAttendance(attendance);
                        created.setStudent(student);
                        return created;
                    });
            record.setPresence(PresenceStatusEnum.ABSENT);
            record.setDate(LocalDateTime.now());
            attendanceStudentRepository.save(record);
        }
    }

    public static StudentAbsenceResponse toAbsenceResponse(StudentAbsence absence) {
        return new StudentAbsenceResponse(
                absence.getId(),
                absence.getStudent().getId(),
                absence.getStudent().getName(),
                absence.getAbsenceDate(),
                absence.getReason(),
                absence.getReportedBy() != null ? absence.getReportedBy().getName() : null
        );
    }
}
