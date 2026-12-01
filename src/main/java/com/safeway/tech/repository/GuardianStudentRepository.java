package com.safeway.tech.repository;

import com.safeway.tech.domain.models.GuardianStudent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GuardianStudentRepository extends JpaRepository<GuardianStudent, UUID> {

    @Query("SELECT link FROM GuardianStudent link "
            + "JOIN FETCH link.guardian g "
            + "LEFT JOIN FETCH g.address "
            + "WHERE link.student.id IN :studentIds "
            + "AND link.student.transport.id = :transportId "
            + "AND link.active = true AND g.active = true")
    List<GuardianStudent> findActiveLinksWithGuardiansByStudentIdsAndTransportId(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("transportId") UUID transportId);

    @Query("SELECT CASE WHEN COUNT(link) > 0 THEN true ELSE false END "
            + "FROM GuardianStudent link WHERE link.guardian.id = :guardianId "
            + "AND link.student.id = :studentId AND link.active = true "
            + "AND link.guardian.active = true AND link.student.active = true")
    boolean existsActiveLink(
            @Param("guardianId") UUID guardianId,
            @Param("studentId") UUID studentId);

    @Query("SELECT link FROM GuardianStudent link WHERE link.guardian.id = :guardianId "
            + "AND link.student.id = :studentId")
    Optional<GuardianStudent> findByGuardianIdAndStudentId(
            @Param("guardianId") UUID guardianId,
            @Param("studentId") UUID studentId);

    @Query("SELECT link FROM GuardianStudent link "
            + "JOIN FETCH link.guardian g "
            + "LEFT JOIN FETCH g.address "
            + "JOIN FETCH link.student s "
            + "LEFT JOIN FETCH s.school sc "
            + "LEFT JOIN FETCH sc.address "
            + "LEFT JOIN FETCH s.transport "
            + "WHERE g.user.id = :userId "
            + "AND link.active = true AND g.active = true AND s.active = true "
            + "ORDER BY s.name ASC")
    List<GuardianStudent> findActiveLinksByGuardianUserId(@Param("userId") UUID userId);

    @Query("SELECT DISTINCT g.user.id FROM GuardianStudent link "
            + "JOIN link.guardian g "
            + "WHERE link.student.id = :studentId "
            + "AND link.active = true AND g.active = true "
            + "AND g.user IS NOT NULL AND g.user.active = true")
    List<UUID> findActiveGuardianUserIdsByStudentId(@Param("studentId") UUID studentId);
}
