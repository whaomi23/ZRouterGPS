package com.zrouter.gps.network;

import com.google.gson.annotations.SerializedName;

public final class LoginRequest {
    public final String username;
    public final String password;
    @SerializedName("deviceId")
    public final String deviceId;

    public LoginRequest(String username, String password, String deviceId) {
        this.username = username;
        this.password = password;
        this.deviceId = deviceId;
    }
}
