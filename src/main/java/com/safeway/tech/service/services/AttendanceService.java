package com.safeway.tech.service.services;

import com.safeway.tech.api.dto.attendance.AttendanceLocationRequest;
import com.safeway.tech.domain.enums.AttendanceStatusEnum;
import com.safeway.tech.domain.enums.PresenceStatusEnum;
import com.safeway.tech.domain.models.Attendance;
import com.safeway.tech.domain.models.AttendanceStudent;
import com.safeway.tech.domain.models.Route;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.domain.models.StudentAbsence;
import com.safeway.tech.infra.exception.EntityNotFoundException;
import com.safeway.tech.infra.location.VehicleLocationSnapshot;
import com.safeway.tech.infra.location.VehicleLocationStore;
import com.safeway.tech.repository.AttendanceRepository;
import com.safeway.tech.repository.AttendanceStudentRepository;
import com.safeway.tech.repository.RouteStudentRepository;
import com.safeway.tech.repository.StudentAbsenceRepository;
import com.safeway.tech.repository.specification.AttendanceSpecs;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final RouteService routeService;
    private final RouteStudentRepository routeStudentRepository;
    private final StudentAbsenceRepository studentAbsenceRepository;
    private final AttendanceStudentRepository attendanceStudentRepository;
    private final VehicleLocationStore vehicleLocationStore;

    @Value("${safeway.live-location.ttl-seconds:120}")
    private long liveLocationTtlSeconds = 120L;

    public Attendance findById(UUID id) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Attendance was not found"));
        routeService.findById(attendance.getRoute().getId());
        return attendance;
    }

    public Attendance findActiveByRoute(UUID routeId) {
        return attendanceRepository.findByRouteIdAndStatus(routeId, AttendanceStatusEnum.IN_PROGRESS)
                .orElse(null);
    }

    @Transactional
    public Attendance startAttendance(UUID routeId) {
        Route route = routeService.findByIdForUpdate(routeId);
        Attendance existingAttendance = findActiveByRoute(routeId);

        if (existingAttendance != null) {
            return existingAttendance;
        }

        Attendance attendance = new Attendance();
        attendance.setRoute(route);
        attendance.setStatus(AttendanceStatusEnum.IN_PROGRESS);

        attendance = attendanceRepository.save(attendance);

        preMarkReportedAbsences(route, attendance);

        return attendance;
    }

    private void preMarkReportedAbsences(Route route, Attendance attendance) {
        List<Student> routeStudents = routeStudentRepository.findByRouteId(route.getId()).stream()
                .filter(rs -> rs.isActive() && rs.getStudent() != null && rs.getStudent().isActive())
                .map(rs -> rs.getStudent())
                .toList();
        if (routeStudents.isEmpty()) {
            return;
        }
        List<UUID> studentIds = routeStudents.stream().map(Student::getId).toList();
        List<StudentAbsence> todayAbsences = studentAbsenceRepository
                .findByStudentIdInAndAbsenceDateAndActiveTrue(studentIds, LocalDate.now());
        for (StudentAbsence absence : todayAbsences) {
            AttendanceStudent record = new AttendanceStudent();
            record.setAttendance(attendance);
            record.setStudent(absence.getStudent());
            record.setPresence(PresenceStatusEnum.ABSENT);
            record.setDate(LocalDateTime.now());
            attendanceStudentRepository.save(record);
        }
    }

    public Attendance updateAttendanceById(UUID attendanceId, AttendanceStatusEnum status) {
        Attendance attendance = findById(attendanceId);
        if (!AttendanceStatusEnum.IN_PROGRESS.equals(attendance.getStatus())) {
            throw new IllegalArgumentException("Attendance is not in progress");
        }

        attendance.setStatus(status);
        Attendance saved = attendanceRepository.save(attendance);
        if (attendance.getRoute() != null && attendance.getRoute().getTransport() != null) {
            vehicleLocationStore.clear(attendance.getRoute().getTransport().getId());
        }
        return saved;
    }

    public void updateLiveLocation(UUID attendanceId, AttendanceLocationRequest request) {
        Attendance attendance = findById(attendanceId);
        if (!AttendanceStatusEnum.IN_PROGRESS.equals(attendance.getStatus())) {
            throw new IllegalArgumentException("Attendance is not in progress");
        }
        if (attendance.getRoute() == null || attendance.getRoute().getTransport() == null) {
            return;
        }
        UUID transportId = attendance.getRoute().getTransport().getId();
        VehicleLocationSnapshot snapshot = new VehicleLocationSnapshot(
                attendance.getId(),
                request.latitude(),
                request.longitude(),
                request.speedKmh(),
                Instant.now()
        );
        vehicleLocationStore.save(transportId, snapshot, Duration.ofSeconds(liveLocationTtlSeconds));
    }

    public Page<Attendance> findAttendanceHistory(UUID routeId, List<AttendanceStatusEnum> status, Pageable pageable) {
        routeService.findById(routeId);
        Specification<Attendance> specs = Specification.allOf(
                AttendanceSpecs.withRouteId(routeId),
                AttendanceSpecs.withStatus(status)
        );

        return attendanceRepository.findAll(specs, pageable);
    }
}
