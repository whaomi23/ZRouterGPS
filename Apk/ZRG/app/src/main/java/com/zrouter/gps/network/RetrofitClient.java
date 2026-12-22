package com.zrouter.gps.network;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.zrouter.gps.data.MobileTelemetryCredentials;

import java.io.IOException;
import java.net.URISyntaxException;
import java.security.GeneralSecurityException;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class RetrofitClient {
    private RetrofitClient() {
    }

    public static ApiService createPublic(String serverEndpoint)
            throws URISyntaxException {
        return create(serverEndpoint, null);
    }

    public static ApiService createAuthenticated(String serverEndpoint, Context context)
            throws URISyntaxException {
        if (context == null) {
            throw new IllegalArgumentException("Context is required for authenticated requests.");
        }
        return create(serverEndpoint, context.getApplicationContext());
    }

    private static ApiService create(String serverEndpoint, Context authenticatedContext)
            throws URISyntaxException {
        String baseUrl = MobileTelemetryClient.buildApiUrl(serverEndpoint, "/");
        OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder();
        if (authenticatedContext != null) {
            clientBuilder.addInterceptor(chain -> {
                String accessToken;
                try {
                    accessToken = MobileTelemetryCredentials.getJwtAccessToken(
                            authenticatedContext
                    );
                } catch (GeneralSecurityException | IOException exception) {
                    throw new IOException("Unable to read the saved JWT access token.", exception);
                }
                okhttp3.Request.Builder request = chain.request().newBuilder();
                if (!accessToken.isEmpty()) {
                    request.header("Authorization", "Bearer " + accessToken);
                }
                return chain.proceed(request.build());
            });
        }
        Gson gson = new GsonBuilder().create();
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(clientBuilder.build())
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(ApiService.class);
    }
}
