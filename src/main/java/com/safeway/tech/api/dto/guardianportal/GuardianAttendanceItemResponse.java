package com.safeway.tech.api.dto.guardianportal;

import java.time.LocalDateTime;
import java.util.UUID;

public record GuardianAttendanceItemResponse(
        UUID attendanceId,
        String routeName,
        String routeType,
        String attendanceStatus,
        String presence,
        LocalDateTime date
) {
}
