package com.safeway.tech.api.dto.guardianportal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record StudentAbsenceRequest(
        @NotNull LocalDate absenceDate,
        @Size(max = 255) String reason
) {
}
