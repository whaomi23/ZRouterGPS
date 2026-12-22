package com.zrouter.gps.tracking;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.provider.Settings;

import com.zrouter.gps.R;
import com.zrouter.gps.data.MobileTelemetryCredentials;
import com.zrouter.gps.data.TrackingPreferences;
import com.zrouter.gps.data.LocalLogisticsStore;
import com.zrouter.gps.network.SocketManager;
import com.zrouter.gps.network.SocketEndpoint;
import com.zrouter.gps.network.MobileTeamChatClient;
import com.zrouter.gps.network.WeatherClient;
import com.zrouter.gps.ui.MainActivity;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.security.GeneralSecurityException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.socket.client.IO;
import io.socket.client.Socket;
import io.socket.emitter.Emitter;
import io.socket.engineio.client.transports.Polling;
import okhttp3.OkHttpClient;

public class TrackingForegroundService extends Service {
    public static final String ACTION_START = "com.zrouter.gps.action.START_TRACKING";
    public static final String ACTION_STOP = "com.zrouter.gps.action.STOP_TRACKING";
    public static final String ACTION_SEND_PANIC = "com.zrouter.gps.action.SEND_PANIC";
    public static final String ACTION_SHOW_APP_HEAD = "com.zrouter.gps.action.SHOW_APP_HEAD";
    public static final String ACTION_HIDE_APP_HEAD = "com.zrouter.gps.action.HIDE_APP_HEAD";
    public static final String ACTION_APP_VISIBLE = "com.zrouter.gps.action.APP_VISIBLE";
    public static final String ACTION_APP_HIDDEN = "com.zrouter.gps.action.APP_HIDDEN";
    public static final String ACTION_CHAT_BACKGROUND_START =
            "com.zrouter.gps.action.CHAT_BACKGROUND_START";
    public static final String ACTION_CHAT_SCREEN_CHANGED =
            "com.zrouter.gps.action.CHAT_SCREEN_CHANGED";
    public static final String ACTION_SYNC_OPERATIONS = "com.zrouter.gps.action.SYNC_OPERATIONS";
    public static final String ACTION_STATUS = "com.zrouter.gps.action.TRACKING_STATUS";
    public static final String ACTION_LOCATION_UPDATE = "com.zrouter.gps.action.LOCATION_UPDATE";
    public static final String ACTION_OPERATION_EVENT = "com.zrouter.gps.action.OPERATION_EVENT";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_LATITUDE = "latitude";
    public static final String EXTRA_LONGITUDE = "longitude";
    public static final String EXTRA_SPEED_METERS_PER_SECOND = "speed_meters_per_second";
    public static final String EXTRA_ACCURACY_METERS = "accuracy_meters";
    public static final String EXTRA_LOCATION_TIME_MILLIS = "location_time_millis";
    public static final String EXTRA_LOCATION_PROVIDER = "location_provider";
    public static final String EXTRA_EVENT_TITLE = "event_title";
    public static final String EXTRA_EVENT_DETAIL = "event_detail";
    public static final String EXTRA_EVENT_TYPE = "event_type";

    private static final String TAG = "ZRouterTrackingService";
    private static final String CHANNEL_ID = "zrouter_tracking_v2";
    private static final String CHAT_CHANNEL_ID = "zrouter_chat_messages_v1";
    private static final int NOTIFICATION_ID = 7001;
    private static final int OPERATION_EVENT_NOTIFICATION_ID = 7002;
    private static final int CHAT_NOTIFICATION_ID_BASE = 8100;
    private static final long LOCATION_INTERVAL_MS = 5_000L;
    private static final long TELEMETRY_INTERVAL_MS = 5_000L;
    private static final float LOCATION_DISTANCE_METERS = 0f;
    private static final long MAX_LOCATION_AGE_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final long MAX_SPEED_SAMPLE_AGE_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final long WEATHER_REFRESH_INTERVAL_MS = TimeUnit.MINUTES.toMillis(1);
    private static final long VOICE_ANNOUNCEMENT_INTERVAL_MS = TimeUnit.MINUTES.toMillis(1);
    private static final long CHAT_DATABASE_POLL_INTERVAL_MS = TimeUnit.SECONDS.toMillis(5);
    private static final long CHAT_TOAST_DURATION_MS = TimeUnit.SECONDS.toMillis(5);
    private static final long TELEMETRY_RECONNECT_DELAY_MS = TimeUnit.SECONDS.toMillis(5);
    private static final long TELEMETRY_ACK_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(15);
    private LocationManager locationManager;
    private LocationListener locationListener;
    private WindowManager windowManager;
    private View chatHeadView;
    private TextView chatHeadBadge;
    private WindowManager.LayoutParams chatHeadParams;
    private View incomingChatToastView;
    private TextView incomingChatToastSender;
    private TextView incomingChatToastBody;
    private final Runnable incomingChatToastDismissRunnable = this::removeIncomingChatToast;
    private volatile boolean appVisible;
    private final AtomicInteger chatNotificationIds = new AtomicInteger(CHAT_NOTIFICATION_ID_BASE);
    private PowerManager.WakeLock foregroundWakeLock;
    private Bitmap notificationLogo;
    private LocalLogisticsStore logisticsStore;
    private volatile Socket socketIo;
    private final AtomicBoolean socketConnected = new AtomicBoolean(false);
    private volatile SocketManager telemetrySocketManager;
    private final AtomicBoolean telemetryRequestInFlight = new AtomicBoolean(false);
    private final AtomicLong telemetryRequestGeneration = new AtomicLong();
    private volatile String socketConfiguredEndpoint = "";
    private volatile String socketConfiguredToken = "";
    private volatile long telemetryLocationInFlightId = -1;
    private volatile String telemetryEventIdInFlight;
    private Double ambientTemperatureCelsius;
    private Integer relativeHumidityPercent;
    private final Set<Long> operationEventIdsInFlight =
            Collections.synchronizedSet(new HashSet<>());
    private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Location lastLocation;
    private Location previousSpeedLocation;
    private float currentSpeedKmh;
    private float totalDistanceMeters;
    private String weatherSummary = "Clima: esperando ubicación";
    private String notificationStatus = "Seguimiento activo";
    private long lastWeatherFetchAt;
    private boolean stopping;
    private boolean pendingPanicAlert;
    private Emitter.Listener connectListener;
    private Emitter.Listener disconnectListener;
    private Emitter.Listener connectErrorListener;
    private final ExecutorService chatDatabaseExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean chatDatabasePollInFlight = new AtomicBoolean(false);
    private final Runnable chatDatabasePollRunnable = this::pollTeamChatDatabase;
    private final Runnable telemetryReconnectRunnable = () -> {
        if (!stopping
                && TrackingPreferences.isTrackingRequested(this)
                && socketConnected.get()) {
            flushQueuedLocations();
        }
    };
    private final Runnable telemetryIntervalRunnable = new Runnable() {
        @Override
        public void run() {
            if (stopping) {
                return;
            }
            Location location = lastLocation;
            if (location != null) {
                sendLocation(location);
            } else {
                Log.d(TAG, "Waiting for the first GPS sample before sending telemetry.");
            }
            mainHandler.postDelayed(this, TELEMETRY_INTERVAL_MS);
        }
    };
    private TextToSpeech textToSpeech;
    private boolean textToSpeechReady;
    private final ArrayDeque<String> pendingChatVoiceMessages = new ArrayDeque<>();
    private final Runnable voiceAnnouncementRunnable = new Runnable() {
        @Override
        public void run() {
            if (stopping) {
                return;
            }
            announceTrackingStatus();
            mainHandler.postDelayed(this, VOICE_ANNOUNCEMENT_INTERVAL_MS);
        }
    };

