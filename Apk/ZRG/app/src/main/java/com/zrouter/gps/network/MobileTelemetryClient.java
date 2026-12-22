package com.zrouter.gps.network;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public final class MobileTelemetryClient {
    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build();

    private MobileTelemetryClient() {
    }

    public static final class MobileLoginResult {
        public final String token;
        public final String operatorId;
        public final String operatorName;

        private MobileLoginResult(String token, String operatorId, String operatorName) {
            this.token = token;
            this.operatorId = operatorId;
            this.operatorName = operatorName;
        }
    }

    public static String issueToken(
            String serverEndpoint,
            String username,
            char[] password,
            String deviceId
    ) throws IOException, JSONException, URISyntaxException {
        return issueTokenResult(serverEndpoint, username, password, deviceId).token;
    }

    public static MobileLoginResult issueTokenResult(
            String serverEndpoint,
            String username,
            char[] password,
            String deviceId
    ) throws IOException, JSONException, URISyntaxException {
        Request request = buildTokenRequest(serverEndpoint, username, password, deviceId);

        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JSONObject result;
            try {
                result = new JSONObject(body);
            } catch (JSONException exception) {
                String contentType = response.header("Content-Type", "desconocido");
                throw new IOException(
                        "El servidor devolvió una respuesta no JSON (HTTP "
                                + response.code()
                                + ", "
                                + contentType
                                + "). Verifica que Django esté activo y que el teléfono alcance la IP y el puerto configurados.",
                        exception
                );
            }
            if (!response.isSuccessful()) {
                throw new IOException(result.optString(
                        "error",
                        "El servidor rechazó la vinculación de este dispositivo."
                ));
            }
            String token = result.optString("token", "");
            if (token.isEmpty()) {
                throw new IOException("El servidor no devolvió un token para el dispositivo.");
            }
            return new MobileLoginResult(
                    token,
                    result.optString("operator_id", ""),
                    result.optString("operator_name", username.trim())
            );
        }
    }

    static Request buildTokenRequest(
            String serverEndpoint,
            String username,
            char[] password,
            String deviceId
    ) throws JSONException, URISyntaxException {
        JSONObject payload = new JSONObject()
                .put("username", username.trim())
                .put("password", new String(password))
                .put("deviceId", deviceId);
        return new Request.Builder()
                .url(buildTokenUrl(serverEndpoint))
                .header("Accept", "application/json")
                .post(RequestBody.create(payload.toString(), JSON_MEDIA_TYPE))
                .build();
    }

    public static String buildTokenUrl(String serverEndpoint)
            throws URISyntaxException {
        return buildApiUrl(serverEndpoint, "/api/mobile/token/");
    }

    public static String buildApiUrl(String serverEndpoint, String path)
            throws URISyntaxException {
        if (path == null || !path.startsWith("/")) {
            throw new IllegalArgumentException("The API path must be absolute.");
        }
        URI endpoint = SocketEndpoint.parseEndpoint(serverEndpoint);
        return new URI(
                endpoint.getScheme(),
                null,
                endpoint.getHost(),
                endpoint.getPort(),
                path,
                null,
                null
        ).toASCIIString();
    }
}
