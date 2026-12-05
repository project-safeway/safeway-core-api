package com.safeway.tech.service.services;

import com.safeway.tech.domain.enums.PresenceStatusEnum;
import com.safeway.tech.domain.enums.RouteTypeEnum;
import com.safeway.tech.domain.models.Address;
import com.safeway.tech.domain.models.AttendanceStudent;
import com.safeway.tech.domain.models.GuardianStudent;
import com.safeway.tech.domain.models.RouteStudent;
import com.safeway.tech.infra.location.VehicleLocationSnapshot;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class GuardianLiveTrackingCalculator {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final double URBAN_ROAD_FACTOR = 1.3;
    private static final double DEFAULT_SPEED_KMH = 25.0;
    private static final double MIN_LIVE_SPEED_KMH = 8.0;
    private static final double MIN_EFFECTIVE_SPEED_KMH = 15.0;
    private static final double MAX_EFFECTIVE_SPEED_KMH = 60.0;

    private GuardianLiveTrackingCalculator() {
    }

    static List<RouteStudent> sortActiveRouteStudents(List<RouteStudent> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        return raw.stream()
                .filter(rs -> rs.isActive() && rs.getStudent() != null && rs.getStudent().isActive())
                .sorted(Comparator
                        .comparing(RouteStudent::getGeneralOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(RouteStudent::getBoardingOrder,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(rs -> rs.getStudent().getId()))
                .toList();
    }

    static Set<UUID> extractMarkedStudentIds(List<AttendanceStudent> records) {
        if (records == null || records.isEmpty()) {
            return Set.of();
        }
        Set<UUID> ids = new HashSet<>();
        for (AttendanceStudent record : records) {
            if (record.getStudent() != null && record.getPresence() != null) {
                ids.add(record.getStudent().getId());
            }
        }
        return ids;
    }

    static int countPendingStopsBefore(
            UUID studentId,
            List<RouteStudent> orderedStudents,
            Set<UUID> markedIds) {
        if (orderedStudents.isEmpty()) {
            return 0;
        }
        List<RouteStudent> pending = orderedStudents.stream()
                .filter(rs -> !markedIds.contains(rs.getStudent().getId()))
                .toList();
        if (pending.isEmpty()) {
            return 0;
        }
        RouteStudent target = pending.stream()
                .filter(rs -> studentId.equals(rs.getStudent().getId()))
                .findFirst()
                .orElse(null);
        if (target == null || samePickupStop(pending.get(0), target)) {
            return 0;
        }
        Set<String> stopsBefore = new HashSet<>();
        for (RouteStudent candidate : pending) {
            if (samePickupStop(candidate, target)) {
                break;
            }
            stopsBefore.add(stopIdentity(candidate));
        }
        return stopsBefore.size();
    }

    static LiveEtaInfo buildLiveEta(
            GuardianStudent link,
            VehicleLocationSnapshot snapshot,
            String todayStatus,
            RouteTypeEnum routeType) {
        Address target = resolveEtaTargetAddress(link, todayStatus, routeType);
        Integer distanceMeters = null;
        Integer etaMinutes = null;
        if (target != null && target.getLatitude() != null && target.getLongitude() != null) {
            double rawMeters = haversineMeters(
                    snapshot.latitude(), snapshot.longitude(),
                    target.getLatitude().doubleValue(), target.getLongitude().doubleValue());
            double roadMeters = rawMeters * URBAN_ROAD_FACTOR;
            distanceMeters = (int) Math.round(roadMeters);
            double speedKmh = snapshot.speedKmh() != null && snapshot.speedKmh() >= MIN_LIVE_SPEED_KMH
                    ? Math.min(MAX_EFFECTIVE_SPEED_KMH, Math.max(MIN_EFFECTIVE_SPEED_KMH, snapshot.speedKmh()))
                    : DEFAULT_SPEED_KMH;
            etaMinutes = Math.max(1, (int) Math.round(((roadMeters / 1000.0) / speedKmh) * 60.0));
        }
        return new LiveEtaInfo(
                snapshot.latitude(), snapshot.longitude(), distanceMeters, etaMinutes, snapshot.updatedAt());
    }

    static Address resolveEtaTargetAddress(GuardianStudent link, String todayStatus, RouteTypeEnum routeType) {
        boolean isFromSchool = routeType == RouteTypeEnum.FROM_SCHOOL;
        boolean isPresent = PresenceStatusEnum.PRESENT.name().equals(todayStatus);
        boolean targetSchool = isFromSchool ? !isPresent : isPresent;
        if (targetSchool && link.getStudent().getSchool() != null) {
            return link.getStudent().getSchool().getAddress();
        }
        return link.getGuardian() != null ? link.getGuardian().getAddress() : null;
    }

    static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    private static boolean samePickupStop(RouteStudent left, RouteStudent right) {
        if (left.getStudent().getId().equals(right.getStudent().getId())) {
            return true;
        }
        return left.getAddress() != null && right.getAddress() != null
                && left.getAddress().getId() != null
                && left.getAddress().getId().equals(right.getAddress().getId());
    }

    private static String stopIdentity(RouteStudent rs) {
        if (rs.getAddress() != null && rs.getAddress().getId() != null) {
            return "addr:" + rs.getAddress().getId();
        }
        return "stu:" + rs.getStudent().getId();
    }

    record LiveEtaInfo(
            Double latitude,
            Double longitude,
            Integer distanceMeters,
            Integer etaMinutes,
            Instant updatedAt
    ) {
        static final LiveEtaInfo EMPTY = new LiveEtaInfo(null, null, null, null, null);
    }
}
