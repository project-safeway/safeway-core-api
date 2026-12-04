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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GuardianPortalService {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final double URBAN_ROAD_FACTOR = 1.3;
    private static final double DEFAULT_SPEED_KMH = 25.0;
    private static final double MIN_LIVE_SPEED_KMH = 8.0;
    private static final double MIN_EFFECTIVE_SPEED_KMH = 15.0;
    private static final double MAX_EFFECTIVE_SPEED_KMH = 60.0;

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

        Map<UUID, User> driverByTransport = new HashMap<>();
        return links.stream()
                .map(link -> toStudentSummary(link, startOfDay, todayAbsences, driverByTransport))
                .toList();
    }

    private GuardianStudentSummaryResponse toStudentSummary(
            GuardianStudent link,
            LocalDateTime startOfDay,
            Map<UUID, StudentAbsence> todayAbsences,
            Map<UUID, User> driverByTransport) {
        Student student = link.getStudent();
        Transport transport = student.getTransport();
        User driver = resolveDriver(transport, driverByTransport);
        List<AttendanceStudent> todayRecords =
                attendanceStudentRepository.findByStudentIdSinceOrderByDateDesc(student.getId(), startOfDay);
        AttendanceStudent latestToday = todayRecords.isEmpty() ? null : todayRecords.get(0);
        StudentAbsence todayAbsence = todayAbsences.get(student.getId());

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

        LiveEtaInfo liveEta = computeLiveEta(link, transport, todayStatus, routeType);

        return new GuardianStudentSummaryResponse(
                student.getId(), student.getName(),
                student.getSchool() != null ? student.getSchool().getName() : null,
                student.getClassroom(), student.getMonthlyFee(), student.getDueDate(),
                driver != null ? driver.getName() : null,
                driver != null ? driver.getPrimaryPhoneNumber() : null,
                driver != null ? driver.getPixKey() : null,
                transport != null ? transport.getModel() : null,
                transport != null ? transport.getLicensePlate() : null,
                todayStatus, attendanceStatus, routeName,
                latestToday != null ? latestToday.getDate() : null,
                todayAbsence != null,
                todayAbsence != null ? todayAbsence.getId() : null,
                todayAbsence != null ? todayAbsence.getReason() : null,
                liveEta.latitude(), liveEta.longitude(),
                liveEta.distanceMeters(), liveEta.etaMinutes(), liveEta.updatedAt()
        );
    }

    private User resolveDriver(Transport transport, Map<UUID, User> driverByTransport) {
        if (transport == null) {
            return null;
        }
        return driverByTransport.computeIfAbsent(transport.getId(), tid ->
                userRepository.findFirstByTransportIdAndRoleAndActiveTrue(tid, UserRole.DRIVER)
                        .orElse(null));
    }

    private LiveEtaInfo computeLiveEta(
            GuardianStudent link,
            Transport transport,
            String todayStatus,
            RouteTypeEnum routeType) {
        if (transport == null
                || PresenceStatusEnum.DELIVERED.name().equals(todayStatus)
                || PresenceStatusEnum.ABSENT.name().equals(todayStatus)) {
            return LiveEtaInfo.EMPTY;
        }
        VehicleLocationSnapshot snapshot = vehicleLocationStore.findByTransportId(transport.getId()).orElse(null);
        if (snapshot == null) {
            return LiveEtaInfo.EMPTY;
        }

        Address target = resolveEtaTargetAddress(link, todayStatus, routeType);
        Integer distanceMeters = null;
        Integer etaMinutes = null;
        if (target != null && target.getLatitude() != null && target.getLongitude() != null) {
            double rawMeters = haversineMeters(
                    snapshot.latitude(), snapshot.longitude(),
                    target.getLatitude().doubleValue(), target.getLongitude().doubleValue());
            double roadMeters = rawMeters * URBAN_ROAD_FACTOR;
            distanceMeters = (int) Math.round(roadMeters);
            double speedKmh = snapshot.speedKmh() != null && snapshot.speedKmh() >= MIN_LIVE_SPEED_KMH
                    ? Math.min(MAX_EFFECTIVE_SPEED_KMH, Math.max(MIN_EFFECTIVE_SPEED_KMH, snapshot.speedKmh()))
                    : DEFAULT_SPEED_KMH;
            etaMinutes = Math.max(1, (int) Math.round(((roadMeters / 1000.0) / speedKmh) * 60.0));
        }

        return new LiveEtaInfo(
                snapshot.latitude(), snapshot.longitude(), distanceMeters, etaMinutes, snapshot.updatedAt());
    }

    private Address resolveEtaTargetAddress(GuardianStudent link, String todayStatus, RouteTypeEnum routeType) {
        boolean goingToSchool = PresenceStatusEnum.PRESENT.name().equals(todayStatus)
                && routeType != RouteTypeEnum.FROM_SCHOOL;
        if (goingToSchool && link.getStudent().getSchool() != null) {
            return link.getStudent().getSchool().getAddress();
        }
        return link.getGuardian() != null ? link.getGuardian().getAddress() : null;
    }

    static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    private record LiveEtaInfo(
            Double latitude,
            Double longitude,
            Integer distanceMeters,
            Integer etaMinutes,
            java.time.Instant updatedAt
    ) {
        static final LiveEtaInfo EMPTY = new LiveEtaInfo(null, null, null, null, null);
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