    public static void startTracking(Context context) {
        Intent intent = new Intent(context, TrackingForegroundService.class)
                .setAction(ACTION_START);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stopTracking(Context context) {
        context.startService(new Intent(context, TrackingForegroundService.class)
                .setAction(ACTION_STOP));
    }

    public static void requestOperationEventSync(Context context) {
        if (TrackingPreferences.isTrackingRequested(context)) {
            context.startService(new Intent(context, TrackingForegroundService.class)
                    .setAction(ACTION_SYNC_OPERATIONS));
        }
    }

    public static void refreshTelemetryConnection(Context context) {
        if (TrackingPreferences.isTrackingRequested(context)) {
            context.startService(new Intent(context, TrackingForegroundService.class)
                    .setAction(ACTION_SYNC_OPERATIONS));
        }
    }

    public static void sendPanicAlert(Context context) {
        ContextCompat.startForegroundService(
                context,
                new Intent(context, TrackingForegroundService.class)
                        .setAction(ACTION_SEND_PANIC)
        );
    }

    public static void showAppHead(Context context) {
        TrackingPreferences.setAppHeadEnabled(context, true);
        Intent intent = new Intent(context, TrackingForegroundService.class)
                .setAction(ACTION_SHOW_APP_HEAD);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void hideAppHead(Context context) {
        TrackingPreferences.setAppHeadEnabled(context, false);
        context.startService(new Intent(context, TrackingForegroundService.class)
                .setAction(ACTION_HIDE_APP_HEAD));
    }

    public static void startChatBackgroundPolling(Context context) {
        if (TrackingPreferences.getEndpoint(context).trim().isEmpty()
                || !MobileTelemetryCredentials.hasToken(context)) {
            return;
        }
        TrackingPreferences.setChatBackgroundEnabled(context, true);
        ContextCompat.startForegroundService(
                context,
                new Intent(context, TrackingForegroundService.class)
                        .setAction(ACTION_CHAT_BACKGROUND_START)
        );
    }

    public static void setChatScreenVisible(Context context, boolean visible) {
        TrackingPreferences.setChatScreenVisible(context, visible);
        if (!TrackingPreferences.isTrackingRequested(context)
                && !TrackingPreferences.isAppHeadEnabled(context)
                && !TrackingPreferences.isChatBackgroundEnabled(context)) {
            return;
        }
        ContextCompat.startForegroundService(
                context,
                new Intent(context, TrackingForegroundService.class)
                        .setAction(ACTION_CHAT_SCREEN_CHANGED)
        );
    }

    public static void setAppVisible(Context context, boolean visible) {
        TrackingPreferences.setAppVisible(context, visible);
        if (!TrackingPreferences.isTrackingRequested(context)
                && !TrackingPreferences.isAppHeadEnabled(context)
                && !TrackingPreferences.isChatBackgroundEnabled(context)) {
            return;
        }
        ContextCompat.startForegroundService(
                context,
                new Intent(context, TrackingForegroundService.class)
                        .setAction(visible ? ACTION_APP_VISIBLE : ACTION_APP_HIDDEN)
        );
    }

    @Override
    public void onCreate() {
        super.onCreate();
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        appVisible = TrackingPreferences.isAppVisible(this);
        logisticsStore = new LocalLogisticsStore(this);
        createNotificationChannel();
        BitmapFactory.Options logoOptions = new BitmapFactory.Options();
        logoOptions.inSampleSize = 4;
        notificationLogo = BitmapFactory.decodeResource(
                getResources(),
                R.drawable.zrouter_app_icon,
                logoOptions
        );
        initializeTextToSpeech();
        acquireForegroundWakeLock();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null || intent.getAction() == null
                ? TrackingPreferences.isAppHeadEnabled(this) ? ACTION_SHOW_APP_HEAD
                : TrackingPreferences.isTrackingRequested(this) ? ACTION_START
                : TrackingPreferences.isChatBackgroundEnabled(this)
                        ? ACTION_CHAT_BACKGROUND_START : ACTION_START
                : intent.getAction();
        Log.i(TAG, "Tracking service command: " + action);
        if (ACTION_SYNC_OPERATIONS.equals(action)) {
            if (socketIo != null) {
                connectSocketIo();
                if (socketIo != null && socketConnected.get()) {
                    flushQueuedOperationEvents(socketIo);
                    flushQueuedLocations();
                }
                updateChatDatabasePolling();
                return START_NOT_STICKY;
            }
            if (!TrackingPreferences.isTrackingRequested(this)) {
                if (TrackingPreferences.isAppHeadEnabled(this)
                        || TrackingPreferences.isChatBackgroundEnabled(this)) {
                    connectSocketIo();
                    updateChatDatabasePolling();
                    return START_NOT_STICKY;
                }
                stopSelf(startId);
                return START_NOT_STICKY;
            }
            action = ACTION_START;
        }
        if (ACTION_STOP.equals(action)) {
            stopTrackingInternal(true);
            return START_NOT_STICKY;
        }
        if (ACTION_HIDE_APP_HEAD.equals(action)) {
            removeChatHead();
            if (!TrackingPreferences.isTrackingRequested(this)
                    && !TrackingPreferences.isChatBackgroundEnabled(this)) {
                stopTrackingInternal(false);
            } else {
                if (startAsForegroundForCurrentFeatures()) {
                    updateChatDatabasePolling();
                } else {
                    stopTrackingInternal(false);
                }
            }
            return START_NOT_STICKY;
        }
        acquireForegroundWakeLock();
        if (ACTION_SEND_PANIC.equals(action)) {
            startPanicAlertFlow();
            return START_STICKY;
        }
        if (ACTION_SHOW_APP_HEAD.equals(action)) {
            if (!startAsForegroundForCurrentFeatures()) {
                stopTrackingInternal(false);
                return START_NOT_STICKY;
            }
            stopping = false;
            appVisible = TrackingPreferences.isAppVisible(this);
            if (intent != null) {
                TrackingPreferences.setAppHeadEnabled(this, true);
            }
            if (TrackingPreferences.isTrackingRequested(this)) {
                connectSocketIo();
            }
            if (appVisible) {
                removeChatHead();
            } else {
                showChatHead();
            }
            updateChatDatabasePolling();
            if (TrackingPreferences.isTrackingRequested(this) && locationListener == null) {
                startTracking(this);
            }
            publishStatus("Burbuja de app activa.");
            return START_STICKY;
        }
        if (ACTION_CHAT_BACKGROUND_START.equals(action)) {
            TrackingPreferences.setChatBackgroundEnabled(this, true);
            if (!startAsForegroundForCurrentFeatures()) {
                stopTrackingInternal(false);
                return START_NOT_STICKY;
            }
            stopping = false;
            appVisible = TrackingPreferences.isAppVisible(this);
            updateChatDatabasePolling();
            publishStatus("Chat en segundo plano · sincronizando base de datos.");
            return START_STICKY;
        }
        if (ACTION_CHAT_SCREEN_CHANGED.equals(action)) {
            if (!startAsForegroundForCurrentFeatures()) {
                stopTrackingInternal(false);
                return START_NOT_STICKY;
            }
            stopping = false;
            updateChatDatabasePolling();
            return START_STICKY;
        }
        if (ACTION_APP_VISIBLE.equals(action) || ACTION_APP_HIDDEN.equals(action)) {
            if (!startAsForegroundForCurrentFeatures()) {
                stopTrackingInternal(false);
                return START_NOT_STICKY;
            }
            stopping = false;
            appVisible = ACTION_APP_VISIBLE.equals(action);
            TrackingPreferences.setAppVisible(this, appVisible);
            if (appVisible) {
                removeIncomingChatToast();
            }
            if (TrackingPreferences.isAppHeadEnabled(this)) {
                if (appVisible) {
                    removeChatHead();
                } else {
                    showChatHead();
                    if (TrackingPreferences.isTrackingRequested(this)) {
                        connectSocketIo();
                    }
                }
            }
            updateChatDatabasePolling();
            if (TrackingPreferences.isTrackingRequested(this) && locationListener == null) {
                startTracking(this);
            }
            return START_STICKY;
        }
        if (!startAsForeground()) {
            stopTrackingInternal(false);
            return START_NOT_STICKY;
        }

        if (!hasLocationPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                && !hasLocationPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            publishStatus("Permite el acceso a la ubicación para iniciar el seguimiento.");
            stopTrackingInternal(false);
            return START_NOT_STICKY;
        }

        stopping = false;
        TrackingPreferences.setTrackingRequested(this, true);
        startLocationUpdates();
        scheduleTelemetryInterval();
        scheduleVoiceAnnouncement();
        String endpoint = TrackingPreferences.getEndpoint(this).trim();
        if (endpoint.isEmpty()) {
            publishStatus("Servicio activo · ubicaciones guardadas localmente; servidor sin configurar.");
        } else {
            try {
                SocketEndpoint.parseEndpoint(endpoint);
                publishStatus("Conectando telemetría y operaciones por Socket.IO…");
                connectSocketIo();
            } catch (URISyntaxException | IllegalArgumentException exception) {
                Log.w(TAG, "Invalid optional Socket.IO endpoint; continuing with local notification only.", exception);
                publishStatus("Servicio activo · URL de servidor inválida; notificación local.");
            }
        }
        if (socketIo != null && socketConnected.get()) {
            flushQueuedOperationEvents(socketIo);
            flushQueuedLocations();
        }
        updateChatDatabasePolling();
        return START_STICKY;
    }

    private boolean startAsForeground() {
        return startAsForeground(
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                "Preparando servicio de ubicación…"
        );
    }

    private boolean startAsForegroundForCurrentFeatures() {
        if (TrackingPreferences.isTrackingRequested(this)) {
            return startAsForeground();
        }
        return startAsForeground(
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                "Preparando sincronización del chat…"
        );
    }

    private boolean startAsForeground(int foregroundServiceType, String initialStatus) {
        Notification notification = buildNotification(initialStatus);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                        NOTIFICATION_ID,
                        notification,
                        foregroundServiceType
                );
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            return true;
        } catch (SecurityException exception) {
            Log.e(TAG, "Android denied the foreground service.", exception);
            publishStatus("Android bloqueó el servicio en primer plano.");
            return false;
        }
    }

