package com.zrouter.gps.network;

import android.util.Log;

import com.zrouter.gps.BuildConfig;

import org.json.JSONObject;

import io.socket.client.Ack;
import io.socket.client.Socket;

public final class SocketManager {
    private static final String TAG = "ZRouterSocketManager";

    public interface AcknowledgementListener {
        void onAcknowledged(JSONObject acknowledgement);
    }

    private final Socket socket;

    public SocketManager(Socket socket) {
        if (socket == null) {
            throw new IllegalArgumentException("The Socket.IO connection cannot be null.");
        }
        this.socket = socket;
    }

    public boolean isConnected() {
        return socket.connected();
    }

    public boolean sendTelemetry(
            JSONObject payload,
            AcknowledgementListener acknowledgementListener
    ) {
        if (!socket.connected()) {
            Log.d(TAG, "Cannot emit location: Socket.IO is disconnected.");
            return false;
        }

        String eventId = payload.optString("eventId", "");
        Log.d(
                TAG,
                "Emitting location event: eventId=" + eventId
                        + ", speedMps=" + payload.optDouble("speedMetersPerSecond", 0)
                        + ", temperatureC=" + payload.opt("ambientTemperatureC")
                        + ", humidityPercent=" + payload.opt("humidityPercent")
                        + ", phoneBatteryPercent=" + payload.opt("phoneBatteryPercent")
        );
        if (BuildConfig.DEBUG) {
            Log.d(
                    TAG,
                    "Location coordinates: latitude=" + payload.optDouble("latitude")
                            + ", longitude=" + payload.optDouble("longitude")
                            + ", accuracyMeters=" + payload.optDouble("accuracyMeters", -1)
            );
        }
        socket.emit("location", new Object[]{payload}, (Ack) args -> {
            JSONObject acknowledgement = args.length > 0 && args[0] instanceof JSONObject
                    ? (JSONObject) args[0]
                    : null;
            if (acknowledgement == null) {
                Log.d(TAG, "Location event received no JSON acknowledgement: eventId=" + eventId);
            } else {
                Log.d(
                        TAG,
                        "Location event acknowledgement: eventId="
                                + acknowledgement.optString("eventId", eventId)
                                + ", ok=" + acknowledgement.optBoolean("ok", false)
                                + ", gpsDistanceKm="
                                + acknowledgement.optDouble("gpsDistanceKm", 0)
                                + ", error=" + acknowledgement.optString("error", "")
                );
            }
            if (acknowledgementListener != null) {
                acknowledgementListener.onAcknowledged(acknowledgement);
            }
        });
        return true;
    }
}
