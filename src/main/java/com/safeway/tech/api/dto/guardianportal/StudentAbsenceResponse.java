package com.safeway.tech.api.dto.guardianportal;

import java.time.LocalDate;
import java.util.UUID;

public record StudentAbsenceResponse(
        UUID id,
        UUID studentId,
        String studentName,
        LocalDate absenceDate,
        String reason,
        String reportedByName
) {
}