    private void flushQueuedOperationEvents(Socket client) {
        if (logisticsStore == null || !socketConnected.get() || socketIo != client) {
            return;
        }
        try {
            for (LocalLogisticsStore.OperationEvent event
                    : logisticsStore.getPendingOperationEvents(50)) {
                if (!socketConnected.get() || socketIo != client) {
                    return;
                }
                if (!operationEventIdsInFlight.add(event.id)) {
                    continue;
                }
                JSONObject payload = new JSONObject()
                        .put("eventId", event.id)
                        .put("type", event.type)
                        .put("title", event.title)
                        .put("detail", event.detail)
                        .put("operatorId", TrackingPreferences.getOperatorCode(this))
                        .put("deviceId", TrackingPreferences.getDeviceId(this))
                        .put("timestamp", event.createdAt);
                if (event.hasLocation) {
                    payload.put("latitude", event.latitude)
                            .put("longitude", event.longitude);
                }
                try {
                    client.emit("operation_event", new Object[]{payload}, args -> {
                        boolean accepted = args.length > 0
                                && args[0] instanceof JSONObject
                                && ((JSONObject) args[0]).optBoolean("ok", false);
                        if (!accepted) {
                            return;
                        }
                        if (logisticsStore == null) {
                            operationEventIdsInFlight.remove(event.id);
                            return;
                        }
                        try {
                            logisticsStore.markOperationEventSynced(event.id);
                            operationEventIdsInFlight.remove(event.id);
                            if (socketConnected.get() && socketIo == client) {
                                flushQueuedOperationEvents(client);
                            }
                        } catch (android.database.sqlite.SQLiteException exception) {
                            Log.e(TAG, "Could not mark an acknowledged operation event as synced.", exception);
                        }
                    });
                } catch (RuntimeException exception) {
                    operationEventIdsInFlight.remove(event.id);
                    throw exception;
                }
            }
        } catch (JSONException exception) {
            Log.e(TAG, "Could not prepare queued operation events for synchronization.", exception);
            publishStatus("No se pudieron preparar los eventos locales para sincronizar.");
        } catch (android.database.sqlite.SQLiteException exception) {
            Log.e(TAG, "Could not read the local operation event queue.", exception);
            publishStatus("No se pudo leer la cola local de eventos.");
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not emit queued operation events.", exception);
            publishStatus("No se pudieron sincronizar los eventos locales.");
        }
    }

