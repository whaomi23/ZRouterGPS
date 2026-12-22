package com.zrouter.gps.network;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URISyntaxException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public final class MobileTeamChatClient {
    private static final String MESSAGES_PATH = "/api/mobile/chat/messages/";
    private static final String SEND_PATH = "/api/mobile/chat/messages/send/";
    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");
    private static final MediaType DEFAULT_MEDIA_TYPE =
            MediaType.parse("application/octet-stream");
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    private MobileTeamChatClient() {
    }

    public static final class Attachment {
        public final String name;
        public final String contentType;
        public final byte[] content;

        public Attachment(String name, String contentType, byte[] content) {
            if (name == null || name.trim().isEmpty() || content == null) {
                throw new IllegalArgumentException("Chat attachment data is invalid.");
            }
            this.name = name;
            this.contentType = contentType == null || contentType.contains("*")
                    ? DEFAULT_MEDIA_TYPE.toString()
                    : contentType;
            this.content = content;
        }
    }

    public static JSONObject fetchMessages(
            String serverEndpoint,
            String token,
            long afterId
    ) throws IOException, JSONException, URISyntaxException {
        String baseUrl = MobileTelemetryClient.buildApiUrl(serverEndpoint, MESSAGES_PATH);
        HttpUrl url = HttpUrl.parse(baseUrl);
        if (url == null) {
            throw new IOException("La URL del chat Django no es válida.");
        }
        Request request = new Request.Builder()
                .url(url.newBuilder()
                        .addQueryParameter("after_id", Long.toString(Math.max(0, afterId)))
                        .build())
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + token)
                .get()
                .build();
        return executeJson(request);
    }

    public static JSONObject sendMessage(
            String serverEndpoint,
            String token,
            String clientEventId,
            String message,
            List<Attachment> attachments
    ) throws IOException, JSONException, URISyntaxException {
        RequestBody body;
        if (attachments == null || attachments.isEmpty()) {
            JSONObject payload = new JSONObject()
                    .put("clientEventId", clientEventId)
                    .put("message", message);
            body = RequestBody.create(payload.toString(), JSON_MEDIA_TYPE);
        } else {
            MultipartBody.Builder multipart = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("clientEventId", clientEventId)
                    .addFormDataPart("message", message);
            for (Attachment attachment : attachments) {
                MediaType mediaType = MediaType.parse(attachment.contentType);
                multipart.addFormDataPart(
                        "attachments",
                        attachment.name,
                        RequestBody.create(attachment.content, mediaType == null
                                ? DEFAULT_MEDIA_TYPE : mediaType)
                );
            }
            body = multipart.build();
        }
        Request request = new Request.Builder()
                .url(MobileTelemetryClient.buildApiUrl(serverEndpoint, SEND_PATH))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + token)
                .post(body)
                .build();
        return executeJson(request);
    }

    private static JSONObject executeJson(Request request)
            throws IOException, JSONException {
        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JSONObject result;
            try {
                result = new JSONObject(body);
            } catch (JSONException exception) {
                throw new IOException("El servidor de chat devolvió una respuesta inválida.", exception);
            }
            if (!response.isSuccessful()) {
                throw new IOException(result.optString(
                        "error",
                        "No se pudo completar la operación del chat."
                ));
            }
            return result;
        }
    }
}
