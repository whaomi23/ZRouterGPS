package com.zrouter.gps.network;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

public interface ApiService {
    @POST("api/login/")
    Call<LoginResponse> login(@Body LoginRequest request);

    @GET("api/perfil/")
    Call<Map<String, Object>> getProfile();

    @POST("api/zrouter/reporte/")
    Call<ZRouterReport> sendReport(@Body ZRouterReportRequest request);

    @GET("api/zrouter/reportes/")
    Call<ZRouterReportsResponse> getReports();
}
