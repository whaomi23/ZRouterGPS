package com.zrouter.gps.receiver;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.zrouter.gps.data.TrackingPreferences;
import com.zrouter.gps.tracking.TrackingForegroundService;

public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "ZRouterBootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        long scheduledTripAt = TrackingPreferences.getScheduledTripAt(context);
        if (scheduledTripAt > System.currentTimeMillis()) {
            TripReminderReceiver.schedule(context, scheduledTripAt);
        } else if (scheduledTripAt != 0) {
            TrackingPreferences.setScheduledTripAt(context, 0);
        }
        if (!TrackingPreferences.shouldAutoStart(context)
                || !TrackingPreferences.isTrackingRequested(context)) {
            return;
        }
        if (TrackingPreferences.getOperatorCode(context).isEmpty()) {
            Log.w(TAG, "Tracking was not resumed because the operator profile is incomplete.");
            return;
        }
        if (!hasLocationPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                || !hasLocationPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                && !hasLocationPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            Log.w(TAG, "Tracking was not resumed because background location permission is missing.");
            return;
        }

        Intent serviceIntent = new Intent(context, TrackingForegroundService.class)
                .setAction(TrackingForegroundService.ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } catch (RuntimeException exception) {
            Log.e(TAG, "Android rejected the tracking service launch after boot.", exception);
        }
    }

    private boolean hasLocationPermission(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }
}
