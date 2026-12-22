package com.zrouter.gps.network;

import com.google.gson.annotations.SerializedName;

import java.util.Map;

public final class ZRouterReportRequest {
    @SerializedName("device_id")
    public final String deviceId;
    public final Double latitude;
    public final Double longitude;
    @SerializedName("accuracy_meters")
    public final Double accuracyMeters;
    @SerializedName("speed_kmh")
    public final Double speedKmh;
    public final String status;
    public final Map<String, Object> payload;
    @SerializedName("recorded_at")
    public final String recordedAt;

    public ZRouterReportRequest(
            String deviceId,
            Double latitude,
            Double longitude,
            Double accuracyMeters,
            Double speedKmh,
            String status,
            Map<String, Object> payload,
            String recordedAt
    ) {
        this.deviceId = deviceId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.speedKmh = speedKmh;
        this.status = status;
        this.payload = payload;
        this.recordedAt = recordedAt;
    }
}
