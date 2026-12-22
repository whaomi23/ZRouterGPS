package com.zrouter.gps.tracking;

public final class RouteMonitor {
    private static final double EARTH_RADIUS_METERS = 6_371_000d;

    private RouteMonitor() {
    }

    public static double distanceMeters(
            double latitudeA,
            double longitudeA,
            double latitudeB,
            double longitudeB
    ) {
        double latitudeDelta = Math.toRadians(latitudeB - latitudeA);
        double longitudeDelta = Math.toRadians(longitudeB - longitudeA);
        double a = Math.sin(latitudeDelta / 2) * Math.sin(latitudeDelta / 2)
                + Math.cos(Math.toRadians(latitudeA))
                * Math.cos(Math.toRadians(latitudeB))
                * Math.sin(longitudeDelta / 2)
                * Math.sin(longitudeDelta / 2);
        return EARTH_RADIUS_METERS * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static double distanceToSegmentMeters(
            double latitude,
            double longitude,
            double startLatitude,
            double startLongitude,
            double endLatitude,
            double endLongitude
    ) {
        double meanLatitude = Math.toRadians(
                (latitude + startLatitude + endLatitude) / 3d
        );
        double scaleX = EARTH_RADIUS_METERS * Math.cos(meanLatitude);
        double scaleY = EARTH_RADIUS_METERS;
        double pointX = Math.toRadians(longitude) * scaleX;
        double pointY = Math.toRadians(latitude) * scaleY;
        double startX = Math.toRadians(startLongitude) * scaleX;
        double startY = Math.toRadians(startLatitude) * scaleY;
        double endX = Math.toRadians(endLongitude) * scaleX;
        double endY = Math.toRadians(endLatitude) * scaleY;
        double segmentX = endX - startX;
        double segmentY = endY - startY;
        double segmentLengthSquared = segmentX * segmentX + segmentY * segmentY;
        if (segmentLengthSquared == 0) {
            return distanceMeters(latitude, longitude, startLatitude, startLongitude);
        }
        double projection = ((pointX - startX) * segmentX + (pointY - startY) * segmentY)
                / segmentLengthSquared;
        double clampedProjection = Math.max(0, Math.min(1, projection));
        double nearestX = startX + clampedProjection * segmentX;
        double nearestY = startY + clampedProjection * segmentY;
        return Math.hypot(pointX - nearestX, pointY - nearestY);
    }

    public static long estimateEtaMinutes(double distanceMeters, float speedKmh) {
        if (!Double.isFinite(distanceMeters)
                || distanceMeters < 0
                || !Float.isFinite(speedKmh)
                || speedKmh < 5f) {
            return -1L;
        }
        double minutes = distanceMeters / (speedKmh * 1000d / 60d);
        return Math.max(1L, (long) Math.ceil(minutes));
    }
}
