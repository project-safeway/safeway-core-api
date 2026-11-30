package com.safeway.tech.repository;

import com.safeway.tech.domain.models.Student;
import com.safeway.tech.domain.models.Attendance;
import com.safeway.tech.domain.models.AttendanceStudent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceStudentRepository extends JpaRepository<AttendanceStudent, UUID> {

    @Query("SELECT ca FROM AttendanceStudent ca WHERE ca.attendance = :attendance AND ca.student = :student")
    Optional<AttendanceStudent> findByAttendanceAndStudent(
            @Param("attendance") Attendance attendance,
            @Param("student") Student student);

    @Query("SELECT ca FROM AttendanceStudent ca WHERE ca.attendance.id = :attendanceId ORDER BY ca.date ASC")
    List<AttendanceStudent> findByAttendanceId(@Param("attendanceId") UUID attendanceId);

    @Query("SELECT ca FROM AttendanceStudent ca "
            + "JOIN FETCH ca.attendance a "
            + "JOIN FETCH a.route r "
            + "WHERE ca.student.id = :studentId "
            + "AND ca.date >= :startOfDay "
            + "ORDER BY ca.date DESC")
    List<AttendanceStudent> findByStudentIdSinceOrderByDateDesc(
            @Param("studentId") UUID studentId,
            @Param("startOfDay") LocalDateTime startOfDay);

    @Query(value = "SELECT ca FROM AttendanceStudent ca "
            + "JOIN FETCH ca.attendance a "
            + "JOIN FETCH a.route r "
            + "WHERE ca.student.id = :studentId "
            + "ORDER BY ca.date DESC",
            countQuery = "SELECT COUNT(ca) FROM AttendanceStudent ca WHERE ca.student.id = :studentId")
    Page<AttendanceStudent> findHistoryByStudentId(@Param("studentId") UUID studentId, Pageable pageable);
}
