package com.zrouter.gps.network;

import com.google.gson.annotations.SerializedName;

public final class ApiUser {
    public long id;
    public String username;
    public String email;
    @SerializedName("full_name")
    public String fullName;
    @SerializedName("operator_code")
    public String operatorCode;
}
