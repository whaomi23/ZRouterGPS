package com.zrouter.gps.network;

import com.google.gson.annotations.SerializedName;

public final class LoginResponse {
    public String access;
    public String refresh;
    @SerializedName("device_token")
    public String deviceToken;
    @SerializedName("device_token_error")
    public String deviceTokenError;
    public ApiUser user;
}
