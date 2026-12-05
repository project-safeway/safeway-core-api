package com.safeway.tech.api.dto.guardianportal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

public record GuardianStudentSummaryResponse(
        UUID studentId,
        String studentName,
        String schoolName,
        String classroom,
        BigDecimal monthlyFee,
        Integer dueDate,
        String driverName,
        String driverPhone,
        String driverPixKey,
        String transportModel,
        String transportLicensePlate,
        String todayStatus,
        String todayAttendanceStatus,
        String todayRouteName,
        LocalDateTime todayUpdatedAt,
        boolean todayAbsenceReported,
        UUID todayAbsenceId,
        String todayAbsenceReason,
        Double vanLatitude,
        Double vanLongitude,
        Integer vanDistanceMeters,
        Integer vanEtaMinutes,
        Instant vanUpdatedAt,
        String todayRouteType,
        Double homeLatitude,
        Double homeLongitude,
        Double schoolLatitude,
        Double schoolLongitude,
        Boolean liveTrackingAllowed,
        Integer stopsBeforeStudent
) {
}
