package com.safeway.tech.repository;

import com.safeway.tech.domain.models.StudentAbsence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentAbsenceRepository extends JpaRepository<StudentAbsence, UUID> {

    Optional<StudentAbsence> findByStudentIdAndAbsenceDate(UUID studentId, LocalDate absenceDate);

    Optional<StudentAbsence> findByIdAndStudentIdAndActiveTrue(UUID id, UUID studentId);

    List<StudentAbsence> findByStudentIdAndActiveTrueAndAbsenceDateGreaterThanEqualOrderByAbsenceDateAsc(
            UUID studentId, LocalDate fromDate);

    List<StudentAbsence> findByStudentIdInAndAbsenceDateAndActiveTrue(
            Collection<UUID> studentIds, LocalDate absenceDate);
}
