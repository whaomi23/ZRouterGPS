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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WeatherClient {
    private static final String FORECAST_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f"
                    + "&current=temperature_2m,relative_humidity_2m,weather_code"
                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min"
                    + "&forecast_days=3&timezone=auto";

    private WeatherClient() {
    }

    public static WeatherData fetch(double latitude, double longitude) throws IOException, JSONException {
        URL url = new URL(String.format(Locale.US, FORECAST_URL, latitude, longitude));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("Weather service returned HTTP " + responseCode);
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

    private static WeatherData parse(String response) throws JSONException {
        JSONObject root = new JSONObject(response);
        JSONObject current = root.getJSONObject("current");
        JSONObject daily = root.getJSONObject("daily");
        JSONArray dates = daily.getJSONArray("time");
        JSONArray weatherCodes = daily.getJSONArray("weather_code");
        JSONArray minimumTemperatures = daily.getJSONArray("temperature_2m_min");
        JSONArray maximumTemperatures = daily.getJSONArray("temperature_2m_max");
        List<ForecastDay> forecastDays = new ArrayList<>();
        for (int i = 0; i < dates.length(); i++) {
            forecastDays.add(new ForecastDay(
                    dates.getString(i),
                    weatherCodes.getInt(i),
                    minimumTemperatures.getDouble(i),
                    maximumTemperatures.getDouble(i)
            ));
        }
        return new WeatherData(
                current.getDouble("temperature_2m"),
                current.getInt("relative_humidity_2m"),
                current.getInt("weather_code"),
                forecastDays
        );
    }

    public static String weatherDescription(int code) {
        if (code == 0) {
            return "Despejado";
        }
        if (code <= 3) {
            return code == 1 ? "Mayormente despejado" : code == 2 ? "Parcialmente nublado" : "Nublado";
        }
        if (code == 45 || code == 48) {
            return "Niebla";
        }
        if (code >= 51 && code <= 57) {
            return "Llovizna";
        }
        if (code >= 61 && code <= 67 || code == 80 || code == 81 || code == 82) {
            return "Lluvia";
        }
        if (code >= 71 && code <= 77 || code == 85 || code == 86) {
            return "Nieve";
        }
        if (code >= 95 && code <= 99) {
            return "Tormenta";
        }
        return "Condiciones variables";
    }

    public static final class WeatherData {
        public final double temperatureCelsius;
        public final int humidityPercent;
        public final int weatherCode;
        public final List<ForecastDay> forecastDays;

        WeatherData(
                double temperatureCelsius,
                int humidityPercent,
                int weatherCode,
                List<ForecastDay> forecastDays
        ) {
            this.temperatureCelsius = temperatureCelsius;
            this.humidityPercent = humidityPercent;
            this.weatherCode = weatherCode;
            this.forecastDays = forecastDays;
        }
    }

    public static final class ForecastDay {
        public final String date;
        public final int weatherCode;
        public final double minimumCelsius;
        public final double maximumCelsius;

        ForecastDay(String date, int weatherCode, double minimumCelsius, double maximumCelsius) {
            this.date = date;
            this.weatherCode = weatherCode;
            this.minimumCelsius = minimumCelsius;
            this.maximumCelsius = maximumCelsius;
        }
    }
}