    private void startLocationUpdates() {
        if (locationManager == null) {
            publishStatus("El proveedor de ubicación no está disponible.");
            return;
        }
        if (locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
        String provider = hasLocationPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                ? LocationManager.GPS_PROVIDER
                : LocationManager.NETWORK_PROVIDER;
        if (!locationManager.isProviderEnabled(provider)) {
            Log.w(TAG, "Location updates not started: provider is disabled (" + provider + ").");
            publishStatus("Activa la ubicación del dispositivo para compartir la ruta.");
            return;
        }

        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                handleLocationUpdate(location);
            }
        };
        try {
            Log.i(
                    TAG,
                    "Requesting location updates from " + provider
                            + " every " + LOCATION_INTERVAL_MS + " ms."
            );
            locationManager.requestLocationUpdates(
                    provider,
                    LOCATION_INTERVAL_MS,
                    LOCATION_DISTANCE_METERS,
                    locationListener,
                    Looper.getMainLooper()
            );
            Location previousLocation = locationManager.getLastKnownLocation(provider);
            if (previousLocation != null) {
                handleLocationUpdate(previousLocation);
            }
        } catch (SecurityException exception) {
            Log.e(TAG, "Location permission changed while tracking.", exception);
            publishStatus("Se revocó el permiso de ubicación.");
            stopTrackingInternal(false);
        }
    }

    private void broadcastLocationUpdate(Location location) {
        Intent locationUpdate = new Intent(ACTION_LOCATION_UPDATE)
                .setPackage(getPackageName())
                .putExtra(EXTRA_LATITUDE, location.getLatitude())
                .putExtra(EXTRA_LONGITUDE, location.getLongitude());
        locationUpdate.putExtra(EXTRA_SPEED_METERS_PER_SECOND, currentSpeedKmh / 3.6f);
        locationUpdate.putExtra(
                EXTRA_ACCURACY_METERS,
                location.hasAccuracy() ? location.getAccuracy() : -1f
        );
        locationUpdate.putExtra(
                EXTRA_LOCATION_TIME_MILLIS,
                location.getTime() > 0 ? location.getTime() : System.currentTimeMillis()
        );
        locationUpdate.putExtra(EXTRA_LOCATION_PROVIDER, location.getProvider());
        sendBroadcast(locationUpdate);
    }

    private void handleLocationUpdate(Location location) {
        lastLocation = location;
        currentSpeedKmh = resolveSpeedKmh(location);
        broadcastLocationUpdate(location);
        evaluateRouteAndStops(location);
        updateNotification(notificationStatus);
        refreshWeatherIfNeeded(location);
    }

    private void evaluateRouteAndStops(Location location) {
        long tripId = TrackingPreferences.getActiveTripStartedAt(this);
        if (tripId <= 0 || logisticsStore == null) {
            return;
        }
        try {
            List<LocalLogisticsStore.Stop> stops = logisticsStore.getStops();
            if (stops.isEmpty()) {
                return;
            }
            LocalLogisticsStore.RouteOrigin origin = logisticsStore.getRouteOrigin(tripId);
            if (origin == null) {
                logisticsStore.setRouteOrigin(
                        tripId,
                        location.getLatitude(),
                        location.getLongitude()
                );
                origin = logisticsStore.getRouteOrigin(tripId);
            }

            for (LocalLogisticsStore.Stop stop : stops) {
                double distance = RouteMonitor.distanceMeters(
                        location.getLatitude(),
                        location.getLongitude(),
                        stop.latitude,
                        stop.longitude
                );
                double exitRadiusMeters = stop.radiusMeters * 1.25d;
                boolean inside = stop.inside
                        ? distance <= exitRadiusMeters
                        : distance <= stop.radiusMeters;
                if (inside == stop.inside) {
                    continue;
                }
                boolean visited = stop.visited || inside;
                logisticsStore.setStopState(stop.id, inside, visited);
                String eventTitle = (inside ? "Llegada a " : "Salida de ") + stop.name;
                String eventDetail = inside
                        ? String.format(Locale.getDefault(), "Dentro de la geocerca · %.0f m", distance)
                        : "Se salió de la geocerca configurada.";
                publishOperationEvent(
                        inside ? "geofence_arrival" : "geofence_departure",
                        eventTitle,
                        eventDetail,
                        location
                );
                if (inside) {
                    logisticsStore.setRouteOrigin(
                            tripId,
                            stop.latitude,
                            stop.longitude
                    );
                    origin = logisticsStore.getRouteOrigin(tripId);
                }
            }

            LocalLogisticsStore.Stop nextStop = null;
            for (LocalLogisticsStore.Stop stop : logisticsStore.getStops()) {
                if (!stop.visited) {
                    nextStop = stop;
                    break;
                }
            }
            if (nextStop == null || origin == null) {
                if (logisticsStore.isRouteDeviationActive(tripId)) {
                    logisticsStore.setRouteDeviationActive(tripId, false);
                }
                return;
            }

            double distanceFromRoute = RouteMonitor.distanceToSegmentMeters(
                    location.getLatitude(),
                    location.getLongitude(),
                    origin.latitude,
                    origin.longitude,
                    nextStop.latitude,
                    nextStop.longitude
            );
            double accuracyAllowance = location.hasAccuracy()
                    ? location.getAccuracy() * 2d
                    : 0d;
            boolean deviation = distanceFromRoute > Math.max(2500d, accuracyAllowance);
            boolean wasDeviating = logisticsStore.isRouteDeviationActive(tripId);
            if (deviation != wasDeviating) {
                logisticsStore.setRouteDeviationActive(tripId, deviation);
                publishOperationEvent(
                        deviation ? "route_deviation" : "route_rejoined",
                        deviation ? "Posible desvío de ruta" : "Ruta retomada",
                        String.format(
                                Locale.getDefault(),
                                "Distancia a la línea directa entre paradas: %.1f km. Estimación local.",
                                distanceFromRoute / 1000d
                        ),
                        location
                );
            }
        } catch (android.database.sqlite.SQLiteException exception) {
            Log.e(TAG, "Could not evaluate locally configured route stops.", exception);
            publishStatus("No se pudieron revisar las paradas y geocercas locales.");
        }
    }

    private void publishOperationEvent(
            String type,
            String title,
            String detail,
            Location location
    ) {
        long createdAt = System.currentTimeMillis();
        long eventId = logisticsStore.addOperationEvent(
                type,
                title,
                detail,
                location.getLatitude(),
                location.getLongitude(),
                createdAt
        );
        Intent event = new Intent(ACTION_OPERATION_EVENT)
                .setPackage(getPackageName())
                .putExtra(EXTRA_EVENT_TYPE, type)
                .putExtra(EXTRA_EVENT_TITLE, title)
                .putExtra(EXTRA_EVENT_DETAIL, detail)
                .putExtra(EXTRA_LATITUDE, location.getLatitude())
                .putExtra(EXTRA_LONGITUDE, location.getLongitude())
                .putExtra("event_id", eventId)
                .putExtra("created_at", createdAt);
        sendBroadcast(event);
        if (socketIo != null && socketConnected.get()) {
            flushQueuedOperationEvents(socketIo);
        }
        if (Build.VERSION.SDK_INT >= 33
                && !hasLocationPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                OPERATION_EVENT_NOTIFICATION_ID,
                openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        manager.notify(
                OPERATION_EVENT_NOTIFICATION_ID,
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setColor(ContextCompat.getColor(this, R.color.zrouter_violet))
                        .setContentTitle(title)
                        .setContentText(detail)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(detail))
                        .setContentIntent(contentIntent)
                        .setAutoCancel(true)
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .build()
        );
    }

    private float resolveSpeedKmh(Location location) {
        Location previous = previousSpeedLocation;
        previousSpeedLocation = new Location(location);

        long nowNanos = SystemClock.elapsedRealtimeNanos();
        long locationTimeNanos = location.getElapsedRealtimeNanos();
        if (locationTimeNanos <= 0
                || nowNanos < locationTimeNanos
                || nowNanos - locationTimeNanos > MAX_LOCATION_AGE_NANOS) {
            return 0f;
        }

        if (previous != null) {
            long elapsedNanos = locationTimeNanos - previous.getElapsedRealtimeNanos();
            if (elapsedNanos > 0 && elapsedNanos <= MAX_SPEED_SAMPLE_AGE_NANOS) {
                float distanceMeters = previous.distanceTo(location);
                if (distanceMeters >= 2f && distanceMeters <= 500f) {
                    totalDistanceMeters += distanceMeters;
                }
            }
        }

        if (location.hasSpeed()) {
            float reportedSpeed = location.getSpeed();
            if (Float.isFinite(reportedSpeed) && reportedSpeed >= 0f && reportedSpeed <= 100f) {
                return reportedSpeed * 3.6f;
            }
        }

        if (previous == null) {
            return 0f;
        }
        long elapsedNanos = locationTimeNanos - previous.getElapsedRealtimeNanos();
        if (elapsedNanos <= 0 || elapsedNanos > MAX_SPEED_SAMPLE_AGE_NANOS) {
            return 0f;
        }

        float distanceMeters = previous.distanceTo(location);
        float previousAccuracy = previous.hasAccuracy() ? previous.getAccuracy() : 0f;
        float currentAccuracy = location.hasAccuracy() ? location.getAccuracy() : 0f;
        float minimumDistanceMeters = Math.max(
                3f,
                (previousAccuracy + currentAccuracy) * 0.5f
        );
        if (distanceMeters < minimumDistanceMeters) {
            return 0f;
        }

        float speedMetersPerSecond = distanceMeters / (elapsedNanos / 1_000_000_000f);
        return Float.isFinite(speedMetersPerSecond) && speedMetersPerSecond <= 100f
                ? speedMetersPerSecond * 3.6f
                : 0f;
    }

    private void initializeTextToSpeech() {
        textToSpeech = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || textToSpeech == null) {
                Log.w(TAG, "Phone text-to-speech is unavailable.");
                return;
            }
            int languageResult = textToSpeech.setLanguage(Locale.forLanguageTag("es-MX"));
            textToSpeechReady = languageResult == TextToSpeech.LANG_AVAILABLE
                    || languageResult == TextToSpeech.LANG_COUNTRY_AVAILABLE
                    || languageResult == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE;
            if (!textToSpeechReady) {
                Log.w(TAG, "A Spanish text-to-speech voice is unavailable.");
                return;
            }
            while (!pendingChatVoiceMessages.isEmpty()) {
                int result = speakText(
                        pendingChatVoiceMessages.removeFirst(),
                        TextToSpeech.QUEUE_ADD,
                        "zrouter_chat_message_" + System.currentTimeMillis()
                );
                if (result != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "Could not speak a queued incoming chat message.");
                }
            }
        });
    }

    private void scheduleVoiceAnnouncement() {
        mainHandler.removeCallbacks(voiceAnnouncementRunnable);
        mainHandler.postDelayed(voiceAnnouncementRunnable, VOICE_ANNOUNCEMENT_INTERVAL_MS);
    }

    private void scheduleTelemetryInterval() {
        mainHandler.removeCallbacks(telemetryIntervalRunnable);
        Log.i(
                TAG,
                "Telemetry send interval: " + TELEMETRY_INTERVAL_MS
                        + " ms; GPS location interval: " + LOCATION_INTERVAL_MS + " ms."
        );
        mainHandler.postDelayed(telemetryIntervalRunnable, TELEMETRY_INTERVAL_MS);
    }

    private void cancelTelemetryInterval() {
        mainHandler.removeCallbacks(telemetryIntervalRunnable);
    }

    private void announceTrackingStatus() {
        if (!textToSpeechReady || textToSpeech == null || stopping) {
            return;
        }
        String spokenWeather = weatherSummary
                .replace("°C", "grados Celsius")
                .replace("·", ",")
                .replace("%", " por ciento");
        String message = String.format(
                Locale.forLanguageTag("es-MX"),
                "Llevas %.1f kilómetros. Velocidad actual %.1f kilómetros por hora. %s.",
                totalDistanceMeters / 1000f,
                currentSpeedKmh,
                spokenWeather
        );
        int result = speakText(
                message,
                TextToSpeech.QUEUE_FLUSH,
                "zrouter_tracking_status"
        );
        if (result != TextToSpeech.SUCCESS) {
            Log.w(TAG, "Could not announce tracking status with phone text-to-speech.");
        }
    }

    private void refreshWeatherIfNeeded(Location location) {
        long now = System.currentTimeMillis();
        if (stopping || now - lastWeatherFetchAt < WEATHER_REFRESH_INTERVAL_MS) {
            return;
        }
        lastWeatherFetchAt = now;
        weatherSummary = "Clima: actualizando";
        updateNotification(notificationStatus);
        weatherExecutor.execute(() -> {
            try {
                WeatherClient.WeatherData weather = WeatherClient.fetch(
                        location.getLatitude(),
                        location.getLongitude()
                );
                String summary = String.format(
                        Locale.getDefault(),
                        "Clima %.0f °C · %s · humedad %d%%",
                        weather.temperatureCelsius,
                        WeatherClient.weatherDescription(weather.weatherCode),
                        weather.humidityPercent
                );
                mainHandler.post(() -> {
                    if (stopping) {
                        return;
                    }
                    ambientTemperatureCelsius = weather.temperatureCelsius;
                    relativeHumidityPercent = weather.humidityPercent;
                    weatherSummary = summary;
                    updateNotification(notificationStatus);
                });
            } catch (IOException | JSONException exception) {
                Log.w(TAG, "Weather data could not be refreshed for the foreground notification.", exception);
                mainHandler.post(() -> {
                    if (stopping) {
                        return;
                    }
                    weatherSummary = "Clima no disponible";
                    updateNotification(notificationStatus);
                });
            }
        });
    }

    private void connectSocketIo() {
        if (stopping) {
            return;
        }

        String configuredEndpoint = TrackingPreferences.getEndpoint(this).trim();
        final String token;
        try {
            token = MobileTelemetryCredentials.getToken(this);
        } catch (GeneralSecurityException | IOException exception) {
            Log.e(TAG, "Could not read the encrypted Django telemetry token.", exception);
            publishStatus("No se pudo leer el vínculo seguro con el servidor Django.");
            return;
        }
        if (token.isEmpty()) {
            Log.d(TAG, "Socket.IO connection not started: no Django device token is saved.");
            publishStatus("Vincula una cuenta Django para enviar telemetría.");
            return;
        }
        if (socketIo != null
                && configuredEndpoint.equals(socketConfiguredEndpoint)
                && token.equals(socketConfiguredToken)) {
            if (socketConnected.get()) {
                flushQueuedOperationEvents(socketIo);
                flushQueuedLocations();
            }
            return;
        }
        if (socketIo != null) {
            closeSocket();
        }

        final URI endpoint;
        try {
            endpoint = SocketEndpoint.parseEndpoint(configuredEndpoint);
        } catch (URISyntaxException | IllegalArgumentException exception) {
            publishStatus("URL del servidor inválida. Corrígela en Perfil.");
            return;
        }
        Log.d(TAG, "Connecting Socket.IO to " + endpoint + " using HTTP polling.");

        Map<String, String> auth = Collections.singletonMap("token", token);
        IO.Options options = IO.Options.builder()
                .setForceNew(true)
                .setTransports(new String[]{Polling.NAME})
                .setUpgrade(false)
                .setPath("/socket.io/")
                .setAuth(auth)
                .setReconnection(true)
                .setReconnectionAttempts(Integer.MAX_VALUE)
                .setReconnectionDelay(2_000L)
                .setReconnectionDelayMax(60_000L)
                .build();
        options.callFactory = new OkHttpClient.Builder()
                .readTimeout(1, TimeUnit.MINUTES)
                .build();
        Log.d(TAG, "Socket.IO polling transports: " + Arrays.toString(options.transports));

        final Socket client;
        try {
            client = IO.socket(endpoint, options);
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not create the Socket.IO client.", exception);
            publishStatus("No se pudo preparar Socket.IO.");
            return;
        }
        socketConfiguredEndpoint = configuredEndpoint;
        socketConfiguredToken = token;
        socketIo = client;
        telemetrySocketManager = new SocketManager(client);

        connectListener = args -> {
            if (stopping || socketIo != client) {
                return;
            }
            operationEventIdsInFlight.clear();
            socketConnected.set(true);
            Log.d(TAG, "Socket.IO connected to Django; flushing telemetry and operation queues.");
            flushQueuedOperationEvents(client);
            flushQueuedLocations();
            publishStatus("Socket.IO conectado · telemetría y operaciones");
            if (pendingPanicAlert) {
                sendPanicAlert();
            }
        };
        disconnectListener = args -> {
            if (socketIo != client) {
                return;
            }
            socketConnected.set(false);
            operationEventIdsInFlight.clear();
            clearTelemetryLocationInFlight();
            Log.d(TAG, "Socket.IO disconnected; telemetry remains queued for reconnect.");
            if (!stopping) {
                publishStatus("Socket.IO desconectado; telemetría en cola y reconexión automática…");
            }
        };
        connectErrorListener = args -> {
            if (stopping || socketIo != client) {
                return;
            }
            socketConnected.set(false);
            operationEventIdsInFlight.clear();
            clearTelemetryLocationInFlight();
            String error = args.length == 0 ? "unknown" : String.valueOf(args[0]);
            Log.d(TAG, "Socket.IO connection error; telemetry remains queued: " + error);
            publishStatus("No se pudo conectar por Socket.IO; reintentando…");
        };
        client.on(Socket.EVENT_CONNECT, connectListener);
        client.on(Socket.EVENT_DISCONNECT, disconnectListener);
        client.on(Socket.EVENT_CONNECT_ERROR, connectErrorListener);
        try {
            client.connect();
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not start the Socket.IO connection.", exception);
            closeSocket();
            publishStatus("No se pudo iniciar Socket.IO.");
        }
    }

    private void sendLocation(Location location) {
        try {
            boolean gpsSpeedIsRecent = hasRecentGpsSpeed(location);
            float telemetrySpeedKmh = gpsSpeedIsRecent ? currentSpeedKmh : 0f;
            long telemetryTimestampMillis = System.currentTimeMillis();
            JSONObject payload = new JSONObject()
                    .put("type", "location")
                    .put("eventId", UUID.randomUUID().toString())
                    .put("operatorId", TrackingPreferences.getOperatorCode(this))
                    .put("deviceId", TrackingPreferences.getDeviceId(this))
                    .put("latitude", location.getLatitude())
                    .put("longitude", location.getLongitude())
                    .put("accuracyMeters", location.hasAccuracy() ? location.getAccuracy() : -1f)
                    .put("speedMetersPerSecond", telemetrySpeedKmh / 3.6f)
                    .put("bearingDegrees", location.getBearing())
                    .put("timestamp", telemetryTimestampMillis);
            if (ambientTemperatureCelsius != null) {
                payload.put("ambientTemperatureC", ambientTemperatureCelsius);
            }
            if (relativeHumidityPercent != null) {
                payload.put("humidityPercent", relativeHumidityPercent);
            }
            Integer phoneBatteryPercent = getPhoneBatteryPercent();
            if (phoneBatteryPercent != null) {
                payload.put("phoneBatteryPercent", phoneBatteryPercent);
            }
            if (logisticsStore == null) {
                throw new IllegalStateException("The local location queue is unavailable.");
            }
            logisticsStore.queueLocation(payload.toString(), payload.getLong("timestamp"));
            Log.d(
                    TAG,
                    "Telemetry GPS speed: " + telemetrySpeedKmh
                            + " km/h (fresh fix=" + gpsSpeedIsRecent + ")."
            );
            Log.d(
                    TAG,
                    "Telemetry sample queued: eventId=" + payload.optString("eventId")
                            + ", timestampMs=" + telemetryTimestampMillis
                            + ", speedMps=" + payload.optDouble("speedMetersPerSecond", 0)
                            + ", fields=latitude,longitude,speedMetersPerSecond"
                            + (payload.has("ambientTemperatureC") ? ",ambientTemperatureC" : "")
                            + (payload.has("humidityPercent") ? ",humidityPercent" : "")
                            + (payload.has("phoneBatteryPercent") ? ",phoneBatteryPercent" : "")
            );
            flushQueuedLocations();
        } catch (JSONException exception) {
            Log.e(TAG, "Could not serialize location update.", exception);
            publishStatus("No se pudo preparar la actualización de ubicación.");
        } catch (android.database.sqlite.SQLiteException exception) {
            Log.e(TAG, "Could not persist an offline location update.", exception);
            publishStatus("No se pudo guardar una ubicación sin conexión.");
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not send location update.", exception);
            publishStatus("No se pudo guardar o sincronizar la ubicación.");
        }
    }

    private boolean hasRecentGpsSpeed(Location location) {
        long locationTimeNanos = location.getElapsedRealtimeNanos();
        long nowNanos = SystemClock.elapsedRealtimeNanos();
        return locationTimeNanos > 0
                && nowNanos >= locationTimeNanos
                && nowNanos - locationTimeNanos <= MAX_SPEED_SAMPLE_AGE_NANOS;
    }

    private Integer getPhoneBatteryPercent() {
        BatteryManager batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        if (batteryManager == null) {
            return null;
        }
        int batteryPercent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return batteryPercent >= 0 && batteryPercent <= 100 ? batteryPercent : null;
    }

    private void flushQueuedLocations() {
        Socket client = socketIo;
        SocketManager manager = telemetrySocketManager;
        if (logisticsStore == null
                || stopping
                || !socketConnected.get()
                || client == null
                || manager == null
                || !manager.isConnected()
                || !telemetryRequestInFlight.compareAndSet(false, true)) {
            return;
        }
        long requestGeneration = -1;
        try {
            List<LocalLogisticsStore.QueuedLocation> queuedLocations =
                    logisticsStore.getQueuedLocations(1);
            if (queuedLocations.isEmpty()) {
                telemetryRequestInFlight.set(false);
                return;
            }
            LocalLogisticsStore.QueuedLocation queuedLocation = queuedLocations.get(0);
            JSONObject payload = new JSONObject(queuedLocation.payload);
            String eventId = payload.optString("eventId", "");
            if (eventId.isEmpty()) {
                throw new JSONException("Queued location has no eventId.");
            }
            telemetryLocationInFlightId = queuedLocation.id;
            telemetryEventIdInFlight = eventId;
            requestGeneration = telemetryRequestGeneration.incrementAndGet();
            Log.d(
                    TAG,
                    "Dispatching queued telemetry through SocketManager: eventId=" + eventId
            );
            if (!manager.sendTelemetry(
                    payload,
                    acknowledgement -> mainHandler.post(
                            () -> handleTelemetryAcknowledgement(
                                    manager,
                                    eventId,
                                    acknowledgement
                            )
                    )
            )) {
                clearTelemetryLocationInFlight();
                publishStatus("Socket.IO no aceptó la ubicación; se reintentará.");
                scheduleTelemetryReconnect();
                return;
            }
            long generation = requestGeneration;
            mainHandler.postDelayed(() -> {
                if (telemetryRequestGeneration.compareAndSet(generation, generation + 1)) {
                    telemetryRequestInFlight.set(false);
                    telemetryLocationInFlightId = -1;
                    telemetryEventIdInFlight = null;
                    if (socketIo == client && socketConnected.get()) {
                        Log.d(TAG, "Socket.IO telemetry ACK timed out; keeping sample queued.");
                        publishStatus("Django no confirmó la ubicación; se reintentará.");
                        scheduleTelemetryReconnect();
                    }
                }
            }, TELEMETRY_ACK_TIMEOUT_MS);
        } catch (JSONException exception) {
            Log.e(TAG, "An offline location payload is invalid and remains queued.", exception);
            telemetryRequestInFlight.set(false);
            publishStatus("Hay una ubicación guardada que no se pudo preparar para sincronizar.");
        } catch (android.database.sqlite.SQLiteException exception) {
            Log.e(TAG, "Could not read or update the offline location queue.", exception);
            telemetryRequestInFlight.set(false);
            publishStatus("No se pudo leer la cola de ubicaciones sin conexión.");
        } catch (RuntimeException exception) {
            if (requestGeneration >= 0
                    && telemetryRequestGeneration.compareAndSet(
                            requestGeneration,
                            requestGeneration + 1
                    )) {
                telemetryRequestInFlight.set(false);
                telemetryLocationInFlightId = -1;
                telemetryEventIdInFlight = null;
            } else if (requestGeneration < 0) {
                telemetryRequestInFlight.set(false);
            }
            Log.e(TAG, "Could not send queued telemetry through Socket.IO.", exception);
            publishStatus("No se pudo enviar la ubicación; permanece guardada en el dispositivo.");
            scheduleTelemetryReconnect();
        }
    }

    private void handleTelemetryAcknowledgement(
            SocketManager source,
            String sentEventId,
            JSONObject acknowledgement
    ) {
        if (telemetrySocketManager != source
                || !sentEventId.equals(telemetryEventIdInFlight)) {
            return;
        }
        if (acknowledgement == null) {
            Log.d(TAG, "Socket.IO returned an invalid telemetry ACK: eventId=" + sentEventId);
            clearTelemetryLocationInFlight();
            scheduleTelemetryReconnect();
            return;
        }

        String acknowledgedEventId = acknowledgement.optString("eventId", "");
        if (!acknowledgedEventId.isEmpty()
                && !sentEventId.equals(acknowledgedEventId)) {
            Log.d(
                    TAG,
                    "Ignoring telemetry ACK for a different event: expected="
                            + sentEventId + ", received=" + acknowledgedEventId
            );
            return;
        }
        long acknowledgedId = telemetryLocationInFlightId;
        clearTelemetryLocationInFlight();
        if (!acknowledgement.optBoolean("ok", false)) {
            String error = acknowledgement.optString(
                    "error",
                    "Django no aceptó la telemetría."
            );
            Log.d(TAG, "Django rejected telemetry event " + sentEventId + ": " + error);
            publishStatus("Django rechazó una ubicación: " + error);
            return;
        }

        try {
            logisticsStore.removeQueuedLocation(acknowledgedId);
        } catch (android.database.sqlite.SQLiteException exception) {
            Log.e(TAG, "Could not remove an acknowledged location from the local queue.", exception);
            publishStatus("Django guardó la ubicación, pero no se pudo limpiar la cola local.");
            scheduleTelemetryReconnect();
            return;
        }
        Log.d(
                TAG,
                "Telemetry delivered and removed from queue: eventId=" + sentEventId
                        + ", gpsDistanceKm="
                        + acknowledgement.optDouble("gpsDistanceKm", 0)
                        + ", duplicate=" + acknowledgement.optBoolean("duplicate", false)
        );
        flushQueuedLocations();
    }

    private void clearTelemetryLocationInFlight() {
        telemetryRequestGeneration.incrementAndGet();
        telemetryRequestInFlight.set(false);
        telemetryLocationInFlightId = -1;
        telemetryEventIdInFlight = null;
    }

    private void scheduleTelemetryReconnect() {
        if (stopping
                || !TrackingPreferences.isTrackingRequested(this)) {
            return;
        }
        mainHandler.removeCallbacks(telemetryReconnectRunnable);
        mainHandler.postDelayed(telemetryReconnectRunnable, TELEMETRY_RECONNECT_DELAY_MS);
    }

    private void startPanicAlertFlow() {
        pendingPanicAlert = true;
        if (!startAsForeground()) {
            pendingPanicAlert = false;
            stopTrackingInternal(false);
            return;
        }
        stopping = false;
        String endpoint = TrackingPreferences.getEndpoint(this).trim();
        if (endpoint.isEmpty()) {
            pendingPanicAlert = false;
            Log.w(TAG, "Silent panic alert was not sent because the endpoint is missing.");
            stopping = true;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }
        try {
            SocketEndpoint.parseEndpoint(endpoint);
        } catch (URISyntaxException | IllegalArgumentException exception) {
            pendingPanicAlert = false;
            Log.w(TAG, "Panic alert cannot use an invalid Socket.IO endpoint.", exception);
            stopping = true;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }
        if (hasLocationPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                || hasLocationPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            startLocationUpdates();
        }
        if (socketIo != null && socketConnected.get()) {
            sendPanicAlert();
        } else {
            connectSocketIo();
        }
    }

    private void sendPanicAlert() {
        Socket client = socketIo;
        if (client == null || !socketConnected.get()) {
            pendingPanicAlert = false;
            Log.w(TAG, "Silent panic alert was not sent because support is disconnected.");
            return;
        }
        try {
            JSONObject payload = new JSONObject()
                    .put("type", "panic")
                    .put("operatorId", TrackingPreferences.getOperatorCode(this))
                    .put("operatorName", TrackingPreferences.getOperatorName(this))
                    .put("deviceId", TrackingPreferences.getDeviceId(this))
                    .put("message", "ALERTA DE PÁNICO · Se requiere soporte inmediato")
                    .put("timestamp", System.currentTimeMillis());
            if (lastLocation != null) {
                payload.put("latitude", lastLocation.getLatitude())
                        .put("longitude", lastLocation.getLongitude())
                        .put("accuracyMeters", lastLocation.getAccuracy());
            }
            client.emit("chat", payload);
            pendingPanicAlert = false;
            Log.i(TAG, "Silent panic alert was sent.");
        } catch (JSONException exception) {
            pendingPanicAlert = false;
            Log.e(TAG, "Could not serialize panic alert.", exception);
        } catch (RuntimeException exception) {
            pendingPanicAlert = false;
            Log.e(TAG, "Could not emit panic alert.", exception);
        }
    }

    private void updateChatDatabasePolling() {
        mainHandler.removeCallbacks(chatDatabasePollRunnable);
        if (!shouldPollTeamChatDatabase()
                || TrackingPreferences.getEndpoint(this).trim().isEmpty()
                || !MobileTelemetryCredentials.hasToken(this)) {
            return;
        }
        mainHandler.post(chatDatabasePollRunnable);
    }

    private boolean shouldPollTeamChatDatabase() {
        return !stopping
                && !TrackingPreferences.isChatScreenVisible(this)
                && (TrackingPreferences.isTrackingRequested(this)
                || TrackingPreferences.isAppHeadEnabled(this)
                || TrackingPreferences.isChatBackgroundEnabled(this));
    }

    private void pollTeamChatDatabase() {
        if (!shouldPollTeamChatDatabase()) {
            return;
        }
        if (!chatDatabasePollInFlight.compareAndSet(false, true)) {
            mainHandler.postDelayed(chatDatabasePollRunnable, CHAT_DATABASE_POLL_INTERVAL_MS);
            return;
        }
        try {
            chatDatabaseExecutor.execute(() -> {
                try {
                    String endpoint = TrackingPreferences.getEndpoint(this).trim();
                    String token = MobileTelemetryCredentials.getToken(this);
                    if (endpoint.isEmpty() || token.isEmpty()) {
                        Log.d(TAG, "Database chat polling skipped: server credentials are not configured.");
                        return;
                    }

                    boolean cursorInitialized =
                            TrackingPreferences.isTeamChatCursorInitialized(this);
                    long afterId = TrackingPreferences.getTeamChatLastMessageId(this);
                    JSONObject response = MobileTeamChatClient.fetchMessages(
                            endpoint,
                            token,
                            afterId
                    );
                    org.json.JSONArray messages = response.optJSONArray("messages");
                    long latestId = Math.max(afterId, response.optLong("latest_id", afterId));
                    if (!cursorInitialized) {
                        TrackingPreferences.setTeamChatLastMessageId(this, latestId);
                        Log.i(TAG, "Initialized the database chat cursor at message " + latestId + ".");
                        return;
                    }
                    if (messages != null) {
                        for (int index = 0; index < messages.length(); index++) {
                            JSONObject item = messages.optJSONObject(index);
                            if (item == null) {
                                continue;
                            }
                            long messageId = item.optLong("id", 0);
                            latestId = Math.max(latestId, messageId);
                            if (messageId <= afterId || item.optBoolean("is_own", false)) {
                                continue;
                            }
                            String text = teamChatMessageText(item);
                            if (text.isEmpty()) {
                                continue;
                            }
                            String sender = item.optString("sender_name", "Equipo").trim();
                            if (sender.isEmpty()) {
                                sender = "Equipo";
                            }
                            String incomingSender = sender;
                            mainHandler.post(() -> handleDatabaseChatMessage(incomingSender, text));
                        }
                    }
                    TrackingPreferences.setTeamChatLastMessageId(this, latestId);
                } catch (IOException | JSONException | URISyntaxException
                         | GeneralSecurityException exception) {
                    Log.w(TAG, "Database chat polling failed; it will retry.", exception);
                } finally {
                    chatDatabasePollInFlight.set(false);
                    mainHandler.postDelayed(
                            chatDatabasePollRunnable,
                            CHAT_DATABASE_POLL_INTERVAL_MS
                    );
                }
            });
        } catch (RuntimeException exception) {
            chatDatabasePollInFlight.set(false);
            Log.e(TAG, "Could not schedule database chat polling.", exception);
        }
    }

    private String teamChatMessageText(JSONObject item) {
        String text = item.optString("text", "").trim();
        org.json.JSONArray attachments = item.optJSONArray("attachments");
        StringBuilder names = new StringBuilder();
        if (attachments != null) {
            for (int index = 0; index < attachments.length(); index++) {
                JSONObject attachment = attachments.optJSONObject(index);
                if (attachment == null) {
                    continue;
                }
                String name = attachment.optString("name", "").trim();
                if (!name.isEmpty()) {
                    if (names.length() > 0) {
                        names.append(", ");
                    }
                    names.append(name);
                }
            }
        }
        if (names.length() > 0) {
            text = text.isEmpty() ? "Adjuntos: " + names : text + "\nAdjuntos: " + names;
        }
        return text;
    }

    private void handleDatabaseChatMessage(String sender, String message) {
        if (stopping || TrackingPreferences.isChatScreenVisible(this)) {
            return;
        }
        int unreadCount = TrackingPreferences.incrementUnreadChatMessages(this);
        if (TrackingPreferences.isAppHeadEnabled(this)) {
            showChatHead();
            updateChatHeadBadge(unreadCount);
        }
        try {
            JSONObject payload = new JSONObject()
                    .put("sender", sender)
                    .put("message", message);
            showIncomingChatNotification(payload);
            announceIncomingChat(payload);
        } catch (JSONException exception) {
            Log.e(TAG, "Could not prepare a database chat notification.", exception);
        }
    }

    private void showIncomingChatNotification(JSONObject payload) {
        String sender = payload.optString("operatorName",
                payload.optString("sender", payload.optString("operatorId", "Nuevo mensaje"))).trim();
        String message = payload.optString("message").trim();
        if (sender.isEmpty()) {
            sender = "Nuevo mensaje";
        }
        if (message.isEmpty()) {
            Log.w(TAG, "Incoming chat notification skipped because the message body is empty.");
            return;
        }

        String notificationSender = sender;
        String notificationMessage = message;
        mainHandler.post(() -> showIncomingChatToast(notificationSender, notificationMessage));

        if (Build.VERSION.SDK_INT >= 33
                && !hasLocationPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            Log.w(TAG, "Incoming chat notification was not shown because notification permission is missing.");
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            Log.e(TAG, "Incoming chat notification was not shown because notification service is unavailable.");
            return;
        }

        int notificationId = chatNotificationIds.getAndIncrement();
        if (notificationId == Integer.MAX_VALUE) {
            chatNotificationIds.compareAndSet(Integer.MIN_VALUE, CHAT_NOTIFICATION_ID_BASE);
        }
        Intent openChat = new Intent(this, MainActivity.class)
                .setAction(MainActivity.ACTION_OPEN_CHAT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                notificationId,
                openChat,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        manager.notify(
                notificationId,
                new NotificationCompat.Builder(this, CHAT_CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setLargeIcon(notificationLogo)
                        .setColor(ContextCompat.getColor(this, R.color.zrouter_violet))
                        .setContentTitle(sender)
                        .setContentText(message)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                        .setContentIntent(contentIntent)
                        .setAutoCancel(true)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .build()
        );
    }

    private void publishStatus(String status) {
        if (pendingPanicAlert) {
            Log.d(TAG, "Silent panic status suppressed: " + status);
            return;
        }
        notificationStatus = status;
        broadcastStatus(status);
        updateNotification(status);
    }

    private void broadcastStatus(String status) {
        Intent intent = new Intent(ACTION_STATUS)
                .setPackage(getPackageName())
                .putExtra(EXTRA_STATUS, status);
        sendBroadcast(intent);
    }

    private void stopTrackingInternal(boolean userInitiated) {
        stopping = true;
        cancelTelemetryInterval();
        mainHandler.removeCallbacks(chatDatabasePollRunnable);
        releaseForegroundWakeLock();
        removeChatHead();
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
            locationListener = null;
        }
        closeSocket();
        if (userInitiated) {
            TrackingPreferences.setTrackingRequested(this, false);
            TrackingPreferences.setAppHeadEnabled(this, false);
        }
        if (TrackingPreferences.isChatBackgroundEnabled(this)) {
            stopping = false;
            if (startAsForegroundForCurrentFeatures()) {
                updateChatDatabasePolling();
                publishStatus("Seguimiento detenido · chat en segundo plano activo.");
                return;
            }
            TrackingPreferences.setChatBackgroundEnabled(this, false);
        }
        broadcastStatus(userInitiated ? "Seguimiento detenido." : "Seguimiento no disponible.");
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void closeSocket() {
        socketConnected.set(false);
        mainHandler.removeCallbacks(telemetryReconnectRunnable);
        clearTelemetryLocationInFlight();
        telemetrySocketManager = null;
        Socket client = socketIo;
        socketIo = null;
        socketConfiguredEndpoint = "";
        socketConfiguredToken = "";
        if (client != null) {
            try {
                client.disconnect();
                client.off();
            } catch (RuntimeException exception) {
                Log.w(TAG, "Could not close the Socket.IO connection cleanly.", exception);
            }
        }
        connectListener = null;
        disconnectListener = null;
        connectErrorListener = null;
        operationEventIdsInFlight.clear();
    }

    private void showChatHead() {
        mainHandler.post(() -> {
            if (stopping || !canDrawOverlays()) {
                return;
            }
            if (chatHeadView != null) {
                return;
            }
            if (windowManager == null) {
                return;
            }

            float density = getResources().getDisplayMetrics().density;
            int size = Math.round(56 * density);
            FrameLayout bubble = new FrameLayout(this);
            int bubbleSize = size + Math.round(8 * density);
            bubble.setClipChildren(false);
            bubble.setClipToPadding(false);
            ImageView head = new ImageView(this);
            head.setImageResource(R.drawable.splash_logo);
            head.setScaleType(ImageView.ScaleType.CENTER_CROP);
            head.setPadding(0, 0, 0, 0);
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(ContextCompat.getColor(this, R.color.zrouter_violet));
            head.setBackground(background);
            head.setElevation(12 * density);
            head.setClipToOutline(true);
            FrameLayout.LayoutParams headLayout = new FrameLayout.LayoutParams(
                    size,
                    size,
                    Gravity.CENTER
            );
            bubble.addView(head, headLayout);

            TextView badge = new TextView(this);
            badge.setGravity(Gravity.CENTER);
            badge.setTextColor(android.graphics.Color.WHITE);
            badge.setTextSize(10);
            badge.setTypeface(null, android.graphics.Typeface.BOLD);
            badge.setMinWidth(Math.round(20 * density));
            badge.setPadding(Math.round(5 * density), 0, Math.round(5 * density), 0);
            GradientDrawable badgeBackground = new GradientDrawable();
            badgeBackground.setShape(GradientDrawable.RECTANGLE);
            badgeBackground.setCornerRadius(Math.round(12 * density));
            badgeBackground.setColor(android.graphics.Color.rgb(220, 53, 69));
            badgeBackground.setStroke(
                    Math.round(1.5f * density),
                    ContextCompat.getColor(this, R.color.zrouter_surface)
            );
            badge.setBackground(badgeBackground);
            FrameLayout.LayoutParams badgeLayout = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Math.round(20 * density),
                    Gravity.TOP | Gravity.END
            );
            bubble.addView(badge, badgeLayout);

            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            chatHeadParams = new WindowManager.LayoutParams(
                    bubbleSize,
                    bubbleSize,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
            );
            chatHeadParams.gravity = Gravity.TOP | Gravity.START;
            chatHeadParams.x = Math.round(16 * density);
            chatHeadParams.y = Math.round(120 * density);

            final float[] touchDownX = new float[1];
            final float[] touchDownY = new float[1];
            final int[] initialX = new int[1];
            final int[] initialY = new int[1];
            final boolean[] dragged = new boolean[1];
            bubble.setOnTouchListener((view, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        touchDownX[0] = event.getRawX();
                        touchDownY[0] = event.getRawY();
                        initialX[0] = chatHeadParams.x;
                        initialY[0] = chatHeadParams.y;
                        dragged[0] = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float deltaX = event.getRawX() - touchDownX[0];
                        float deltaY = event.getRawY() - touchDownY[0];
                        if (Math.abs(deltaX) > 8 || Math.abs(deltaY) > 8) {
                            dragged[0] = true;
                        }
                        chatHeadParams.x = initialX[0] + Math.round(deltaX);
                        chatHeadParams.y = initialY[0] + Math.round(deltaY);
                        windowManager.updateViewLayout(view, chatHeadParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!dragged[0]) {
                            openChatFromHead();
                        }
                        return true;
                    default:
                        return false;
                }
            });

            try {
                windowManager.addView(bubble, chatHeadParams);
                chatHeadView = bubble;
                chatHeadBadge = badge;
                updateChatHeadBadge(TrackingPreferences.getUnreadChatMessages(this));
            } catch (SecurityException | IllegalArgumentException exception) {
                Log.w(TAG, "Chat head overlay could not be displayed.", exception);
            }
        });
    }

    private boolean canDrawOverlays() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || Settings.canDrawOverlays(this);
    }

    private void openChatFromHead() {
        Intent chatIntent = new Intent(this, MainActivity.class)
                .setAction(MainActivity.ACTION_OPEN_CHAT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(chatIntent);
    }

    private void removeChatHead() {
        mainHandler.post(() -> {
            if (chatHeadView == null || windowManager == null) {
                return;
            }
            try {
                windowManager.removeView(chatHeadView);
            } catch (IllegalArgumentException exception) {
                Log.w(TAG, "Chat head was already removed.", exception);
            }
            chatHeadView = null;
            chatHeadBadge = null;
            chatHeadParams = null;
        });
    }

    private void updateChatHeadBadge(int unreadCount) {
        mainHandler.post(() -> {
            if (chatHeadBadge == null) {
                return;
            }
            if (unreadCount <= 0) {
                chatHeadBadge.setVisibility(View.GONE);
                chatHeadBadge.setContentDescription("No hay mensajes sin leer");
                return;
            }
            chatHeadBadge.setText(unreadCount > 99 ? "99+" : String.valueOf(unreadCount));
            chatHeadBadge.setContentDescription(unreadCount + " mensajes sin leer");
            chatHeadBadge.setVisibility(View.VISIBLE);
            if (chatHeadView != null && windowManager != null && chatHeadParams != null) {
                windowManager.updateViewLayout(chatHeadView, chatHeadParams);
            }
        });
    }

    private void showIncomingChatToast(String sender, String message) {
        if (TrackingPreferences.isChatScreenVisible(this)) {
            return;
        }
        if (windowManager == null || !canDrawOverlays()) {
            Toast.makeText(getApplicationContext(), sender + ": " + message, Toast.LENGTH_LONG).show();
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        if (incomingChatToastView == null) {
            LinearLayout container = new LinearLayout(this);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPadding(
                    Math.round(16 * density),
                    Math.round(12 * density),
                    Math.round(16 * density),
                    Math.round(12 * density)
            );
            container.setElevation(12 * density);
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.RECTANGLE);
            background.setCornerRadius(16 * density);
            background.setColor(ContextCompat.getColor(this, R.color.zrouter_surface_alt));
            background.setStroke(
                    Math.round(density),
                    ContextCompat.getColor(this, R.color.zrouter_violet)
            );
            container.setBackground(background);

            incomingChatToastSender = new TextView(this);
            incomingChatToastSender.setTextColor(ContextCompat.getColor(this, R.color.zrouter_cyan));
            incomingChatToastSender.setTextSize(13);
            incomingChatToastSender.setTypeface(null, android.graphics.Typeface.BOLD);
            container.addView(incomingChatToastSender, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            incomingChatToastBody = new TextView(this);
            incomingChatToastBody.setTextColor(android.graphics.Color.WHITE);
            incomingChatToastBody.setTextSize(14);
            incomingChatToastBody.setMaxLines(4);
            incomingChatToastBody.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams bodyLayout = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            bodyLayout.topMargin = Math.round(4 * density);
            container.addView(incomingChatToastBody, bodyLayout);
            incomingChatToastView = container;
        }

        incomingChatToastSender.setText(sender);
        incomingChatToastBody.setText(message);
        WindowManager.LayoutParams toastParams = new WindowManager.LayoutParams(
                getResources().getDisplayMetrics().widthPixels - Math.round(32 * density),
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        toastParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        toastParams.y = Math.round(88 * density);
        try {
            if (incomingChatToastView.getParent() == null) {
                windowManager.addView(incomingChatToastView, toastParams);
            } else {
                windowManager.updateViewLayout(incomingChatToastView, toastParams);
            }
            mainHandler.removeCallbacks(incomingChatToastDismissRunnable);
            mainHandler.postDelayed(incomingChatToastDismissRunnable, CHAT_TOAST_DURATION_MS);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Incoming chat overlay could not be displayed; using a system toast.", exception);
            removeIncomingChatToast();
            Toast.makeText(getApplicationContext(), sender + ": " + message, Toast.LENGTH_LONG).show();
        }
    }

    private void removeIncomingChatToast() {
        mainHandler.removeCallbacks(incomingChatToastDismissRunnable);
        if (incomingChatToastView == null || windowManager == null
                || incomingChatToastView.getParent() == null) {
            return;
        }
        try {
            windowManager.removeView(incomingChatToastView);
        } catch (IllegalArgumentException exception) {
            Log.w(TAG, "Incoming chat overlay was already removed.", exception);
        }
    }

    private void announceIncomingChat(JSONObject payload) {
        int voiceMode = TrackingPreferences.getChatVoiceMode(this);
        String message = voiceMode == TrackingPreferences.CHAT_VOICE_READ_MESSAGE
                ? (payload.optString("operatorName",
                        payload.optString("sender", "Tu organización"))
                        + ". " + payload.optString("message")).trim()
                : "Tienes un nuevo mensaje de tu organización.";
        mainHandler.post(() -> {
            if (stopping) {
                return;
            }
            if (!textToSpeechReady || textToSpeech == null) {
                if (pendingChatVoiceMessages.size() == 10) {
                    pendingChatVoiceMessages.removeFirst();
                }
                pendingChatVoiceMessages.addLast(message);
                Log.i(TAG, "Queued an incoming chat voice message until text-to-speech is ready.");
                return;
            }
            int result = speakText(
                    message,
                    TextToSpeech.QUEUE_ADD,
                    "zrouter_chat_message_" + System.currentTimeMillis()
            );
            if (result != TextToSpeech.SUCCESS) {
                Log.w(TAG, "Could not speak the incoming chat message.");
            }
        });
    }

    private int speakText(String message, int queueMode, String utteranceId) {
        if (!textToSpeechReady || textToSpeech == null) {
            return TextToSpeech.ERROR;
        }
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId);
        params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC);
        return textToSpeech.speak(message, queueMode, params, utteranceId);
    }

    private boolean hasLocationPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void acquireForegroundWakeLock() {
        if (foregroundWakeLock != null && foregroundWakeLock.isHeld()) {
            return;
        }
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        if (powerManager == null) {
            Log.w(TAG, "PowerManager is unavailable; foreground wake lock was not acquired.");
            return;
        }
        try {
            foregroundWakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "ZRouterGPS::ForegroundTracking"
            );
            foregroundWakeLock.setReferenceCounted(false);
            foregroundWakeLock.acquire();
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not acquire the foreground wake lock.", exception);
            foregroundWakeLock = null;
        }
    }

    private void releaseForegroundWakeLock() {
        if (foregroundWakeLock == null) {
            return;
        }
        try {
            if (foregroundWakeLock.isHeld()) {
                foregroundWakeLock.release();
            }
        } catch (RuntimeException exception) {
            Log.w(TAG, "Could not release the foreground wake lock.", exception);
        } finally {
            foregroundWakeLock = null;
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription("Estado visible del seguimiento GPS en primer plano.");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.setShowBadge(true);
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            Log.e(TAG, "Notification channels could not be created because notification service is unavailable.");
            return;
        }
        manager.createNotificationChannel(channel);
        NotificationChannel chatChannel = new NotificationChannel(
                CHAT_CHANNEL_ID,
                "Mensajes de chat",
                NotificationManager.IMPORTANCE_HIGH
        );
        chatChannel.setDescription("Mensajes nuevos recibidos en el chat ZRouter.");
        chatChannel.setShowBadge(true);
        manager.createNotificationChannel(chatChannel);
    }

    private Notification buildNotification(String status) {
        String operatorName = TrackingPreferences.getOperatorName(this).trim();
        if (operatorName.isEmpty()) {
            operatorName = "Operador";
        }
        String operatorCode = TrackingPreferences.getOperatorCode(this).trim();
        String operatorLabel = operatorCode.isEmpty()
                ? operatorName
                : operatorName + " · " + operatorCode;
        String personalizedStatus = status == null || status.trim().isEmpty()
                ? "Seguimiento activo"
                : status.trim();
        String summary = String.format(
                Locale.getDefault(),
                "%s\nVelocidad %.1f km/h\n%s\n%s",
                operatorLabel,
                currentSpeedKmh,
                weatherSummary,
                personalizedStatus
        );
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                0,
                openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setLargeIcon(notificationLogo)
                .setColor(ContextCompat.getColor(this, R.color.zrouter_violet))
                .setContentTitle("ZRouter GPS · " + operatorLabel)
                .setContentText(String.format(
                        Locale.getDefault(),
                        "%s · %.1f km/h",
                        personalizedStatus,
                        currentSpeedKmh
                ))
                .setStyle(new NotificationCompat.BigTextStyle()
                        .setBigContentTitle("Seguimiento GPS")
                        .bigText(summary)
                        .setSummaryText("ZRouter · " + operatorLabel))
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build();
    }

    private void updateNotification(String status) {
        if (Build.VERSION.SDK_INT >= 33
                && !hasLocationPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(status));
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        appVisible = false;
        TrackingPreferences.setAppVisible(this, false);
        TrackingPreferences.setChatScreenVisible(this, false);
        boolean trackingRequested = TrackingPreferences.isTrackingRequested(this);
        boolean appHeadEnabled = TrackingPreferences.isAppHeadEnabled(this);
        boolean chatBackgroundEnabled = TrackingPreferences.isChatBackgroundEnabled(this);
        if (trackingRequested || appHeadEnabled || chatBackgroundEnabled) {
            Log.i(TAG, "App task removed; restoring enabled foreground features.");
            acquireForegroundWakeLock();
            if (!startAsForegroundForCurrentFeatures()) {
                Log.e(TAG, "Could not restore the foreground service after task removal.");
                return;
            }
            if (trackingRequested) {
                try {
                    startTracking(this);
                } catch (RuntimeException exception) {
                    Log.e(TAG, "Could not restart tracking after task removal.", exception);
                }
            }
            if (appHeadEnabled && !appVisible) {
                showChatHead();
            }
            if (trackingRequested) {
                connectSocketIo();
            }
            updateChatDatabasePolling();
        }
    }

    @Override
    public void onTimeout(int startId, int foregroundServiceType) {
        Log.w(TAG, "Android ended the chat data-sync foreground service after its allowed duration.");
        mainHandler.removeCallbacks(chatDatabasePollRunnable);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(startId);
    }

    @Override
    public void onDestroy() {
        cancelTelemetryInterval();
        stopping = true;
        releaseForegroundWakeLock();
        removeChatHead();
        removeIncomingChatToast();
        incomingChatToastView = null;
        incomingChatToastSender = null;
        incomingChatToastBody = null;
        mainHandler.removeCallbacks(voiceAnnouncementRunnable);
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
            textToSpeech = null;
        }
        weatherExecutor.shutdownNow();
        mainHandler.removeCallbacks(chatDatabasePollRunnable);
        chatDatabaseExecutor.shutdownNow();
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
        closeSocket();
        if (logisticsStore != null) {
            logisticsStore.close();
            logisticsStore = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
