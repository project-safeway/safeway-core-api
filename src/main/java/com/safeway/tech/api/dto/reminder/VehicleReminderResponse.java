package com.safeway.tech.api.dto.reminder;

import com.safeway.tech.domain.enums.VehicleReminderCategory;

import java.time.LocalDate;
import java.util.UUID;

public record VehicleReminderResponse(
        UUID id,
        VehicleReminderCategory category,
        String title,
        LocalDate dueDate,
        Integer dueMileage,
        Integer recurrenceMonths,
        LocalDate lastCompletedAt,
        String notes
) {
}
