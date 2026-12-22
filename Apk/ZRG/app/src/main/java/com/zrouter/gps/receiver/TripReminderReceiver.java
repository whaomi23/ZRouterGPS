package com.zrouter.gps.receiver;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.zrouter.gps.R;
import com.zrouter.gps.data.TrackingPreferences;
import com.zrouter.gps.ui.MainActivity;

public final class TripReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "ZRouterTripReminder";
    private static final String ACTION_TRIP_REMINDER = "com.zrouter.gps.action.TRIP_REMINDER";
    private static final String CHANNEL_ID = "zrouter_trip_reminders";
    private static final int REQUEST_CODE = 7102;
    private static final int NOTIFICATION_ID = 7103;

    public static void schedule(Context context, long scheduledAt) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            throw new IllegalStateException("Alarm service is unavailable.");
        }
        alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                scheduledAt,
                reminderPendingIntent(context)
        );
        TrackingPreferences.setScheduledTripAt(context, scheduledAt);
    }

    public static void cancel(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pendingIntent = reminderPendingIntent(context);
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
        pendingIntent.cancel();
        TrackingPreferences.setScheduledTripAt(context, 0);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_TRIP_REMINDER.equals(intent.getAction())) {
            return;
        }
        TrackingPreferences.setScheduledTripAt(context, 0);
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Trip reminder was not shown because notification permission is missing.");
            return;
        }

        NotificationManager notificationManager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager == null) {
            Log.e(TAG, "Trip reminder was not shown because notification service is unavailable.");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID,
                    "Recordatorios de viaje",
                    NotificationManager.IMPORTANCE_HIGH
            ));
        }
        Intent openAppIntent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        notificationManager.notify(NOTIFICATION_ID, new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_nav_map)
                .setContentTitle("Hora de iniciar el viaje")
                .setContentText("Toca para abrir ZRouter GPS y comenzar.")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build());
    }

    private static PendingIntent reminderPendingIntent(Context context) {
        Intent intent = new Intent(context, TripReminderReceiver.class)
                .setAction(ACTION_TRIP_REMINDER);
        return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
