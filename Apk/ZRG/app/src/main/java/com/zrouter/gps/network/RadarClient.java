package com.zrouter.gps.network;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class RadarClient {
    private static final String FRAMES_URL = "https://api.rainviewer.com/public/weather-maps.json";

    private RadarClient() {
    }

    public static RadarFrame fetchLatestFrame() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(FRAMES_URL).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("Radar service returned HTTP " + responseCode);
            }
            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(),
                    StandardCharsets.UTF_8
            ))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
            return parse(response.toString());
        } finally {
            connection.disconnect();
        }
    }

    private static RadarFrame parse(String response) throws IOException {
        try {
            JSONObject root = new JSONObject(response);
            String host = root.getString("host");
            URL hostUrl = new URL(host);
            String hostName = hostUrl.getHost();
            if (!"https".equalsIgnoreCase(hostUrl.getProtocol())
                    || hostName == null
                    || !(hostName.equals("rainviewer.com") || hostName.endsWith(".rainviewer.com"))) {
                throw new IOException("Radar service returned an unsupported tile host.");
            }
            JSONArray pastFrames = root.getJSONObject("radar").getJSONArray("past");
            if (pastFrames.length() == 0) {
                throw new IOException("Radar service returned no frames.");
            }
            JSONObject latestFrame = pastFrames.getJSONObject(pastFrames.length() - 1);
            String path = latestFrame.getString("path");
            if (!path.startsWith("/v2/radar/")) {
                throw new IOException("Radar service returned an unsupported tile path.");
            }
            return new RadarFrame(host, path, latestFrame.getLong("time"));
        } catch (JSONException exception) {
            throw new IOException("Radar service returned invalid metadata.", exception);
        }
    }

    public static final class RadarFrame {
        public final String host;
        public final String path;
        public final long time;

        RadarFrame(String host, String path, long time) {
            this.host = host;
            this.path = path;
            this.time = time;
        }
    }
}
