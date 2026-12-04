package com.safeway.tech.repository;

import com.safeway.tech.domain.models.VehicleReminder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleReminderRepository extends JpaRepository<VehicleReminder, UUID> {

    List<VehicleReminder> findByTransportIdAndActiveTrueOrderByDueDateAsc(UUID transportId);

    Optional<VehicleReminder> findByIdAndTransportIdAndActiveTrue(UUID id, UUID transportId);
}
