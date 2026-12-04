package com.safeway.tech.api.dto.reminder;

import com.safeway.tech.domain.enums.VehicleReminderCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record VehicleReminderRequest(
        @NotNull VehicleReminderCategory category,
        @NotBlank @Size(max = 120) String title,
        LocalDate dueDate,
        @Min(0) Integer dueMileage,
        @Min(1) @Max(60) Integer recurrenceMonths,
        @Size(max = 400) String notes
) {
}
