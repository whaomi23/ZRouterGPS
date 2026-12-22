package com.zrouter.gps.network;

import com.google.gson.annotations.SerializedName;

public final class ZRouterReport {
    public long id;
    @SerializedName("device_id")
    public String deviceId;
    public Double latitude;
    public Double longitude;
    @SerializedName("speed_kmh")
    public Double speedKmh;
    public String status;
    @SerializedName("recorded_at")
    public String recordedAt;
}
