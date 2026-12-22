package com.zrouter.gps.ui;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.ActivityManager;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.PopupMenu;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import org.json.JSONException;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.TilesOverlay;

import com.zrouter.gps.R;
import com.zrouter.gps.admin.MdmPolicyManager;
import com.zrouter.gps.admin.ZRouterAccessibilityService;
import com.zrouter.gps.data.LocalLogisticsStore;
import com.zrouter.gps.data.MobileTelemetryCredentials;
import com.zrouter.gps.data.TrackingPreferences;
import com.zrouter.gps.network.ApiService;
import com.zrouter.gps.network.LoginRequest;
import com.zrouter.gps.network.LoginResponse;
import com.zrouter.gps.network.MobileTeamChatClient;
import com.zrouter.gps.network.RadarClient;
import com.zrouter.gps.network.RetrofitClient;
import com.zrouter.gps.network.SocketEndpoint;
import com.zrouter.gps.network.WeatherClient;
import com.zrouter.gps.network.ZRouterReport;
import com.zrouter.gps.network.ZRouterReportRequest;
import com.zrouter.gps.network.ZRouterReportsResponse;
import com.zrouter.gps.receiver.TripReminderReceiver;
import com.zrouter.gps.tracking.InertialSpeedEstimator;
import com.zrouter.gps.tracking.RouteMonitor;
import com.zrouter.gps.tracking.TrackingForegroundService;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Calendar;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Date;
import java.util.UUID;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.security.GeneralSecurityException;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    public static final String ACTION_OPEN_CHAT = "com.zrouter.gps.action.OPEN_CHAT";
    private static final int SCREEN_ACCESS = 0;
    private static final int SCREEN_OPERATOR_AUTH = 11;
    private static final int SCREEN_HOME = 1;
    private static final int SCREEN_MAP = 2;
    private static final int SCREEN_OPERATIONS = 3;
    private static final int SCREEN_CHAT = 4;
    private static final int SCREEN_PROFILE = 5;
    private static final int SCREEN_PERMISSIONS = 6;
    private static final int SCREEN_SUPPORT = 7;
    private static final int SCREEN_REPORTS = 8;
    private static final int SCREEN_TRIP_DETAILS = 9;
    private static final int SCREEN_UNIT_DETAILS = 10;
    private static final int SCREEN_CHECKLIST = 12;
    private static final int SCREEN_TRIP_HISTORY = 13;

    private static final class TripHistoryEntry {
        final LocalLogisticsStore.OperationEvent started;
        final LocalLogisticsStore.OperationEvent finished;

        TripHistoryEntry(
                LocalLogisticsStore.OperationEvent started,
                LocalLogisticsStore.OperationEvent finished
        ) {
            this.started = started;
            this.finished = finished;
        }

        long timestamp() {
            return started != null ? started.createdAt : finished.createdAt;
        }
    }

    private static final int MENU_HOME = R.id.navigation_home;
    private static final int MENU_MAP = R.id.navigation_map;
    private static final int MENU_OPERATIONS = R.id.navigation_operations;
    private static final int MENU_PROFILE = R.id.navigation_profile;

    private static final String[] ROUTE_NAMES = {"CDMX", "QRO", "SLP", "MTY"};
    private static final float MOVEMENT_THRESHOLD_METERS_PER_SECOND_SQUARED = 0.25f;
    private static final long MOVEMENT_RECENT_DURATION_MS = 1800;
    private static final double[][] ROUTE_COORDINATES = {
            {19.4326, -99.1332},
            {20.5888, -100.3899},
            {22.1565, -100.9855},
            {25.6866, -100.3161}
    };

    private final List<ChatMessage> chatMessages = new ArrayList<>();
    private final List<PendingChatAttachment> pendingChatAttachments = new ArrayList<>();
    private final ExecutorService chatExecutor = Executors.newSingleThreadExecutor();
    private final Runnable chatSyncRunnable = new Runnable() {
        @Override
        public void run() {
            if (!activityResumed || currentScreen != SCREEN_CHAT) {
                return;
            }
            synchronizeTeamChat();
            mainHandler.postDelayed(this, 5_000L);
        }
    };
    private LinearLayout chatMessageBody;
    private ScrollView chatMessageScroll;
    private TextView chatStatusValue;
    private View chatStatusDot;
    private GradientDrawable chatStatusDotBackground;
    private TextInputLayout chatMessageInput;
    private MaterialButton chatSendButton;
    private long chatLastMessageId;
    private boolean chatSyncInProgress;
    private boolean chatSendInProgress;
    private String chatRetryEventId;
    private String chatRetrySignature;
    private TextToSpeech chatTextToSpeech;
    private boolean chatTextToSpeechReady;
    private final ArrayDeque<String> pendingChatVoiceMessages = new ArrayDeque<>();
    private FrameLayout screenContainer;
    private com.google.android.material.floatingactionbutton.FloatingActionButton chatFab;
    private MaterialToolbar toolbar;
    private LinearLayout bottomNavigation;
    private LinearLayout bottomNavigationItems;
    private FrameLayout bottomNavigationHandle;
    private ImageView bottomNavigationToggleIcon;
    private boolean bottomNavigationCollapsed;
    private DrawerLayout drawerLayout;
    private NavigationView navigationDrawer;
    private ActivityResultLauncher<String[]> permissionLauncher;
    private ActivityResultLauncher<String> weatherLocationPermissionLauncher;
    private ActivityResultLauncher<String> mapLocationPermissionLauncher;
    private ActivityResultLauncher<String> tripNotificationPermissionLauncher;
    private ActivityResultLauncher<String> serviceNotificationPermissionLauncher;
    private ActivityResultLauncher<Void> cameraPreviewLauncher;
    private ActivityResultLauncher<String> photoPickerLauncher;
    private ActivityResultLauncher<String> operatorPhotoPickerLauncher;
    private ActivityResultLauncher<String[]> filePickerLauncher;
    private SoundPool buttonSoundPool;
    private int buttonSoundId = -1;
    private boolean buttonSoundReady;
    private SensorManager sensorManager;
    private Sensor movementSensor;
    private MapView mapView;
    private Marker liveLocationMarker;
    private MapTileProviderBasic radarTileProvider;
    private TilesOverlay radarTilesOverlay;
    private TextView mapStatusValue;
    private Chronometer tripChronometer;
    private TextView tripSelectedTimeValue;
    private TextView tripScheduleStatusValue;
    private TextView permissionSummaryValue;
    private TextView overlayStatusValue;
    private TextView mdmStatusValue;
    private View panicCardView;
    private boolean panicButtonHidden;
    private int panicTapCount;
    private long panicTapWindowStartedAt;
    private Calendar selectedTripDateTime = Calendar.getInstance();
    private boolean tripDateTimeTouched;
    private TextInputLayout tripFuelField;
    private TextInputLayout tripLoadDetailField;
    private TextInputLayout tripIncidentField;
    private TextInputLayout unitNumberField;
    private TextInputLayout unitPlateField;
    private TextInputLayout unitTypeField;
    private TextInputLayout tripCompanionsField;
    private LinearLayout custodianListContainer;
    private String selectedTripMode = "Carga";
    private final java.util.Set<String> selectedTripModes = new java.util.LinkedHashSet<>();
    private boolean startTripAfterTracking;
    private long pendingTripReminderAt;
    private boolean radarLoading;
    private TextView speedMetricValue;
    private TextView movementStatusValue;
    private TextView homeLocationAccuracyValue;
    private TextView homeLocationUpdatedValue;
    private TextView homeConnectionStatusValue;
    private TextView homeConnectionDetailValue;
    private View homeConnectionStatusDot;
    private GradientDrawable homeConnectionStatusDotBackground;
    private float lastLocationAccuracyMeters = -1f;
    private long lastLocationTimeMillis;
    private String lastLocationProvider = "";
    private double lastLocationLatitude = Double.NaN;
    private double lastLocationLongitude = Double.NaN;
    private float lastLocationSpeedKmh;
    private TextView operationRouteSummary;
    private TextView operationQueueSummary;
    private LinearLayout operationStopsContainer;
    private TextView homeRouteSummary;
    private TextView homeQueueSummary;
    private ImageView weatherCurrentIcon;
    private TextView weatherTemperatureValue;
    private TextView weatherConditionValue;
    private TextView weatherHumidityValue;
    private LinearLayout weatherForecastContainer;
    private TextView weatherStatusValue;
    private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final InertialSpeedEstimator speedEstimator = new InertialSpeedEstimator();
    private LocalLogisticsStore logisticsStore;
    private final float[] gravityValues = new float[3];
    private boolean gravityInitialized;
    private boolean activityResumed;
    private boolean movementSensorRegistered;
    private float filteredMovementAcceleration;
    private long lastMovementTimestamp;
    private int currentScreen = SCREEN_HOME;
    private String trackingStatus = "Seguimiento detenido.";
    private boolean pendingBackgroundPermissionStart;
    private Runnable pendingMapLocationAction;
    private boolean receiverRegistered;

    private final BroadcastReceiver trackingReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (TrackingForegroundService.ACTION_STATUS.equals(action)) {
                trackingStatus = intent.getStringExtra(TrackingForegroundService.EXTRA_STATUS);
                if (trackingStatus == null) {
                    trackingStatus = "Estado desconocido.";
                }

                if (currentScreen == SCREEN_HOME
                        || currentScreen == SCREEN_PROFILE
                        || currentScreen == SCREEN_PERMISSIONS
                        || currentScreen == SCREEN_OPERATIONS
                        || currentScreen == SCREEN_REPORTS) {
                    showScreen(currentScreen);
                }
                return;
            }
            if (TrackingForegroundService.ACTION_OPERATION_EVENT.equals(action)) {
                if (currentScreen == SCREEN_OPERATIONS || currentScreen == SCREEN_REPORTS) {
                    showScreen(currentScreen);
                }
                String eventTitle = intent.getStringExtra(
                        TrackingForegroundService.EXTRA_EVENT_TITLE
                );
                if (eventTitle != null && !eventTitle.isEmpty()) {
                    Snackbar.make(screenContainer, eventTitle, Snackbar.LENGTH_LONG)
                            .setAction("Ver paradas", view -> showScreen(SCREEN_OPERATIONS))
                            .show();
                }
                return;
            }
            if (TrackingForegroundService.ACTION_LOCATION_UPDATE.equals(action)) {
                lastLocationLatitude = intent.getDoubleExtra(
                        TrackingForegroundService.EXTRA_LATITUDE,
                        Double.NaN
                );
                lastLocationLongitude = intent.getDoubleExtra(
                        TrackingForegroundService.EXTRA_LONGITUDE,
                        Double.NaN
                );
                lastLocationSpeedKmh = intent.getFloatExtra(
                        TrackingForegroundService.EXTRA_SPEED_METERS_PER_SECOND,
                        0f
                ) * 3.6f;
                lastLocationAccuracyMeters = intent.getFloatExtra(
                        TrackingForegroundService.EXTRA_ACCURACY_METERS,
                        -1f
                );
                lastLocationTimeMillis = intent.getLongExtra(
                        TrackingForegroundService.EXTRA_LOCATION_TIME_MILLIS,
                        0L
                );
                String locationProvider = intent.getStringExtra(
                        TrackingForegroundService.EXTRA_LOCATION_PROVIDER
                );
                lastLocationProvider = locationProvider == null ? "" : locationProvider;
                updateHomeConnectionCard();
                updateOperationsRouteSummary();
                updateLiveLocation(
                        lastLocationLatitude,
                        lastLocationLongitude
                );
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());
        setContentView(R.layout.activity_main);
        logisticsStore = new LocalLogisticsStore(this);
        initializeChatTextToSpeech();
        initializeButtonSoundEffect();
        panicButtonHidden = TrackingPreferences.isPanicButtonHidden(this);

        toolbar = findViewById(R.id.toolbar);
        screenContainer = findViewById(R.id.screen_container);
        chatFab = findViewById(R.id.chat_fab);
        applyPressAnimation(chatFab);
        chatFab.setOnClickListener(view -> showScreen(SCREEN_CHAT));
        bottomNavigation = findViewById(R.id.bottom_navigation);
        bottomNavigationItems = findViewById(R.id.bottom_navigation_items);
        bottomNavigationHandle = findViewById(R.id.bottom_navigation_handle);
        bottomNavigationToggleIcon = findViewById(R.id.bottom_navigation_toggle_icon);
        drawerLayout = findViewById(R.id.drawer_layout);
        navigationDrawer = findViewById(R.id.navigation_drawer);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            movementSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            if (movementSensor == null) {
                movementSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            }
        }
        toolbar.setTitle("Zrouter");
        toolbar.setSubtitle("Control GPS");
        toolbar.setNavigationOnClickListener(view -> drawerLayout.openDrawer(GravityCompat.START));
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                showTrackingNotifications();
                return true;
            }
            if (item.getItemId() == R.id.action_reload) {
                reloadApplication();
                return true;
            }
            return false;
        });
        View notificationAction = toolbar.getMenu()
                .findItem(R.id.action_notifications)
                .getActionView();
        if (notificationAction != null) {
            applyPressAnimation(notificationAction);
            notificationAction.setOnClickListener(view -> showTrackingNotifications());
        }
        View reloadAction = toolbar.getMenu()
                .findItem(R.id.action_reload)
                .getActionView();
        if (reloadAction != null) {
            applyPressAnimation(reloadAction);
            reloadAction.setOnClickListener(view -> reloadApplication());
        }
        navigationDrawer.setNavigationItemSelectedListener(item -> {
            int screen = drawerScreen(item.getItemId());
            if (screen == -1) {
                return false;
            }
            showScreen(screen);
            drawerLayout.closeDrawer(GravityCompat.START);
            return true;
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
        setupNavigation();
        setupPermissionLauncher();
        setupWeatherLocationPermissionLauncher();
        setupMapLocationPermissionLauncher();
        setupTripNotificationPermissionLauncher();
        setupServiceNotificationPermissionLauncher();
        setupOperatorPhotoPickerLauncher();
        setupChatAttachmentLaunchers();
        setupInitialScreen();
        handleOpenChatIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenChatIntent(intent);
    }

    private void handleOpenChatIntent(Intent intent) {
        if (intent != null && ACTION_OPEN_CHAT.equals(intent.getAction())) {
            showScreen(SCREEN_CHAT);
        }
    }

    private void initializeButtonSoundEffect() {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        buttonSoundPool = new SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(attributes)
                .build();
        buttonSoundPool.setOnLoadCompleteListener((pool, sampleId, status) ->
                buttonSoundReady = status == 0 && sampleId == buttonSoundId
        );
        buttonSoundId = buttonSoundPool.load(this, R.raw.yahoo_classic, 1);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            handleHiddenPanicTap();
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                && buttonSoundReady
                && TrackingPreferences.isButtonSoundEnabled(this)
                && findClickableView(getWindow().getDecorView(), event.getRawX(), event.getRawY()) != null) {
            buttonSoundPool.play(buttonSoundId, 1f, 1f, 1, 0, 1f);
        }
        return super.dispatchTouchEvent(event);
    }

    private View findClickableView(View view, float screenX, float screenY) {
        if (!view.isShown() || !view.isEnabled()) {
            return null;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        float localX = screenX - location[0];
        float localY = screenY - location[1];
        if (localX < 0 || localY < 0
                || localX > view.getWidth() || localY > view.getHeight()) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = findClickableView(group.getChildAt(i), screenX, screenY);
                if (child != null) {
                    return child;
                }
            }
        }
        return view.isClickable() ? view : null;
    }

    private void setupNavigation() {
        bottomNavigationToggleIcon.setRotation(180f);
        bottomNavigationHandle.setContentDescription("Plegar navegación inferior");
        applyPressAnimation(bottomNavigationHandle);
        bottomNavigationHandle.setOnClickListener(view ->
                setBottomNavigationCollapsed(!bottomNavigationCollapsed));
        setNavigationClickListener(MENU_HOME, SCREEN_HOME);
        setNavigationClickListener(MENU_MAP, SCREEN_MAP);
        setNavigationClickListener(MENU_OPERATIONS, SCREEN_OPERATIONS);
        setNavigationClickListener(MENU_PROFILE, SCREEN_PROFILE);
        updateNavigationSelection(MENU_HOME);
    }

    private void setBottomNavigationCollapsed(boolean collapsed) {
        if (bottomNavigationCollapsed == collapsed) {
            return;
        }
        bottomNavigationCollapsed = collapsed;
        animateVisibility(bottomNavigationItems, !collapsed);
        bottomNavigationToggleIcon.animate()
                .rotation(collapsed ? 0f : 180f)
                .setDuration(180L)
                .start();
        bottomNavigationHandle.setContentDescription(
                collapsed ? "Expandir navegación inferior" : "Plegar navegación inferior"
        );
    }

    private void setNavigationClickListener(int itemId, int screen) {
        View navigationItem = bottomNavigation.findViewById(itemId);
        applyPressAnimation(navigationItem);
        navigationItem.setOnClickListener(view -> showScreen(screen));
    }

    private void updateNavigationSelection(int selectedItemId) {
        setNavigationItemState(
                MENU_HOME,
                R.id.navigation_home_icon,
                R.id.navigation_home_label,
                selectedItemId
        );
        setNavigationItemState(
                MENU_MAP,
                R.id.navigation_map_icon,
                R.id.navigation_map_label,
                selectedItemId
        );
        setNavigationItemState(
                MENU_OPERATIONS,
                R.id.navigation_operations_icon,
                R.id.navigation_operations_label,
                selectedItemId
        );
        setNavigationItemState(
                MENU_PROFILE,
                R.id.navigation_profile_icon,
                R.id.navigation_profile_label,
                selectedItemId
        );
    }

    private void setNavigationItemState(int itemId, int iconId, int labelId, int selectedItemId) {
        boolean selected = itemId == selectedItemId;
        bottomNavigation.findViewById(itemId).setSelected(selected);
        ImageView icon = findViewById(iconId);
        icon.setAlpha(selected ? 1f : 0.82f);
        TextView label = findViewById(labelId);
        label.setTextColor(ContextCompat.getColor(
                this,
                selected ? R.color.zrouter_cyan : R.color.zrouter_muted
        ));
    }

    private void setupPermissionLauncher() {
        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                permissions -> {
                    boolean locationGranted =
                            hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                                    || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
                    boolean notificationGranted = Build.VERSION.SDK_INT < 33
                            || hasPermission(Manifest.permission.POST_NOTIFICATIONS);
                    if (locationGranted && notificationGranted) {
                        continueTrackingPermissionFlow();
                    } else {
                        startTripAfterTracking = false;
                        Snackbar.make(
                                screenContainer,
                                "Se necesitan ubicación y notificaciones para el seguimiento visible.",
                                Snackbar.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void setupMapLocationPermissionLauncher() {
        mapLocationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        Runnable action = pendingMapLocationAction;
                        pendingMapLocationAction = null;
                        if (action != null) {
                            action.run();
                        } else {
                            requestMapCurrentLocation();
                        }
                    } else if (mapStatusValue != null) {
                        pendingMapLocationAction = null;
                        mapStatusValue.setText("Permiso de ubicación denegado.");
                    }
                }
        );
    }

    private void setupTripNotificationPermissionLauncher() {
        tripNotificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    long reminderAt = pendingTripReminderAt;
                    pendingTripReminderAt = 0;
                    if (granted && reminderAt > System.currentTimeMillis()) {
                        scheduleTripReminder(reminderAt);
                    } else if (!granted) {
                        Snackbar.make(screenContainer,
                                "Activa las notificaciones para recibir el recordatorio del viaje.",
                                Snackbar.LENGTH_LONG).show();
                    }
                }
        );
    }

    private void setupServiceNotificationPermissionLauncher() {
        serviceNotificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    refreshPermissionSummary();
                    if (granted
                            && TrackingPreferences.isTrackingRequested(this)
                            && (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                            || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION))) {
                        TrackingForegroundService.startTracking(this);
                    }
                    Snackbar.make(
                            screenContainer,
                            granted
                                    ? "Notificaciones habilitadas para el servicio."
                                    : "Android no concedió permiso para mostrar notificaciones.",
                            Snackbar.LENGTH_LONG
                    ).show();
                }
        );
    }

    private void setupInitialScreen() {
        trackingStatus = TrackingPreferences.isTrackingRequested(this)
                ? "Seguimiento configurado; esperando conexión."
                : "Seguimiento detenido.";
        if (!MobileTelemetryCredentials.hasToken(this)) {
            showScreen(SCREEN_OPERATOR_AUTH);
        } else if (!TrackingPreferences.isOperatorOnboardingComplete(this)) {
            showScreen(SCREEN_ACCESS);
        } else {
            showScreen(SCREEN_HOME);
            if (TrackingPreferences.isTrackingRequested(this)) {
                requestTrackingStart();
            }
        }
    }

    private void showScreen(int screen) {
        releaseMapView();
        currentScreen = screen;
        TrackingForegroundService.setChatScreenVisible(this, screen == SCREEN_CHAT);
        if (screen == SCREEN_CHAT) {
            TrackingForegroundService.startChatBackgroundPolling(this);
            TrackingPreferences.clearUnreadChatMessages(this);
        }
        if (screen != SCREEN_CHAT) {
            mainHandler.removeCallbacks(chatSyncRunnable);
            chatMessageBody = null;
            chatMessageScroll = null;
            chatStatusValue = null;
            chatStatusDot = null;
            chatStatusDotBackground = null;
            chatMessageInput = null;
            chatSendButton = null;
        }
        if (screen != SCREEN_HOME) {
            homeRouteSummary = null;
            homeQueueSummary = null;
        }
        if (screen != SCREEN_OPERATIONS) {
            operationRouteSummary = null;
            operationQueueSummary = null;
            operationStopsContainer = null;
        }
        if (screen != SCREEN_HOME) {
            speedMetricValue = null;
            movementStatusValue = null;
            homeLocationAccuracyValue = null;
            homeLocationUpdatedValue = null;
            homeConnectionStatusValue = null;
            homeConnectionDetailValue = null;
            homeConnectionStatusDot = null;
            homeConnectionStatusDotBackground = null;
            weatherCurrentIcon = null;
            weatherTemperatureValue = null;
            weatherConditionValue = null;
            weatherHumidityValue = null;
            weatherForecastContainer = null;
            weatherStatusValue = null;
            tripChronometer = null;
            tripSelectedTimeValue = null;
            tripScheduleStatusValue = null;
        }
        if (screen != SCREEN_PERMISSIONS) {
            permissionSummaryValue = null;
        }
        if (screen != SCREEN_PROFILE) {
            overlayStatusValue = null;
            mdmStatusValue = null;
        }
        if (screen != SCREEN_MAP) {
            mapStatusValue = null;
        }
        if (screen != SCREEN_TRIP_DETAILS) {
            tripFuelField = null;
            tripLoadDetailField = null;
            tripIncidentField = null;
        }
        if (screen != SCREEN_UNIT_DETAILS) {
            unitNumberField = null;
            unitPlateField = null;
            unitTypeField = null;
            tripCompanionsField = null;
            custodianListContainer = null;
        }
        screenContainer.removeAllViews();
        boolean onboarding = screen == SCREEN_ACCESS || screen == SCREEN_OPERATOR_AUTH;
        toolbar.setVisibility(View.VISIBLE);
        toolbar.setNavigationIcon(onboarding ? null : ContextCompat.getDrawable(this, R.drawable.ic_toolbar_menu));
        toolbar.getMenu().findItem(R.id.action_notifications).setVisible(!onboarding);
        toolbar.getMenu().findItem(R.id.action_reload).setVisible(!onboarding);
        drawerLayout.setDrawerLockMode(onboarding
                ? DrawerLayout.LOCK_MODE_LOCKED_CLOSED
                : DrawerLayout.LOCK_MODE_UNLOCKED);
        updateMovementSensorRegistration();
        bottomNavigation.setVisibility(onboarding ? View.GONE : View.VISIBLE);
        animateFabVisibility(!onboarding && screen != SCREEN_CHAT);
        if (!onboarding) {
            int selectedItem = screen == SCREEN_MAP ? MENU_MAP
                    : screen == SCREEN_OPERATIONS ? MENU_OPERATIONS
                    : screen == SCREEN_PROFILE ? MENU_PROFILE
                    : MENU_HOME;
            updateNavigationSelection(selectedItem);
            navigationDrawer.setCheckedItem(drawerMenuItem(screen));
        }

        View content;
        if (screen == SCREEN_OPERATOR_AUTH) {
            toolbar.setSubtitle("Acceso de operador");
            content = buildOperatorAuthScreen();
        } else if (screen == SCREEN_ACCESS) {
            toolbar.setSubtitle("Configura tu perfil local");
            content = buildAccessScreen();
        } else if (screen == SCREEN_MAP) {
            toolbar.setSubtitle("Mapa de ruta");
            content = buildMapScreen();
        } else if (screen == SCREEN_OPERATIONS) {
            toolbar.setSubtitle("Viajes y recorridos");
            content = buildOperationsScreen();
        } else if (screen == SCREEN_CHAT) {
            toolbar.setSubtitle("Chat de equipo · Django");
            content = buildChatScreen();
        } else if (screen == SCREEN_PROFILE) {
            toolbar.setSubtitle("Perfil y servicios");
            content = buildProfileScreen();
        } else if (screen == SCREEN_PERMISSIONS) {
            toolbar.setSubtitle("Permisos del servicio");
            content = buildPermissionsScreen();
        } else if (screen == SCREEN_SUPPORT) {
            toolbar.setSubtitle("Soporte técnico");
            content = buildSupportScreen();
        } else if (screen == SCREEN_REPORTS) {
            toolbar.setSubtitle("Reportes y bitácoras");
            content = buildReportsScreen();
        } else if (screen == SCREEN_TRIP_HISTORY) {
            toolbar.setSubtitle("Historial local de viajes");
            content = buildTripHistoryScreen();
        } else if (screen == SCREEN_TRIP_DETAILS) {
            toolbar.setSubtitle("Datos del viaje");
            content = buildTripDetailsScreen();
        } else if (screen == SCREEN_UNIT_DETAILS) {
            toolbar.setSubtitle("Unidad y acompañantes");
            content = buildUnitDetailsScreen();
        } else if (screen == SCREEN_CHECKLIST) {
            toolbar.setSubtitle("Checklist de viaje");
            content = buildTripChecklistScreen();
        } else {
            toolbar.setSubtitle("Control GPS");
            content = buildHomeScreen();
        }
        screenContainer.addView(content);
        animateScreenContent(content);
        chatFab.bringToFront();
        if (screen == SCREEN_CHAT && activityResumed
                && !mainHandler.hasCallbacks(chatSyncRunnable)) {
            mainHandler.post(chatSyncRunnable);
        }
    }

    private void animateScreenContent(View content) {
        content.setAlpha(0f);
        content.setTranslationY(dp(12));
        content.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(280L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void applyPressAnimation(View view) {
        view.setOnTouchListener((touchedView, event) -> {
            touchedView.animate().cancel();
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchedView.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(90L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                touchedView.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(new OvershootInterpolator(1.4f))
                        .start();
            }
            return false;
        });
    }

    private void animateVisibility(View view, boolean show) {
        view.animate().cancel();
        if (show) {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(0f);
            view.setTranslationY(-dp(6));
            view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            return;
        }
        view.animate()
                .alpha(0f)
                .translationY(-dp(6))
                .setDuration(170L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> view.setVisibility(View.GONE))
                .start();
    }

    private void animateFabVisibility(boolean show) {
        chatFab.animate().cancel();
        if (show) {
            chatFab.setVisibility(View.VISIBLE);
            chatFab.setAlpha(0f);
            chatFab.setScaleX(0.75f);
            chatFab.setScaleY(0.75f);
            chatFab.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(240L)
                    .setInterpolator(new OvershootInterpolator(1.25f))
                    .start();
            return;
        }
        chatFab.animate()
                .alpha(0f)
                .scaleX(0.75f)
                .scaleY(0.75f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> chatFab.setVisibility(View.GONE))
                .start();
    }

    private int drawerScreen(int itemId) {
        if (itemId == R.id.drawer_home) {
            return SCREEN_HOME;
        }
        if (itemId == R.id.drawer_map) {
            return SCREEN_MAP;
        }
        if (itemId == R.id.drawer_operations) {
            return SCREEN_OPERATIONS;
        }
        if (itemId == R.id.drawer_chat) {
            return SCREEN_CHAT;
        }
        if (itemId == R.id.drawer_profile) {
            return SCREEN_PROFILE;
        }
        if (itemId == R.id.drawer_permissions) {
            return SCREEN_PERMISSIONS;
        }
        if (itemId == R.id.drawer_support) {
            return SCREEN_SUPPORT;
        }
        if (itemId == R.id.drawer_reports) {
            return SCREEN_REPORTS;
        }
        return -1;
    }

    private int drawerMenuItem(int screen) {
        if (screen == SCREEN_MAP) {
            return R.id.drawer_map;
        }
        if (screen == SCREEN_OPERATIONS) {
            return R.id.drawer_operations;
        }
        if (screen == SCREEN_CHAT) {
            return R.id.drawer_chat;
        }
        if (screen == SCREEN_PROFILE) {
            return R.id.drawer_profile;
        }
        if (screen == SCREEN_PERMISSIONS) {
            return R.id.drawer_permissions;
        }
        if (screen == SCREEN_SUPPORT) {
            return R.id.drawer_support;
        }
        if (screen == SCREEN_REPORTS) {
            return R.id.drawer_reports;
        }
        if (screen == SCREEN_TRIP_HISTORY) {
            return R.id.drawer_reports;
        }
        return R.id.drawer_home;
    }

    private void showTrackingNotifications() {
        boolean trackingActive = TrackingPreferences.isTrackingRequested(this);
        LinearLayout content = verticalColumn();
        content.setPadding(dp(20), dp(20), dp(20), dp(18));

        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_toolbar_notifications);
        icon.setColorFilter(Color.WHITE);
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_violet));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView title = text(getString(R.string.toolbar_notifications),
                19, Color.WHITE, true);
        LinearLayout.LayoutParams titleParams = weightedColumn();
        titleParams.setMarginStart(dp(12));
        heading.addView(title, titleParams);
        content.addView(heading, matchWrap());

        TextView stateBadge = pill(
                trackingActive ? "SEGUIMIENTO ACTIVO" : "SEGUIMIENTO DETENIDO",
                trackingActive ? color(R.color.zrouter_success) : color(R.color.zrouter_error)
        );
        LinearLayout.LayoutParams badgeParams = wrapWrap();
        badgeParams.topMargin = dp(12);
        badgeParams.bottomMargin = dp(14);
        content.addView(stateBadge, badgeParams);

        LinearLayout statusCard = verticalColumn();
        statusCard.setPadding(dp(14), dp(13), dp(14), dp(13));
        GradientDrawable statusBackground = new GradientDrawable();
        statusBackground.setShape(GradientDrawable.RECTANGLE);
        statusBackground.setColor(color(R.color.zrouter_surface_alt));
        statusBackground.setCornerRadius(dp(16));
        statusBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.35f)
        );
        statusCard.setBackground(statusBackground);
        addText(statusCard, "ESTADO DEL SERVICIO", 10,
                color(R.color.zrouter_violet), true);
        TextView statusMessage = text(
                getString(R.string.toolbar_tracking_status, trackingStatus),
                13,
                Color.WHITE,
                false
        );
        statusCard.addView(statusMessage, matchWrap());
        content.addView(statusCard, matchWrap());

        LinearLayout actions = horizontalRow();
        actions.setGravity(Gravity.CENTER);
        FrameLayout cancelButton = notificationActionButton(
                R.drawable.ic_close,
                "Cerrar notificaciones",
                false
        );
        FrameLayout viewButton = notificationActionButton(
                R.drawable.ic_speedometer,
                getString(R.string.toolbar_view_status),
                true
        );
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                dp(48), dp(48)
        );
        cancelParams.setMarginEnd(dp(8));
        LinearLayout.LayoutParams viewParams = new LinearLayout.LayoutParams(
                dp(48), dp(48)
        );
        actions.addView(cancelButton, cancelParams);
        actions.addView(viewButton, viewParams);
        LinearLayout.LayoutParams actionsParams = matchWrap();
        actionsParams.topMargin = dp(16);
        content.addView(actions, actionsParams);

        GradientDrawable dialogBackground = new GradientDrawable();
        dialogBackground.setShape(GradientDrawable.RECTANGLE);
        dialogBackground.setColor(color(R.color.zrouter_dialog));
        dialogBackground.setCornerRadius(dp(24));
        dialogBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.7f)
        );
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(
                this,
                R.style.ThemeOverlay_ZRouterGPS_MaterialAlertDialog
        )
                .setBackground(dialogBackground)
                .setView(content, 0, 0, 0, 0)
                .create();
        content.setBackground(dialogBackground);
        cancelButton.setOnClickListener(view -> dialog.dismiss());
        viewButton.setOnClickListener(view -> {
            dialog.dismiss();
            showScreen(SCREEN_OPERATIONS);
        });
        dialog.show();
    }

    private FrameLayout notificationActionButton(
            int iconResource,
            String description,
            boolean primary
    ) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(color(primary
                ? R.color.zrouter_violet
                : R.color.zrouter_surface_alt));
        if (!primary) {
            background.setStroke(
                    dp(1),
                    adjustAlpha(color(R.color.zrouter_violet), 0.6f)
            );
        }
        FrameLayout button = new FrameLayout(this);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(adjustAlpha(Color.WHITE, 0.18f)),
                background,
                null
        ));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(description);
        button.setTooltipText(description);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(primary ? Color.WHITE : color(R.color.zrouter_muted));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.addView(icon, new FrameLayout.LayoutParams(
                dp(22),
                dp(22),
                Gravity.CENTER
        ));
        applyPressAnimation(button);
        return button;
    }

    private void reloadApplication() {
        recreate();
    }

    private View buildOperatorAuthScreen() {
        LinearLayout content = verticalPage();
        addSpace(content, 18);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash_logo);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("ZRouter");
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(
                dp(180),
                dp(120)
        );
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(logo, logoParams);

        MaterialCardView authCard = card();
        authCard.setCardBackgroundColor(color(R.color.zrouter_surface_alt));
        authCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_violet), 0.5f));
        LinearLayout body = cardBody(authCard);
        TextView modeBadge = pill("ACCESO · CUENTA DJANGO",
                color(R.color.zrouter_violet));
        LinearLayout.LayoutParams badgeParams = wrapWrap();
        badgeParams.bottomMargin = dp(12);
        body.addView(modeBadge, badgeParams);
        addText(body, "Iniciar sesión", 21, Color.WHITE, true);
        addText(body,
                "Accede con el correo y la contraseña de tu cuenta Zrouter.",
                12, color(R.color.zrouter_muted), false);

        TextInputLayout emailField = inputField("Correo electrónico", "");
        emailField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        );
        body.addView(emailField, matchWrap());

        TextInputLayout passwordField = inputField("Contraseña", "");
        passwordField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );
        body.addView(passwordField, matchWrap());

        MaterialButton submitButton = makeButton("Iniciar sesión", true);
        submitButton.setAllCaps(false);
        submitButton.setIconResource(R.drawable.ic_arrow_forward);
        submitButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        submitButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        submitButton.setIconPadding(dp(8));
        LinearLayout.LayoutParams submitParams = matchWrap();
        submitParams.topMargin = dp(8);
        body.addView(submitButton, submitParams);

        content.addView(authCard, matchWrap());

        submitButton.setOnClickListener(view -> {
            String endpoint = TrackingPreferences.getEndpoint(this).trim();
            String email = inputValue(emailField).trim();
            char[] password = passwordField.getEditText().getText().toString().toCharArray();
            if (email.isEmpty() || password.length == 0) {
                emailField.setError(email.isEmpty() ? "Ingresa tu correo." : null);
                passwordField.setError(password.length == 0 ? "Ingresa tu contraseña." : null);
                Arrays.fill(password, '\0');
                return;
            }
            try {
                SocketEndpoint.parseEndpoint(endpoint);
            } catch (URISyntaxException | IllegalArgumentException exception) {
                Snackbar.make(
                        screenContainer,
                        "La dirección del servidor no está configurada correctamente.",
                        Snackbar.LENGTH_LONG
                ).show();
                Arrays.fill(password, '\0');
                return;
            }
            submitButton.setEnabled(false);
            passwordField.getEditText().setText("");
            new Thread(() -> {
                String failureMessage = null;
                try {
                    retrofit2.Response<LoginResponse> response = RetrofitClient
                            .createPublic(endpoint)
                            .login(new LoginRequest(
                                    email,
                                    new String(password),
                                    TrackingPreferences.getDeviceId(this)
                            ))
                            .execute();
                    if (!response.isSuccessful() || response.body() == null) {
                        throw new IOException(getApiErrorMessage(response));
                    }
                    LoginResponse login = response.body();
                    if (login.access == null || login.refresh == null
                            || login.deviceToken == null || login.deviceToken.isEmpty()) {
                        throw new IOException(getDeviceTokenError(login));
                    }
                    MobileTelemetryCredentials.saveJwtTokens(this, login.access, login.refresh);
                    MobileTelemetryCredentials.saveToken(this, login.deviceToken);
                    String operatorName = login.user == null
                            || login.user.fullName == null
                            || login.user.fullName.isEmpty()
                            ? email
                            : login.user.fullName;
                    String operatorCode = login.user == null
                            || login.user.operatorCode == null
                            || login.user.operatorCode.isEmpty()
                            ? email
                            : login.user.operatorCode;
                    TrackingPreferences.saveOperatorProfile(
                            this,
                            operatorName,
                            operatorCode,
                            "",
                            email,
                            "",
                            "",
                            ""
                    );
                    TrackingPreferences.setLocalOperatorAuthenticated(this, false);
                } catch (IOException | URISyntaxException
                         | GeneralSecurityException | IllegalArgumentException exception) {
                    failureMessage = exception.getMessage() == null
                            ? "No se pudo iniciar sesión con Django."
                            : exception.getMessage();
                } finally {
                    Arrays.fill(password, '\0');
                }

                String result = failureMessage;
                runOnUiThread(() -> {
                    if (isFinishing()) {
                        return;
                    }
                    submitButton.setEnabled(true);
                    if (result != null) {
                        Snackbar.make(screenContainer, result, Snackbar.LENGTH_LONG).show();
                        return;
                    }
                    if (TrackingPreferences.isOperatorOnboardingComplete(this)) {
                        showScreen(SCREEN_HOME);
                        if (TrackingPreferences.isTrackingRequested(this)) {
                            requestTrackingStart();
                        }
                    } else {
                        showScreen(SCREEN_ACCESS);
                    }
                });
            }, "DjangoOperatorLogin").start();
        });
        return wrapScroll(content);
    }

    private View buildAccessScreen() {
        LinearLayout content = verticalPage();
        addSpace(content, 32);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash_logo);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("ZRouter");
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(
                dp(220),
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(logo, logoParams);
        addText(content, "Zrouter GPS", 28, Color.WHITE, true);
        addText(content, "Control, logística y rastreo satelital", 14, color(R.color.zrouter_muted), false);
        addSpace(content, 20);

        MaterialCardView profileCard = card();
        LinearLayout cardBody = cardBody(profileCard);
        addText(cardBody, "Configura tu perfil", 19, Color.WHITE, true);
        addText(cardBody, "Completa 3 fases rápidas. Puedes omitirlas y continuar.", 13,
                color(R.color.zrouter_muted), false);

        TextView phaseIndicator = text("Fase 1 de 3 · Foto", 11,
                color(R.color.zrouter_cyan), true);
        phaseIndicator.setGravity(Gravity.CENTER);
        cardBody.addView(phaseIndicator, matchWrap());

        LinearLayout photoPhase = verticalColumn();
        photoPhase.setGravity(Gravity.CENTER_HORIZONTAL);
        addOnboardingPhaseHeading(photoPhase, "Foto del operador", R.drawable.ic_device_phone);
        FrameLayout avatarPreview = createOperatorAvatar(
                displayOperatorName(),
                dp(96),
                true
        );
        photoPhase.addView(avatarPreview, new LinearLayout.LayoutParams(dp(96), dp(96)));
        addText(photoPhase, "Foto del operador", 16, Color.WHITE, true);
        addText(photoPhase, "Selecciona una foto para identificarte en el chat.",
                12, color(R.color.zrouter_muted), false);
        MaterialButton photoButton = makeButton("Seleccionar foto", true);
        photoButton.setIconResource(R.drawable.ic_device_phone);
        photoButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        photoButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        photoButton.setOnClickListener(view -> operatorPhotoPickerLauncher.launch("image/*"));
        photoPhase.addView(photoButton, matchWrap());

        LinearLayout identityPhase = verticalColumn();
        identityPhase.setVisibility(View.GONE);
        addOnboardingPhaseHeading(identityPhase, "Identidad", R.drawable.ic_nav_profile);
        TextInputLayout nameField = inputField("Nombre del operador", TrackingPreferences.getOperatorName(this));
        nameField.setTag("operator_name");
        identityPhase.addView(nameField, matchWrap());
        TextInputLayout codeField = inputField("Código de operador", TrackingPreferences.getOperatorCode(this));
        codeField.setTag("operator_code");
        identityPhase.addView(codeField, matchWrap());

        LinearLayout operationalPhase = verticalColumn();
        operationalPhase.setVisibility(View.GONE);
        addOnboardingPhaseHeading(operationalPhase, "Datos operativos", R.drawable.ic_trip_start);
        TextInputLayout phoneField = inputField("Teléfono", TrackingPreferences.getOperatorPhone(this));
        phoneField.getEditText().setInputType(InputType.TYPE_CLASS_PHONE);
        operationalPhase.addView(phoneField, matchWrap());
        TextInputLayout emailField = inputField("Correo electrónico", TrackingPreferences.getOperatorEmail(this));
        emailField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        );
        operationalPhase.addView(emailField, matchWrap());
        TextInputLayout unitField = inputField("Unidad o vehículo", TrackingPreferences.getOperatorUnit(this));
        operationalPhase.addView(unitField, matchWrap());
        TextInputLayout shiftField = inputField("Turno", TrackingPreferences.getOperatorShift(this));
        operationalPhase.addView(shiftField, matchWrap());
        TextInputLayout licenseField = inputField("Licencia", TrackingPreferences.getOperatorLicense(this));
        operationalPhase.addView(licenseField, matchWrap());
        cardBody.addView(photoPhase, matchWrap());
        cardBody.addView(identityPhase, matchWrap());
        cardBody.addView(operationalPhase, matchWrap());
        addText(cardBody, "Este perfil es local; no sustituye la autenticación del servidor.", 11, color(R.color.zrouter_muted), false);
        LinearLayout phaseButtons = horizontalRow();
        MaterialButton previousButton = makeButton("Anterior", false);
        previousButton.setVisibility(View.GONE);
        MaterialButton nextButton = makeButton("Siguiente", true);
        phaseButtons.addView(previousButton, weightedColumn());
        phaseButtons.addView(nextButton, weightedColumn());
        cardBody.addView(phaseButtons, matchWrap());

        final int[] phase = {0};
        Runnable updatePhase = () -> {
            photoPhase.setVisibility(phase[0] == 0 ? View.VISIBLE : View.GONE);
            identityPhase.setVisibility(phase[0] == 1 ? View.VISIBLE : View.GONE);
            operationalPhase.setVisibility(phase[0] == 2 ? View.VISIBLE : View.GONE);
            previousButton.setVisibility(phase[0] == 0 ? View.GONE : View.VISIBLE);
            nextButton.setText(phase[0] == 2 ? "Guardar y continuar" : "Siguiente");
            phaseIndicator.setText(phase[0] == 0
                    ? "Fase 1 de 3 · Foto"
                    : phase[0] == 1
                            ? "Fase 2 de 3 · Identidad"
                            : "Fase 3 de 3 · Datos operativos");
        };
        previousButton.setOnClickListener(view -> {
            phase[0] = Math.max(0, phase[0] - 1);
            updatePhase.run();
        });
        nextButton.setOnClickListener(view -> {
            if (phase[0] < 2) {
                phase[0]++;
                updatePhase.run();
                return;
            }
            String name = inputValue(nameField);
            String code = inputValue(codeField);
            if (name.isEmpty() || code.isEmpty()) {
                nameField.setError(name.isEmpty() ? "Ingresa tu nombre." : null);
                codeField.setError(code.isEmpty() ? "Ingresa tu código." : null);
                return;
            }
            TrackingPreferences.saveOperatorProfile(
                    this,
                    name,
                    code,
                    inputValue(phoneField),
                    inputValue(emailField),
                    inputValue(unitField),
                    inputValue(shiftField),
                    inputValue(licenseField)
            );
            TrackingPreferences.setOperatorOnboardingSkipped(this, false);
            showScreen(SCREEN_HOME);
        });
        MaterialButton skipButton = makeButton("Omitir por ahora", false);
        skipButton.setOnClickListener(view -> {
            TrackingPreferences.setOperatorOnboardingSkipped(this, true);
            showScreen(SCREEN_HOME);
        });
        LinearLayout.LayoutParams skipParams = matchWrap();
        skipParams.topMargin = dp(8);
        cardBody.addView(skipButton, skipParams);
        content.addView(profileCard, matchWrap());
        addSpace(content, 16);
        addText(content, "La ubicación se guarda en el teléfono y se sincroniza al vincular una cuenta Django activa y activar el seguimiento.", 12, color(R.color.zrouter_muted), false);
        return wrapScroll(content);
    }

    private void addOnboardingPhaseHeading(
            LinearLayout parent,
            String title,
            int iconResource
    ) {
        LinearLayout heading = horizontalRow();
        heading.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView titleView = text(title, 15, Color.WHITE, true);
        titleView.setPadding(dp(10), 0, 0, 0);
        heading.addView(titleView, wrapWrap());
        parent.addView(heading, matchWrap());
    }

    private View buildHomeScreen() {
        LinearLayout content = verticalPage();
        addSpace(content, 8);

        MaterialCardView operatorCard = card();
        LinearLayout operatorBody = cardBody(operatorCard);
        LinearLayout operatorRow = horizontalRow();
        FrameLayout avatar = createOperatorAvatar(displayOperatorName(), dp(54), true);
        operatorRow.addView(avatar, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout identity = verticalColumn();
        identity.setPadding(dp(12), 0, 0, 0);
        addText(identity, displayOperatorName(), 16, Color.WHITE, true);
        addText(identity, "Operador · " + TrackingPreferences.getOperatorCode(this), 12, color(R.color.zrouter_muted), false);
        operatorRow.addView(identity, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView statusPill = pill("PERFIL LISTO", color(R.color.zrouter_success));
        operatorRow.addView(statusPill, wrapWrap());
        operatorBody.addView(operatorRow, matchWrap());
        addDivider(operatorBody);
        LinearLayout profileDetails = horizontalRow();
        LinearLayout operatorCodeDetails = verticalColumn();
        addText(operatorCodeDetails, "Código de operador", 10, color(R.color.zrouter_muted), false);
        String operatorCode = TrackingPreferences.getOperatorCode(this);
        addText(operatorCodeDetails, operatorCode.isEmpty() ? "Sin asignar" : operatorCode,
                12, Color.WHITE, true);
        profileDetails.addView(operatorCodeDetails, weightedColumn());

        LinearLayout deviceDetails = verticalColumn();
        addText(deviceDetails, "ID de dispositivo", 10, color(R.color.zrouter_muted), false);
        String deviceId = TrackingPreferences.getDeviceId(this);
        addText(deviceDetails, deviceId.substring(0, Math.min(8, deviceId.length())),
                12, Color.WHITE, true);
        profileDetails.addView(deviceDetails, weightedColumn());
        operatorBody.addView(profileDetails, matchWrap());
        TextView profileTrackingStatus = text(
                "Seguimiento · " + trackingStatus,
                11,
                color(R.color.zrouter_cyan),
                false
        );
        profileTrackingStatus.setMaxLines(2);
        profileTrackingStatus.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams trackingStatusParams = matchWrap();
        trackingStatusParams.topMargin = dp(7);
        operatorBody.addView(profileTrackingStatus, trackingStatusParams);
        content.addView(operatorCard, matchWrap());

        MaterialCardView panicCard = card();
        panicCardView = panicCard;
        panicCard.setCardBackgroundColor(color(R.color.zrouter_error));
        LinearLayout panicBody = cardBody(panicCard);
        LinearLayout panicHeading = horizontalRow();
        ImageView panicIcon = new ImageView(this);
        panicIcon.setImageResource(R.drawable.ic_panic);
        panicIcon.setColorFilter(Color.WHITE);
        panicHeading.addView(panicIcon, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView panicTitle = text("Alerta de pánico", 17, Color.WHITE, true);
        panicTitle.setPadding(dp(10), 0, 0, 0);
        panicHeading.addView(panicTitle, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        panicBody.addView(panicHeading, matchWrap());
        addText(panicBody,
                "Notifica al soporte con tu operador, hora y ubicación actual.",
                12, Color.WHITE, false);
        MaterialButton panicButton = makeButton("NOTIFICAR SOPORTE AHORA", true);
        panicButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_error)
        ));
        panicButton.setStrokeColor(android.content.res.ColorStateList.valueOf(Color.WHITE));
        panicButton.setIconResource(R.drawable.ic_panic);
        panicButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        panicButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        panicButton.setOnClickListener(view -> {
            panicButtonHidden = true;
            TrackingPreferences.setPanicButtonHidden(this, true);
            panicCardView.setVisibility(View.GONE);
            resetHiddenPanicTapSequence();
            TrackingForegroundService.sendPanicAlert(this);
        });
        panicBody.addView(panicButton, matchWrap());
        content.addView(panicCard, matchWrap());
        if (panicButtonHidden) {
            panicCard.setVisibility(View.GONE);
        }

        addSectionTitle(content, "Cronómetro");
        MaterialCardView chronometerCard = card();
        LinearLayout chronometerBody = cardBody(chronometerCard);
        LinearLayout timerHeading = horizontalRow();
        ImageView timerIcon = new ImageView(this);
        timerIcon.setImageResource(R.drawable.ic_trip_timer);
        timerIcon.setColorFilter(color(R.color.zrouter_cyan));
        timerHeading.addView(timerIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        LinearLayout timerDetails = verticalColumn();
        timerDetails.setPadding(dp(10), 0, 0, 0);
        addText(timerDetails, "Tiempo transcurrido", 12, color(R.color.zrouter_muted), false);
        tripChronometer = new Chronometer(this);
        tripChronometer.setTextSize(25);
        tripChronometer.setTextColor(Color.WHITE);
        tripChronometer.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        long activeTripStartedAt = TrackingPreferences.getActiveTripStartedAt(this);
        if (activeTripStartedAt > 0) {
            long elapsedMillis = Math.max(0, System.currentTimeMillis() - activeTripStartedAt);
            tripChronometer.setBase(SystemClock.elapsedRealtime() - elapsedMillis);
            tripChronometer.start();
        } else {
            tripChronometer.setBase(SystemClock.elapsedRealtime());
        }
        timerDetails.addView(tripChronometer, matchWrap());
        timerHeading.addView(timerDetails, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        chronometerBody.addView(timerHeading, matchWrap());
        content.addView(chronometerCard, matchWrap());

        addSectionTitle(content, "Iniciar viaje");
        MaterialCardView tripCard = card();
        LinearLayout tripBody = cardBody(tripCard);
        long scheduledTripAt = TrackingPreferences.getScheduledTripAt(this);
        if (!tripDateTimeTouched && scheduledTripAt > System.currentTimeMillis()) {
            selectedTripDateTime.setTimeInMillis(scheduledTripAt);
        }
        tripSelectedTimeValue = text(formatTripDateTime(selectedTripDateTime.getTimeInMillis()),
                13, Color.WHITE, true);
        addText(tripBody, "Fecha y hora de inicio", 11, color(R.color.zrouter_muted), false);
        tripBody.addView(tripSelectedTimeValue, matchWrap());

        LinearLayout dateTimeButtons = horizontalRow();
        MaterialButton dateButton = makeChatActionButton(
                "Elegir fecha",
                R.drawable.ic_trip_schedule,
                this::showTripDatePicker
        );
        dateButton.setTextSize(11);
        dateButton.setMinimumHeight(dp(48));
        dateTimeButtons.addView(dateButton, weightedColumn());
        MaterialButton timeButton = makeChatActionButton(
                "Elegir hora",
                R.drawable.ic_trip_timer,
                this::showTripTimePicker
        );
        timeButton.setTextSize(11);
        timeButton.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams timeButtonParams = weightedColumn();
        timeButtonParams.setMarginStart(dp(8));
        dateTimeButtons.addView(timeButton, timeButtonParams);
        LinearLayout.LayoutParams dateTimeButtonsParams = matchWrap();
        dateTimeButtonsParams.topMargin = dp(8);
        tripBody.addView(dateTimeButtons, dateTimeButtonsParams);

        LinearLayout detailActions = horizontalRow();
        MaterialButton tripDetailsButton = makeChatActionButton(
                "Datos del viaje",
                R.drawable.ic_trip_schedule,
                () -> showScreen(SCREEN_TRIP_DETAILS)
        );
        detailActions.addView(tripDetailsButton, weightedColumn());
        MaterialButton unitDetailsButton = makeChatActionButton(
                "Unidad y acompañantes",
                R.drawable.ic_device_phone,
                () -> showScreen(SCREEN_UNIT_DETAILS)
        );
        LinearLayout.LayoutParams unitDetailsParams = weightedColumn();
        unitDetailsParams.setMarginStart(dp(8));
        detailActions.addView(unitDetailsButton, unitDetailsParams);
        LinearLayout.LayoutParams detailActionsParams = matchWrap();
        detailActionsParams.topMargin = dp(8);
        tripBody.addView(detailActions, detailActionsParams);

        MaterialButton scheduleTripButton = makeChatActionButton(
                "Programar recordatorio",
                R.drawable.ic_trip_schedule,
                this::scheduleSelectedTrip
        );
        scheduleTripButton.setTextSize(12);
        scheduleTripButton.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams scheduleTripParams = matchWrap();
        scheduleTripParams.topMargin = dp(8);
        tripBody.addView(scheduleTripButton, scheduleTripParams);

        tripScheduleStatusValue = text(
                scheduledTripAt > System.currentTimeMillis()
                        ? "Recordatorio: " + formatTripDateTime(scheduledTripAt)
                        : "El recordatorio te avisará; tú confirmarás el inicio del viaje.",
                11,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams tripScheduleStatusParams = matchWrap();
        tripScheduleStatusParams.topMargin = dp(6);
        tripBody.addView(tripScheduleStatusValue, tripScheduleStatusParams);

        MaterialButton tripActionButton = makeChatActionButton(
                activeTripStartedAt > 0 ? "Finalizar viaje" : "Comenzar ahora",
                activeTripStartedAt > 0 ? R.drawable.ic_trip_stop : R.drawable.ic_trip_start,
                activeTripStartedAt > 0 ? this::finishTrip : this::beginTripNow
        );
        tripActionButton.setTextSize(12);
        tripActionButton.setMinimumHeight(dp(48));
        if (activeTripStartedAt == 0) {
            tripActionButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    color(R.color.zrouter_violet)
            ));
        }
        LinearLayout.LayoutParams tripActionParams = matchWrap();
        tripActionParams.topMargin = dp(8);
        tripBody.addView(tripActionButton, tripActionParams);
        content.addView(tripCard, matchWrap());

        addSectionTitle(content, "Seguimiento en vivo");
        MaterialCardView mapCard = card();
        LinearLayout mapBody = cardBody(mapCard);
        RoutePreview preview = new RoutePreview(this);
        mapBody.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(168)
        ));
        addText(mapBody, "CDMX  →  QRO  →  SLP  →  MTY", 12, color(R.color.zrouter_cyan), true);
        addButton(mapBody, "Abrir mapa y radar", () -> showScreen(SCREEN_MAP));
        content.addView(mapCard, matchWrap());

        addSectionTitle(content, "Ubicación y conexión");
        MaterialCardView connectionCard = card();
        LinearLayout connectionBody = cardBody(connectionCard);
        LinearLayout connectionRow = horizontalRow();

        LinearLayout locationPanel = verticalColumn();
        locationPanel.setPadding(dp(12), dp(10), dp(10), dp(10));
        locationPanel.setBackground(pillBackground(color(R.color.zrouter_surface_alt)));
        LinearLayout locationHeading = horizontalRow();
        ImageView locationIcon = new ImageView(this);
        locationIcon.setImageResource(R.drawable.ic_map_location);
        locationIcon.setColorFilter(color(R.color.zrouter_cyan));
        locationHeading.addView(locationIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView locationLabel = text("Ubicación", 11, color(R.color.zrouter_muted), true);
        LinearLayout.LayoutParams locationLabelParams = wrapWrap();
        locationLabelParams.setMarginStart(dp(6));
        locationHeading.addView(locationLabel, locationLabelParams);
        locationPanel.addView(locationHeading, matchWrap());
        homeLocationAccuracyValue = text("Esperando ubicación", 13, Color.WHITE, true);
        LinearLayout.LayoutParams locationAccuracyParams = matchWrap();
        locationAccuracyParams.topMargin = dp(7);
        locationPanel.addView(homeLocationAccuracyValue, locationAccuracyParams);
        homeLocationUpdatedValue = text("Aún sin datos", 10, color(R.color.zrouter_muted), false);
        LinearLayout.LayoutParams locationUpdatedParams = matchWrap();
        locationUpdatedParams.topMargin = dp(3);
        locationPanel.addView(homeLocationUpdatedValue, locationUpdatedParams);
        connectionRow.addView(locationPanel, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));

        LinearLayout serverPanel = verticalColumn();
        serverPanel.setPadding(dp(12), dp(10), dp(10), dp(10));
        serverPanel.setBackground(pillBackground(color(R.color.zrouter_surface_alt)));
        LinearLayout serverHeading = horizontalRow();
        homeConnectionStatusDot = new View(this);
        homeConnectionStatusDotBackground = new GradientDrawable();
        homeConnectionStatusDotBackground.setShape(GradientDrawable.OVAL);
        homeConnectionStatusDot.setBackground(homeConnectionStatusDotBackground);
        serverHeading.addView(homeConnectionStatusDot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        TextView serverLabel = text("Servidor", 11, color(R.color.zrouter_muted), true);
        LinearLayout.LayoutParams serverLabelParams = wrapWrap();
        serverLabelParams.setMarginStart(dp(7));
        serverHeading.addView(serverLabel, serverLabelParams);
        serverPanel.addView(serverHeading, matchWrap());
        homeConnectionStatusValue = text("Inactivo", 13, Color.WHITE, true);
        LinearLayout.LayoutParams connectionStatusParams = matchWrap();
        connectionStatusParams.topMargin = dp(7);
        serverPanel.addView(homeConnectionStatusValue, connectionStatusParams);
        homeConnectionDetailValue = text(trackingStatus, 10, color(R.color.zrouter_muted), false);
        homeConnectionDetailValue.setMaxLines(2);
        homeConnectionDetailValue.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams connectionDetailParams = matchWrap();
        connectionDetailParams.topMargin = dp(3);
        serverPanel.addView(homeConnectionDetailValue, connectionDetailParams);
        LinearLayout.LayoutParams serverPanelParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        );
        serverPanelParams.setMarginStart(dp(8));
        connectionRow.addView(serverPanel, serverPanelParams);
        connectionBody.addView(connectionRow, matchWrap());
        content.addView(connectionCard, matchWrap());
        updateHomeConnectionCard();

        MaterialCardView routeOverviewCard = card();
        LinearLayout routeOverviewBody = cardBody(routeOverviewCard);
        addText(routeOverviewBody, "Plan del recorrido", 15, Color.WHITE, true);
        homeRouteSummary = text(
                "Agrega paradas desde Operaciones para ver distancia y ETA.",
                12,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams homeRouteSummaryParams = matchWrap();
        homeRouteSummaryParams.topMargin = dp(5);
        routeOverviewBody.addView(homeRouteSummary, homeRouteSummaryParams);
        homeQueueSummary = text("", 10, color(R.color.zrouter_muted), false);
        LinearLayout.LayoutParams homeQueueSummaryParams = matchWrap();
        homeQueueSummaryParams.topMargin = dp(4);
        routeOverviewBody.addView(homeQueueSummary, homeQueueSummaryParams);
        ChipGroup routeOverviewActions = badgeActionGroup();
        routeOverviewActions.addView(badgeAction(
                "Paradas",
                R.drawable.ic_map_location,
                () -> showScreen(SCREEN_OPERATIONS)
        ));
        routeOverviewActions.addView(badgeAction(
                "Checklist",
                R.drawable.ic_active,
                () -> showScreen(SCREEN_CHECKLIST)
        ));
        routeOverviewActions.addView(badgeAction(
                "Tablero",
                R.drawable.ic_nav_map,
                () -> showScreen(SCREEN_REPORTS)
        ));
        LinearLayout.LayoutParams routeOverviewActionsParams = matchWrap();
        routeOverviewActionsParams.topMargin = dp(8);
        routeOverviewBody.addView(routeOverviewActions, routeOverviewActionsParams);
        content.addView(routeOverviewCard, matchWrap());
        updateOperationsRouteSummary();

        LinearLayout metricsRow = horizontalRow();
        TextView speedValue = text(
                getString(R.string.home_speed_value, speedEstimator.getSpeedKmh()),
                16,
                Color.WHITE,
                true
        );
        speedMetricValue = speedValue;
        MaterialCardView speedCard = speedMetricCard(speedValue);
        speedCard.setMinimumHeight(dp(104));
        LinearLayout.LayoutParams speedParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        );
        speedParams.setMarginEnd(dp(8));
        metricsRow.addView(speedCard, speedParams);

        int batteryLevel = getBatteryLevel();
        TextView batteryValue = text(
                batteryLevel < 0
                        ? getString(R.string.home_metric_unavailable)
                        : getString(R.string.home_battery_value, batteryLevel),
                16,
                Color.WHITE,
                true
        );
        MaterialCardView batteryCard = batteryMetricCard(batteryValue, batteryLevel);
        metricsRow.addView(batteryCard, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        content.addView(metricsRow, matchWrap());

        addSectionTitle(content, "Clima y pronóstico");
        MaterialCardView weatherCard = card();
        LinearLayout weatherBody = cardBody(weatherCard);
        LinearLayout currentWeatherRow = horizontalRow();
        weatherCurrentIcon = weatherIconView(R.drawable.ic_weather_sun, dp(58), dp(14));
        currentWeatherRow.addView(weatherCurrentIcon, new LinearLayout.LayoutParams(dp(58), dp(58)));
        LinearLayout currentWeatherDetails = verticalColumn();
        currentWeatherDetails.setPadding(dp(14), 0, 0, 0);
        addText(currentWeatherDetails, "Clima actual", 12, color(R.color.zrouter_muted), false);
        weatherTemperatureValue = text("— °C", 28, Color.WHITE, true);
        currentWeatherDetails.addView(weatherTemperatureValue, matchWrap());
        weatherConditionValue = text("Consulta el clima para ver las condiciones.", 12,
                color(R.color.zrouter_muted), false);
        LinearLayout.LayoutParams conditionParams = matchWrap();
        conditionParams.topMargin = dp(4);
        currentWeatherDetails.addView(weatherConditionValue, conditionParams);
        currentWeatherRow.addView(currentWeatherDetails, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        weatherBody.addView(currentWeatherRow, matchWrap());

        LinearLayout humidityPanel = horizontalRow();
        GradientDrawable humidityBackground = new GradientDrawable();
        humidityBackground.setColor(color(R.color.zrouter_surface_alt));
        humidityBackground.setCornerRadius(dp(14));
        humidityPanel.setBackground(humidityBackground);
        humidityPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        ImageView humidityIcon = weatherIconView(R.drawable.ic_weather_humidity, dp(34), dp(7));
        humidityPanel.addView(humidityIcon, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout humidityDetails = verticalColumn();
        humidityDetails.setPadding(dp(10), 0, 0, 0);
        addText(humidityDetails, "Humedad", 11, color(R.color.zrouter_muted), false);
        weatherHumidityValue = text("--%", 16, Color.WHITE, true);
        humidityDetails.addView(weatherHumidityValue, matchWrap());
        humidityPanel.addView(humidityDetails, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        LinearLayout.LayoutParams humidityPanelParams = matchWrap();
        humidityPanelParams.topMargin = dp(14);
        weatherBody.addView(humidityPanel, humidityPanelParams);

        addDivider(weatherBody);
        LinearLayout forecastTitle = horizontalRow();
        ImageView forecastIcon = weatherIconView(R.drawable.ic_weather_forecast, dp(30), dp(5));
        forecastTitle.addView(forecastIcon, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView forecastTitleText = text("Pronóstico · próximos 3 días", 14, Color.WHITE, true);
        LinearLayout.LayoutParams forecastTitleTextParams = matchWrap();
        forecastTitleTextParams.setMarginStart(dp(9));
        forecastTitle.addView(forecastTitleText, forecastTitleTextParams);
        weatherBody.addView(forecastTitle, matchWrap());
        weatherForecastContainer = verticalColumn();
        TextView forecastPlaceholder = text("Consulta el clima para ver el pronóstico.",
                12, color(R.color.zrouter_muted), false);
        LinearLayout.LayoutParams forecastPlaceholderParams = matchWrap();
        forecastPlaceholderParams.topMargin = dp(8);
        weatherForecastContainer.addView(forecastPlaceholder, forecastPlaceholderParams);
        weatherBody.addView(weatherForecastContainer, matchWrap());
        weatherStatusValue = text(
                "Al consultar o seguir un viaje, la ubicación se envía a Open-Meteo para obtener el clima.",
                11,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams weatherStatusParams = matchWrap();
        weatherStatusParams.topMargin = dp(8);
        weatherBody.addView(weatherStatusValue, weatherStatusParams);
        MaterialButton weatherButton = makeButton("Actualizar clima", true);
        weatherButton.setIconResource(R.drawable.ic_weather_refresh);
        weatherButton.setIconTint(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_cyan)));
        weatherButton.setIconSize(dp(18));
        weatherButton.setIconPadding(dp(8));
        weatherButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        weatherButton.setOnClickListener(view -> requestWeatherLocation());
        LinearLayout.LayoutParams weatherButtonParams = matchWrap();
        weatherButtonParams.topMargin = dp(8);
        weatherBody.addView(weatherButton, weatherButtonParams);
        content.addView(weatherCard, matchWrap());

        addSectionTitle(content, "Accesos rápidos");
        LinearLayout actions = horizontalRow();
        actions.addView(quickAction("Mapa", R.drawable.ic_nav_map, () -> showScreen(SCREEN_MAP)), weightedColumn());
        actions.addView(quickAction("Viajes", R.drawable.ic_nav_truck, () -> showScreen(SCREEN_OPERATIONS)), weightedColumn());
        actions.addView(quickAction("Chat", R.drawable.ic_nav_chat, () -> showScreen(SCREEN_CHAT)), weightedColumn());
        actions.addView(quickAction("Perfil", R.drawable.ic_nav_profile, () -> showScreen(SCREEN_PROFILE)), weightedColumn());
        content.addView(actions, matchWrap());

        addSectionTitle(content, "Servicios en tiempo real");
        MaterialCardView serviceCard = card();
        LinearLayout serviceBody = cardBody(serviceCard);
        addText(serviceBody, trackingStatus, 13, Color.WHITE, true);
        addText(serviceBody, TrackingPreferences.getEndpoint(this).isEmpty()
                ? "Servidor: pendiente de configurar en Perfil."
                : "Servidor: " + TrackingPreferences.getEndpoint(this), 11, color(R.color.zrouter_muted), false);
        addButton(serviceBody, TrackingPreferences.getActiveTripStartedAt(this) > 0
                ? "Finalizar viaje"
                : TrackingPreferences.isTrackingRequested(this)
                        ? "Detener seguimiento" : "Iniciar seguimiento", () -> {
            if (TrackingPreferences.isTrackingRequested(this)) {
                if (TrackingPreferences.getActiveTripStartedAt(this) > 0) {
                    finishTrip();
                } else {
                    TrackingForegroundService.stopTracking(this);
                }
            } else {
                requestTrackingStart();
            }
        });
        content.addView(serviceCard, matchWrap());
        addText(content, "El servicio muestra una notificación persistente mientras está activo.", 11, color(R.color.zrouter_muted), false);
        return wrapScroll(content);
    }

    private void handleHiddenPanicTap() {
        if (!panicButtonHidden) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (panicTapCount == 0
                || now - panicTapWindowStartedAt > 5_000L) {
            panicTapCount = 1;
            panicTapWindowStartedAt = now;
            return;
        }
        panicTapCount++;
        if (panicTapCount >= 3) {
            resetHiddenPanicTapSequence();
            TrackingForegroundService.sendPanicAlert(this);
        }
    }

    private void resetHiddenPanicTapSequence() {
        panicTapCount = 0;
        panicTapWindowStartedAt = 0;
    }

    private MaterialCardView speedMetricCard(TextView value) {
        MaterialCardView metricCard = card();
        metricCard.setMinimumHeight(dp(104));
        LinearLayout body = cardBody(metricCard);
        LinearLayout row = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_speedometer);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setContentDescription(null);
        row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout details = verticalColumn();
        details.setPadding(dp(10), 0, 0, 0);
        addText(details, getString(R.string.home_speed_label), 11, color(R.color.zrouter_muted), false);
        details.addView(value, matchWrap());
        movementStatusValue = text(
                getString(movementSensor == null
                        ? R.string.home_motion_unavailable
                        : R.string.home_motion_waiting),
                10,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams movementParams = matchWrap();
        movementParams.topMargin = dp(3);
        details.addView(movementStatusValue, movementParams);
        row.addView(details, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        body.addView(row, matchWrap());
        return metricCard;
    }

    private int getBatteryLevel() {
        BatteryManager batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        if (batteryManager == null) {
            return -1;
        }
        return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private void setupWeatherLocationPermissionLauncher() {
        weatherLocationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        requestWeatherLocation();
                    } else if (weatherStatusValue != null) {
                        weatherStatusValue.setText("Permiso de ubicación denegado. No se consultó el clima.");
                    }
                }
        );
    }

    private void requestWeatherLocation() {
        if (weatherTemperatureValue == null || weatherStatusValue == null) {
            return;
        }
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            weatherLocationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
            return;
        }

        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null || !locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            weatherStatusValue.setText("La ubicación por red no está disponible. Activa los servicios de ubicación e inténtalo de nuevo.");
            return;
        }

        weatherStatusValue.setText("Obteniendo ubicación aproximada…");
        try {
            locationManager.getCurrentLocation(
                    LocationManager.NETWORK_PROVIDER,
                    null,
                    ContextCompat.getMainExecutor(this),
                    location -> {
                        if (weatherStatusValue == null) {
                            return;
                        }
                        if (location == null) {
                            weatherStatusValue.setText("No se pudo obtener la ubicación. Inténtalo de nuevo.");
                            return;
                        }
                        loadWeather(location);
                    }
            );
        } catch (SecurityException exception) {
            weatherStatusValue.setText("Android no permitió acceder a la ubicación. Revisa el permiso e inténtalo de nuevo.");
        }
    }

    private void loadWeather(Location location) {
        if (weatherTemperatureValue == null
                || weatherConditionValue == null
                || weatherHumidityValue == null
                || weatherForecastContainer == null
                || weatherStatusValue == null) {
            return;
        }
        weatherTemperatureValue.setText("…");
        weatherConditionValue.setText("Consultando clima…");
        weatherHumidityValue.setText("--%");
        weatherForecastContainer.removeAllViews();
        weatherStatusValue.setText("Consultando Open-Meteo con tu ubicación aproximada.");
        weatherExecutor.execute(() -> {
            try {
                WeatherClient.WeatherData data = WeatherClient.fetch(
                        location.getLatitude(),
                        location.getLongitude()
                );
                mainHandler.post(() -> {
                    if (weatherTemperatureValue == null
                            || weatherConditionValue == null
                            || weatherHumidityValue == null
                            || weatherForecastContainer == null
                            || weatherCurrentIcon == null
                            || weatherStatusValue == null) {
                        return;
                    }
                    weatherTemperatureValue.setText(String.format(
                            Locale.getDefault(), "%.0f °C", data.temperatureCelsius));
                    weatherConditionValue.setText(WeatherClient.weatherDescription(data.weatherCode));
                    weatherHumidityValue.setText(String.format(Locale.getDefault(), "%d%%", data.humidityPercent));
                    weatherCurrentIcon.setImageResource(weatherIconResource(data.weatherCode));
                    showWeatherForecast(data);
                    weatherStatusValue.setText("Pronóstico de 3 días · Open-Meteo");
                });
            } catch (IOException | JSONException exception) {
                mainHandler.post(() -> {
                    if (weatherTemperatureValue != null
                            && weatherConditionValue != null
                            && weatherHumidityValue != null
                            && weatherForecastContainer != null
                            && weatherStatusValue != null) {
                        weatherTemperatureValue.setText("— °C");
                        weatherConditionValue.setText("Clima no disponible");
                        weatherHumidityValue.setText("--%");
                        weatherForecastContainer.removeAllViews();
                        addText(weatherForecastContainer, "Pronóstico no disponible.",
                                12, color(R.color.zrouter_muted), false);
                        weatherStatusValue.setText("No se pudo consultar el servicio. Revisa la conexión e inténtalo de nuevo.");
                    }
                });
            }
        });
    }

    private void showWeatherForecast(WeatherClient.WeatherData data) {
        weatherForecastContainer.removeAllViews();
        for (int i = 0; i < data.forecastDays.size(); i++) {
            WeatherClient.ForecastDay day = data.forecastDays.get(i);
            LinearLayout dayRow = horizontalRow();
            GradientDrawable dayBackground = new GradientDrawable();
            dayBackground.setColor(color(R.color.zrouter_surface_alt));
            dayBackground.setCornerRadius(dp(12));
            dayRow.setBackground(dayBackground);
            dayRow.setPadding(dp(9), dp(8), dp(10), dp(8));

            ImageView dayIcon = weatherIconView(
                    weatherIconResource(day.weatherCode),
                    dp(34),
                    dp(7)
            );
            dayRow.addView(dayIcon, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout dayDetails = verticalColumn();
            dayDetails.setPadding(dp(10), 0, 0, 0);
            addText(dayDetails, forecastDayLabel(i, day.date), 12, Color.WHITE, true);
            addText(dayDetails, WeatherClient.weatherDescription(day.weatherCode),
                    10, color(R.color.zrouter_muted), false);
            dayRow.addView(dayDetails, new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1
            ));

            TextView temperatures = text(String.format(
                    Locale.getDefault(),
                    "Mín %.0f°\nMáx %.0f°",
                    day.minimumCelsius,
                    day.maximumCelsius
            ), 10, Color.WHITE, true);
            temperatures.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            dayRow.addView(temperatures, wrapWrap());
            LinearLayout.LayoutParams dayParams = matchWrap();
            dayParams.topMargin = dp(7);
            weatherForecastContainer.addView(dayRow, dayParams);
        }
    }

    private String forecastDayLabel(int index, String date) {
        if (index == 0) {
            return "Hoy";
        }
        if (index == 1) {
            return "Mañana";
        }
        try {
            return LocalDate.parse(date).format(DateTimeFormatter.ofPattern(
                    "EEE d MMM",
                    new Locale("es", "MX")
            ));
        } catch (DateTimeParseException exception) {
            return date;
        }
    }

    private int weatherIconResource(int weatherCode) {
        if (weatherCode == 0 || weatherCode == 1) {
            return R.drawable.ic_weather_sun;
        }
        if (weatherCode >= 71 && weatherCode <= 77 || weatherCode == 85 || weatherCode == 86) {
            return R.drawable.ic_weather_snow;
        }
        if (weatherCode >= 51 && weatherCode <= 67
                || weatherCode >= 80 && weatherCode <= 82
                || weatherCode >= 95 && weatherCode <= 99) {
            return R.drawable.ic_weather_rain;
        }
        return R.drawable.ic_weather_cloud;
    }

    private ImageView weatherIconView(int iconResource, int size, int padding) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(padding, padding, padding, padding);
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(background);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private MaterialCardView batteryMetricCard(TextView value, int batteryLevel) {
        MaterialCardView metricCard = card();
        metricCard.setMinimumHeight(dp(104));
        LinearLayout body = cardBody(metricCard);
        LinearLayout row = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_battery);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setColorFilter(color(R.color.zrouter_success));
        icon.setContentDescription(null);
        row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout details = verticalColumn();
        details.setPadding(dp(10), 0, 0, 0);
        addText(details, getString(R.string.home_battery_label), 11, color(R.color.zrouter_muted), false);
        details.addView(value, matchWrap());
        row.addView(details, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        body.addView(row, matchWrap());

        ProgressBar batteryProgress = new ProgressBar(
                this,
                null,
                android.R.attr.progressBarStyleHorizontal
        );
        batteryProgress.setMax(100);
        batteryProgress.setProgress(0);
        batteryProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_success)));
        batteryProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_surface_alt)));
        LinearLayout.LayoutParams progressParams = matchWrap();
        progressParams.topMargin = dp(8);
        body.addView(batteryProgress, progressParams);
        if (batteryLevel < 0) {
            batteryProgress.setVisibility(View.GONE);
        } else {
            batteryProgress.post(() -> batteryProgress.setProgress(Math.min(batteryLevel, 100), true));
        }
        return metricCard;
    }

    private void updateEstimatedSpeedMetric(float speedKmh) {
        if (speedMetricValue != null) {
            speedMetricValue.setText(getString(R.string.home_speed_value, speedKmh));
        }
    }

    private View buildMapScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Radar y mapa", 22, Color.WHITE, true);
        addText(content, "Ubicación en vivo, ruta y radar meteorológico.", 13,
                color(R.color.zrouter_muted), false);
        addSpace(content, 8);

        MapView routeMap = new MapView(this);
        mapView = routeMap;
        routeMap.setTileSource(TileSourceFactory.MAPNIK);
        routeMap.setMultiTouchControls(true);
        routeMap.setBuiltInZoomControls(false);
        routeMap.setTilesScaledToDpi(true);
        routeMap.setUseDataConnection(true);
        routeMap.setMinZoomLevel(4.0);
        routeMap.setMaxZoomLevel(19.0);
        routeMap.getController().setZoom(5.3);
        routeMap.getController().setCenter(new GeoPoint(22.5, -100.25));
        routeMap.setFocusable(true);
        routeMap.setClickable(true);
        routeMap.setOnTouchListener((view, event) -> false);
        routeMap.setContentDescription("Mapa OpenStreetMap con capas de ubicación, ruta y radar meteorológico.");
        List<Overlay> routeOverlays = addRouteOverlays(routeMap);

        LinearLayout mapLayerRow = horizontalRow();
        MaterialButton locationButton = mapLayerButton(
                "",
                R.drawable.ic_map_location,
                this::requestMapCurrentLocation
        );
        locationButton.setContentDescription("Mi ubicación");
        setMapLayerButtonActive(locationButton, false);
        mapLayerRow.addView(locationButton, weightedColumn());
        boolean[] routeVisible = {true};
        MaterialButton[] routeButtonHolder = new MaterialButton[1];
        MaterialButton[] radarButtonHolder = new MaterialButton[1];
        MaterialButton routeButton = mapLayerButton("", R.drawable.ic_nav_truck, () -> {
            routeVisible[0] = !routeVisible[0];
            if (routeVisible[0]) {
                routeMap.getOverlays().addAll(routeOverlays);
            } else {
                routeMap.getOverlays().removeAll(routeOverlays);
            }
            routeButtonHolder[0].setContentDescription(routeVisible[0]
                    ? "Ruta activa" : "Ruta oculta");
            setMapLayerButtonActive(routeButtonHolder[0], routeVisible[0]);
            routeMap.invalidate();
        });
        routeButtonHolder[0] = routeButton;
        routeButton.setContentDescription("Ruta activa");
        setMapLayerButtonActive(routeButton, true);
        mapLayerRow.addView(routeButton, weightedColumn());
        MaterialButton radarButton = mapLayerButton(
                "",
                R.drawable.ic_weather_rain,
                () -> toggleRadarOverlay(routeMap, radarButtonHolder[0])
        );
        radarButtonHolder[0] = radarButton;
        radarButton.setContentDescription("Radar oculto");
        setMapLayerButtonActive(radarButton, false);
        mapLayerRow.addView(radarButton, weightedColumn());
        content.addView(mapLayerRow, matchWrap());
        mapStatusValue = text("Activa las capas que quieras consultar.", 11,
                color(R.color.zrouter_muted), false);
        LinearLayout.LayoutParams mapStatusParams = matchWrap();
        mapStatusParams.topMargin = dp(7);
        content.addView(mapStatusValue, mapStatusParams);

        MaterialButton browserMapButton = makeButton("Abrir mapa en navegador", true);
        browserMapButton.setIconResource(R.drawable.ic_nav_map);
        browserMapButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        browserMapButton.setIconSize(dp(20));
        browserMapButton.setIconPadding(dp(8));
        browserMapButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        browserMapButton.setCornerRadius(dp(18));
        browserMapButton.setElevation(dp(10));
        browserMapButton.setTranslationZ(dp(4));
        browserMapButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        browserMapButton.setOnClickListener(view -> openRouteInBrowser());
        LinearLayout.LayoutParams browserMapParams = matchWrap();
        browserMapParams.topMargin = dp(8);
        content.addView(browserMapButton, browserMapParams);

        MaterialCardView mapCard = card();
        mapCard.setRadius(dp(24));
        mapCard.setStrokeWidth(dp(1));
        mapCard.setStrokeColor(color(R.color.zrouter_violet));
        mapCard.setCardBackgroundColor(color(R.color.zrouter_background));
        mapCard.setCardElevation(dp(12));
        mapCard.setTranslationZ(dp(4));
        mapCard.addView(routeMap, new MaterialCardView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(390)
        ));
        content.addView(mapCard, matchWrap());

        LinearLayout zoomRow = horizontalRow();
        zoomRow.setGravity(Gravity.CENTER);
        MaterialButton zoomOut = mapZoomButton(
                R.drawable.ic_zoom_out,
                "Alejar mapa",
                () ->
                routeMap.getController().zoomOut()
        );
        zoomRow.addView(zoomOut, wrapWrap());
        TextView zoomLabel = text("Desliza · pellizca · doble toque", 11,
                color(R.color.zrouter_muted), false);
        zoomLabel.setPadding(dp(12), 0, dp(12), 0);
        zoomRow.addView(zoomLabel, wrapWrap());
        MaterialButton zoomIn = mapZoomButton(
                R.drawable.ic_zoom_in,
                "Acercar mapa",
                () ->
                routeMap.getController().zoomIn()
        );
        zoomRow.addView(zoomIn, wrapWrap());
        LinearLayout.LayoutParams zoomRowParams = matchWrap();
        zoomRowParams.topMargin = dp(8);
        content.addView(zoomRow, zoomRowParams);
        addText(content, "Mapa base OpenStreetMap · radar RainViewer. El radar muestra precipitación observada recientemente.",
                11, color(R.color.zrouter_muted), false);

        addSectionTitle(content, "Puntos del recorrido");
        for (int i = 0; i < ROUTE_NAMES.length; i++) {
            MaterialCardView stopCard = card();
            stopCard.setCardElevation(dp(10));
            stopCard.setTranslationZ(dp(3));
            stopCard.setStrokeWidth(dp(1));
            stopCard.setStrokeColor(color(i == 0
                    ? R.color.zrouter_cyan : R.color.zrouter_violet));
            LinearLayout body = cardBody(stopCard);
            LinearLayout row = horizontalRow();
            FrameLayout pointBadge = new FrameLayout(this);
            pointBadge.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            GradientDrawable pointBackground = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{color(i == 0 ? R.color.zrouter_cyan : R.color.zrouter_violet),
                            color(R.color.zrouter_surface_alt)}
            );
            pointBackground.setShape(GradientDrawable.OVAL);
            pointBadge.setBackground(pointBackground);
            TextView point = text(String.format("%02d", i + 1), 14, Color.WHITE, true);
            point.setGravity(Gravity.CENTER);
            pointBadge.addView(point, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            row.addView(pointBadge, new LinearLayout.LayoutParams(dp(48), dp(48)));
            LinearLayout details = verticalColumn();
            details.setPadding(dp(12), 0, 0, 0);
            TextView pointName = text(routePlaceName(i), 14, Color.WHITE, true);
            details.addView(pointName, matchWrap());
            TextView pointCoordinates = text(
                    String.format("%.4f, %.4f", ROUTE_COORDINATES[i][0], ROUTE_COORDINATES[i][1]),
                    11, color(R.color.zrouter_muted), false);
            details.addView(pointCoordinates, matchWrap());
            row.addView(details, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            body.addView(row, matchWrap());
            if (i == 0) {
                addMapActionButton(body, "Asignar mi ubicación como inicio",
                        R.drawable.ic_map_location, () ->
                        assignCurrentLocationAsRouteStart(
                                routeMap,
                                routeOverlays,
                                pointName,
                                pointCoordinates
                        )
                );
            }
            content.addView(stopCard, matchWrap());
        }

        addText(content, "La ubicación actual se obtiene en el dispositivo. El radar consulta mosaicos de RainViewer; el mapa base usa OpenStreetMap.", 11,
                color(R.color.zrouter_muted), false);
        return wrapScroll(content);
    }

    private void addMapActionButton(
            LinearLayout parent,
            String label,
            int iconResource,
            Runnable action
    ) {
        MaterialButton button = makeButton(label, true);
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        button.setIconSize(dp(20));
        button.setIconPadding(dp(8));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setCornerRadius(dp(16));
        button.setElevation(dp(8));
        button.setTranslationZ(dp(3));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(10);
        parent.addView(button, params);
    }

    private void openRouteInBrowser() {
        StringBuilder route = new StringBuilder();
        for (double[] coordinate : ROUTE_COORDINATES) {
            if (route.length() > 0) {
                route.append(';');
            }
            route.append(coordinate[0]).append(',').append(coordinate[1]);
        }
        Uri mapUri = new Uri.Builder()
                .scheme("https")
                .authority("www.openstreetmap.org")
                .appendPath("directions")
                .appendQueryParameter("engine", "fossgis_osrm_car")
                .appendQueryParameter("route", route.toString())
                .build();
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, mapUri);
        try {
            startActivity(browserIntent);
        } catch (android.content.ActivityNotFoundException exception) {
            Snackbar.make(screenContainer,
                    "No hay un navegador disponible para abrir el mapa.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private MaterialButton mapZoomButton(
            int iconResource,
            String contentDescription,
            Runnable action
    ) {
        MaterialButton button = makeButton("", true);
        button.setText("");
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        button.setIconSize(dp(28));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(0);
        button.setContentDescription(contentDescription);
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(0, 0, 0, 0);
        button.setCornerRadius(dp(24));
        button.setElevation(dp(12));
        button.setTranslationZ(dp(5));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private View buildOperationsScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Operaciones", 22, Color.WHITE, true);
        addText(content, "Paradas locales, checklist y estado de sincronización.",
                13, color(R.color.zrouter_muted), false);
        addSpace(content, 8);

        MaterialCardView routeCard = card();
        LinearLayout routeBody = cardBody(routeCard);
        addText(routeBody, "Ruta y sincronización local", 16, Color.WHITE, true);
        operationRouteSummary = text(
                "Agrega paradas para calcular distancia y ETA aproximada.",
                12,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams routeSummaryParams = matchWrap();
        routeSummaryParams.topMargin = dp(6);
        routeBody.addView(operationRouteSummary, routeSummaryParams);
        operationQueueSummary = text("", 11, color(R.color.zrouter_cyan), false);
        LinearLayout.LayoutParams queueSummaryParams = matchWrap();
        queueSummaryParams.topMargin = dp(8);
        routeBody.addView(operationQueueSummary, queueSummaryParams);
        ChipGroup actionRow = badgeActionGroup();
        actionRow.addView(badgeAction(
                "Agregar parada",
                R.drawable.ic_map_location,
                this::showAddStopDialog
        ));
        actionRow.addView(badgeAction(
                "Checklist",
                R.drawable.ic_active,
                () -> showScreen(SCREEN_CHECKLIST)
        ));
        actionRow.addView(badgeAction(
                "Incidencia",
                R.drawable.ic_warning,
                this::showAddIncidentDialog
        ));
        LinearLayout.LayoutParams actionRowParams = matchWrap();
        actionRowParams.topMargin = dp(8);
        routeBody.addView(actionRow, actionRowParams);

        addText(routeBody, "Paradas del recorrido", 14, Color.WHITE, true);
        operationStopsContainer = verticalColumn();
        routeBody.addView(operationStopsContainer, matchWrap());
        renderOperationStops();
        content.addView(routeCard, matchWrap());
        updateOperationsRouteSummary();
        return wrapScroll(content);
    }

    private void renderOperationStops() {
        if (operationStopsContainer == null) {
            return;
        }
        operationStopsContainer.removeAllViews();
        List<LocalLogisticsStore.Stop> stops = logisticsStore.getStops();
        if (stops.isEmpty()) {
            addText(operationStopsContainer,
                    "Todavía no hay paradas. Agrega una cuando estés en el punto de entrega.",
                    12, color(R.color.zrouter_muted), false);
            return;
        }
        int nextStopIndex = -1;
        for (int index = 0; index < stops.size(); index++) {
            if (!stops.get(index).visited) {
                nextStopIndex = index;
                break;
            }
        }
        for (int index = 0; index < stops.size(); index++) {
            LocalLogisticsStore.Stop stop = stops.get(index);
            MaterialCardView stopCard = card();
            LinearLayout stopBody = cardBody(stopCard);
            LinearLayout heading = horizontalRow();
            ImageView stopIcon = new ImageView(this);
            stopIcon.setImageResource(R.drawable.ic_map_location);
            stopIcon.setColorFilter(color(stop.visited
                    ? R.color.zrouter_success : R.color.zrouter_cyan));
            heading.addView(stopIcon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView stopName = text(stop.name, 14, Color.WHITE, true);
            LinearLayout.LayoutParams stopNameParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
            );
            stopNameParams.setMarginStart(dp(8));
            heading.addView(stopName, stopNameParams);
            String state = stop.delivered
                    ? "ENTREGADA"
                    : stop.inside ? "EN ZONA"
                    : stop.visited ? "VISITADA" : index == nextStopIndex ? "SIGUIENTE" : "PENDIENTE";
            TextView stateBadge = pill(state, color(stop.delivered || stop.visited
                    ? R.color.zrouter_success : R.color.zrouter_cyan));
            heading.addView(stateBadge, wrapWrap());
            stopBody.addView(heading, matchWrap());
            addText(stopBody, String.format(
                            Locale.getDefault(),
                            "Radio %.0f m · %.5f, %.5f",
                            stop.radiusMeters,
                            stop.latitude,
                            stop.longitude
                    ),
                    10, color(R.color.zrouter_muted), false);

            LinearLayout stopActions = horizontalRow();
            if (!stop.delivered) {
                MaterialButton confirmButton = makeChatActionButton(
                        "Confirmar entrega",
                        R.drawable.ic_download,
                        () -> confirmStopDelivery(stop)
                );
                stopActions.addView(confirmButton, weightedColumn());
            }
            MaterialButton removeButton = makeChatActionButton(
                    "Eliminar",
                    R.drawable.ic_chat_delete,
                    () -> confirmStopRemoval(stop)
            );
            LinearLayout.LayoutParams removeButtonParams = weightedColumn();
            if (!stop.delivered) {
                removeButtonParams.setMarginStart(dp(8));
            }
            stopActions.addView(removeButton, removeButtonParams);
            LinearLayout.LayoutParams stopActionsParams = matchWrap();
            stopActionsParams.topMargin = dp(8);
            stopBody.addView(stopActions, stopActionsParams);
            operationStopsContainer.addView(stopCard, matchWrap());
        }
    }

    private void updateOperationsRouteSummary() {
        if (logisticsStore == null) {
            return;
        }
        String summary = "Agrega paradas para calcular distancia y ETA aproximada.";
        List<LocalLogisticsStore.Stop> stops = logisticsStore.getStops();
        LocalLogisticsStore.Stop nextStop = null;
        for (LocalLogisticsStore.Stop stop : stops) {
            if (!stop.visited) {
                nextStop = stop;
                break;
            }
        }
        if (stops.isEmpty()) {
            summary = "Agrega paradas para calcular distancia y ETA aproximada.";
        } else if (nextStop == null) {
            summary = "Todas las paradas del recorrido fueron visitadas.";
        } else if (!hasRecentLocation(2 * 60_000L)) {
            summary = "Siguiente: " + nextStop.name + " · esperando ubicación GPS.";
        } else {
            double distanceMeters = RouteMonitor.distanceMeters(
                    lastLocationLatitude,
                    lastLocationLongitude,
                    nextStop.latitude,
                    nextStop.longitude
            );
            long etaMinutes = RouteMonitor.estimateEtaMinutes(
                    distanceMeters,
                    lastLocationSpeedKmh
            );
            summary = String.format(
                    Locale.getDefault(),
                    "Siguiente: %s · %.1f km en línea directa%s",
                    nextStop.name,
                    distanceMeters / 1000d,
                    etaMinutes < 0 ? "" : " · ETA aprox. " + etaMinutes + " min"
            );
            long activeTripId = TrackingPreferences.getActiveTripStartedAt(this);
            if (activeTripId > 0 && logisticsStore.isRouteDeviationActive(activeTripId)) {
                summary += " · Posible desvío";
            }
        }
        if (operationRouteSummary != null) {
            operationRouteSummary.setText(summary);
        }
        if (homeRouteSummary != null) {
            homeRouteSummary.setText(summary);
        }
        if (operationQueueSummary != null) {
            int queuedLocations = logisticsStore.getQueuedLocationCount();
            int queuedEvents = logisticsStore.getPendingOperationEventCount();
            String queueStatus = formatQueueStatus(queuedLocations, queuedEvents);
            operationQueueSummary.setText(queueStatus);
            if (homeQueueSummary != null) {
                homeQueueSummary.setText(queueStatus);
            }
        } else if (homeQueueSummary != null) {
            homeQueueSummary.setText(formatQueueStatus(
                    logisticsStore.getQueuedLocationCount(),
                    logisticsStore.getPendingOperationEventCount()
            ));
        }
    }

    private String formatQueueStatus(int queuedLocations, int queuedEvents) {
        if (queuedLocations == 0 && queuedEvents == 0) {
            return "Todo sincronizado.";
        }
        return "Guardado local · GPS: " + queuedLocations
                + " · eventos por confirmar: " + queuedEvents;
    }

    private boolean hasRecentLocation(long maxAgeMillis) {
        if (!Double.isFinite(lastLocationLatitude)
                || !Double.isFinite(lastLocationLongitude)
                || lastLocationTimeMillis <= 0) {
            return false;
        }
        long ageMillis = System.currentTimeMillis() - lastLocationTimeMillis;
        return ageMillis >= 0 && ageMillis <= maxAgeMillis;
    }

    private String getApiErrorMessage(retrofit2.Response<?> response) throws IOException {
        String fallback = "HTTP " + response.code()
                + (response.message().isEmpty() ? "" : " · " + response.message());
        if (response.errorBody() == null) {
            return fallback;
        }
        String body = response.errorBody().string();
        try {
            JSONObject error = new JSONObject(body);
            String detail = error.optString("detail", "");
            if (!detail.isEmpty()) {
                return detail;
            }
            java.util.Iterator<String> keys = error.keys();
            if (keys.hasNext()) {
                String key = keys.next();
                Object value = error.opt(key);
                return value == null ? key : key + ": " + value;
            }
        } catch (JSONException ignored) {
            return fallback;
        }
        return fallback;
    }

    private String getDeviceTokenError(LoginResponse response) {
        return response.deviceTokenError == null || response.deviceTokenError.isEmpty()
                ? "El servidor no pudo completar la autenticación del dispositivo."
                : response.deviceTokenError;
    }

    private void showAddStopDialog() {
        if (!hasRecentLocation(2 * 60_000L)) {
            Snackbar.make(screenContainer,
                    "Activa el seguimiento y espera una ubicación antes de agregar una parada.",
                    Snackbar.LENGTH_LONG).show();
            return;
        }
        LinearLayout form = verticalColumn();
        form.setPadding(dp(8), dp(8), dp(8), 0);
        TextInputLayout nameField = inputField("Nombre de la parada", "");
        form.addView(nameField, matchWrap());
        TextInputLayout radiusField = inputField("Radio de geocerca en metros", "150");
        radiusField.getEditText().setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams radiusParams = matchWrap();
        radiusParams.topMargin = dp(8);
        form.addView(radiusField, radiusParams);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Agregar parada")
                .setMessage(String.format(
                        Locale.getDefault(),
                        "Ubicación actual · %.5f, %.5f",
                        lastLocationLatitude,
                        lastLocationLongitude
                ))
                .setView(form)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(
                androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE
        ).setOnClickListener(button -> {
                    String name = inputValue(nameField);
                    if (name.trim().isEmpty()) {
                        nameField.setError("Escribe un nombre para la parada.");
                        return;
                    }
                    float radius;
                    try {
                        radius = Float.parseFloat(inputValue(radiusField));
                        logisticsStore.addStop(
                                name,
                                lastLocationLatitude,
                                lastLocationLongitude,
                                radius
                        );
                        logisticsStore.addOperationEvent(
                                "stop_added",
                                "Parada agregada",
                                name + " · geocerca de " + Math.round(radius) + " m",
                                lastLocationLatitude,
                                lastLocationLongitude,
                                System.currentTimeMillis()
                        );
                        TrackingForegroundService.requestOperationEventSync(this);
                        dialog.dismiss();
                        showScreen(SCREEN_OPERATIONS);
                    } catch (IllegalArgumentException exception) {
                        radiusField.setError("Usa un radio entre 25 y 5000 metros.");
                    } catch (android.database.sqlite.SQLiteException exception) {
                        android.util.Log.e("ZRouterGPS", "Could not save local stop.", exception);
                        Snackbar.make(screenContainer,
                                "No se pudo guardar la parada en el dispositivo.",
                                Snackbar.LENGTH_LONG).show();
                    }
                }));
        dialog.show();
    }

    private void confirmStopDelivery(LocalLogisticsStore.Stop stop) {
        try {
            logisticsStore.confirmStopDelivery(stop, System.currentTimeMillis());
            TrackingForegroundService.requestOperationEventSync(this);
            showScreen(SCREEN_OPERATIONS);
        } catch (android.database.sqlite.SQLiteException exception) {
            android.util.Log.e("ZRouterGPS", "Could not confirm local delivery.", exception);
            Snackbar.make(screenContainer,
                    "No se pudo guardar la confirmación de entrega.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void confirmStopRemoval(LocalLogisticsStore.Stop stop) {
        new MaterialAlertDialogBuilder(this)
                .setMessage("¿Eliminar la parada " + stop.name + "?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Eliminar", (dialog, which) -> {
                    try {
                        logisticsStore.removeStop(stop.id);
                        showScreen(SCREEN_OPERATIONS);
                    } catch (android.database.sqlite.SQLiteException exception) {
                        android.util.Log.e("ZRouterGPS", "Could not remove local stop.", exception);
                        Snackbar.make(screenContainer,
                                "No se pudo eliminar la parada.",
                                Snackbar.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private View buildTripChecklistScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Checklist de viaje", 22, Color.WHITE, true);
        addText(content,
                "Guarda cada revisión localmente para este viaje.",
                13, color(R.color.zrouter_muted), false);
        long checklistId = TrackingPreferences.getTripChecklistId(this);
        Map<String, Boolean> savedItems = logisticsStore.getChecklist(checklistId);
        String[] itemIds = {"vehicle", "cargo", "documents", "tires", "safety"};
        String[] titles = {
                "Vehículo revisado",
                "Carga asegurada",
                "Documentos listos",
                "Neumáticos revisados",
                "Equipo de seguridad"
        };
        String[] descriptions = {
                "Revisar luces, frenos y niveles.",
                "Confirmar distribución y sujeción de la carga.",
                "Verificar licencia, carta porte y documentos.",
                "Revisar presión y estado visible.",
                "Confirmar chaleco, triángulos y botiquín."
        };
        TextView progress = text("", 12, color(R.color.zrouter_cyan), true);
        content.addView(progress, matchWrap());
        int[] checkedCount = {0};
        for (int index = 0; index < itemIds.length; index++) {
            String itemId = itemIds[index];
            boolean checked = Boolean.TRUE.equals(savedItems.get(itemId));
            if (checked) {
                checkedCount[0]++;
            }
            MaterialCardView itemCard = card();
            LinearLayout itemBody = cardBody(itemCard);
            LinearLayout row = horizontalRow();
            LinearLayout itemText = verticalColumn();
            addText(itemText, titles[index], 14, Color.WHITE, true);
            addText(itemText, descriptions[index], 11,
                    color(R.color.zrouter_muted), false);
            row.addView(itemText, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
            ));
            SwitchCompat itemSwitch = new SwitchCompat(this);
            itemSwitch.setChecked(checked);
            itemSwitch.setContentDescription(titles[index]);
            itemSwitch.setOnCheckedChangeListener((button, isChecked) -> {
                logisticsStore.setChecklistItem(checklistId, itemId, isChecked);
                checkedCount[0] += isChecked ? 1 : -1;
                progress.setText("Revisión completada · "
                        + checkedCount[0] + " de " + itemIds.length);
            });
            row.addView(itemSwitch, wrapWrap());
            itemBody.addView(row, matchWrap());
            content.addView(itemCard, matchWrap());
        }
        progress.setText("Revisión completada · "
                + checkedCount[0] + " de " + itemIds.length);
        MaterialButton doneButton = makeButton("Listo", true);
        doneButton.setOnClickListener(view -> {
            if (checkedCount[0] == itemIds.length) {
                boolean hasLocation = hasRecentLocation(5 * 60_000L);
                logisticsStore.addOperationEvent(
                        "checklist_completed",
                        "Checklist completado",
                        "Revisiones pre-viaje completadas.",
                        hasLocation ? lastLocationLatitude : Double.NaN,
                        hasLocation ? lastLocationLongitude : Double.NaN,
                        System.currentTimeMillis()
                );
                TrackingForegroundService.requestOperationEventSync(this);
                Snackbar.make(screenContainer,
                        "Checklist completo. Puedes iniciar el viaje.",
                        Snackbar.LENGTH_SHORT).show();
            }
            showScreen(SCREEN_HOME);
        });
        content.addView(doneButton, matchWrap());
        return wrapScroll(content);
    }

    private void showAddIncidentDialog() {
        LinearLayout form = verticalColumn();
        form.setPadding(dp(8), dp(8), dp(8), 0);
        Spinner incidentType = new Spinner(this);
        String[] incidentTypes = {
                "Retraso",
                "Falla mecánica",
                "Siniestro",
                "Problema con la carga",
                "Otro"
        };
        incidentType.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                incidentTypes
        ));
        form.addView(incidentType, matchWrap());
        TextInputLayout descriptionField = inputField("Descripción", "");
        LinearLayout.LayoutParams descriptionParams = matchWrap();
        descriptionParams.topMargin = dp(8);
        form.addView(descriptionField, descriptionParams);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Registrar incidencia")
                .setMessage("Se guardará en este dispositivo y podrá resolverse desde el historial.")
                .setView(form)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (dialog, which) -> {
                    String description = inputValue(descriptionField);
                    if (description.trim().isEmpty()) {
                        Snackbar.make(screenContainer,
                                "Escribe una descripción para la incidencia.",
                                Snackbar.LENGTH_LONG).show();
                        return;
                    }
                    boolean hasLocation = Double.isFinite(lastLocationLatitude)
                                        && Double.isFinite(lastLocationLongitude)
                                        && hasRecentLocation(5 * 60_000L);
                    double latitude = hasLocation ? lastLocationLatitude : Double.NaN;
                    double longitude = hasLocation ? lastLocationLongitude : Double.NaN;
                    try {
                        long createdAt = System.currentTimeMillis();
                        long incidentId = logisticsStore.addIncident(
                                String.valueOf(incidentType.getSelectedItem()),
                                description,
                                latitude,
                                longitude,
                                createdAt
                        );
                        logisticsStore.addOperationEvent(
                                "incident_created",
                                "Incidencia registrada",
                                String.valueOf(incidentType.getSelectedItem())
                                        + " · " + description,
                                latitude,
                                longitude,
                                createdAt
                        );
                        TrackingForegroundService.requestOperationEventSync(this);
                        Snackbar.make(screenContainer,
                                "Incidencia #" + incidentId + " guardada localmente.",
                                Snackbar.LENGTH_LONG).show();
                        showScreen(SCREEN_REPORTS);
                    } catch (android.database.sqlite.SQLiteException exception) {
                        android.util.Log.e("ZRouterGPS", "Could not save local incident.", exception);
                        Snackbar.make(screenContainer,
                                "No se pudo guardar la incidencia en el dispositivo.",
                                Snackbar.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void resolveIncident(LocalLogisticsStore.Incident incident) {
        try {
            logisticsStore.resolveIncident(incident.id);
            logisticsStore.addOperationEvent(
                    "incident_resolved",
                    "Incidencia resuelta",
                    incident.type + " · " + incident.description,
                    incident.hasLocation ? incident.latitude : Double.NaN,
                    incident.hasLocation ? incident.longitude : Double.NaN,
                    System.currentTimeMillis()
            );
            TrackingForegroundService.requestOperationEventSync(this);
            showScreen(SCREEN_REPORTS);
        } catch (android.database.sqlite.SQLiteException exception) {
            android.util.Log.e("ZRouterGPS", "Could not resolve local incident.", exception);
            Snackbar.make(screenContainer,
                    "No se pudo actualizar la incidencia.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void renderIncidents(LinearLayout parent) {
        List<LocalLogisticsStore.Incident> incidents = logisticsStore.getIncidents(50);
        if (incidents.isEmpty()) {
            addText(parent, "No hay incidencias registradas.",
                    12, color(R.color.zrouter_muted), false);
            return;
        }
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
        for (LocalLogisticsStore.Incident incident : incidents) {
            LinearLayout row = horizontalRow();
            LinearLayout details = verticalColumn();
            addText(details, incident.type + (incident.resolved ? " · RESUELTA" : " · ABIERTA"),
                    13, incident.resolved
                            ? color(R.color.zrouter_success)
                            : color(R.color.zrouter_cyan),
                    true);
            addText(details, incident.description, 12, Color.WHITE, false);
            String location = incident.hasLocation
                    ? String.format(Locale.getDefault(), "%.5f, %.5f",
                            incident.latitude, incident.longitude)
                    : "Ubicación no disponible";
            addText(details,
                    dateFormat.format(new Date(incident.createdAt)) + " · " + location,
                    10, color(R.color.zrouter_muted), false);
            row.addView(details, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
            ));
            if (!incident.resolved) {
                MaterialButton resolveButton = makeChatActionButton(
                        "Resolver",
                        R.drawable.ic_active,
                        () -> resolveIncident(incident)
                );
                row.addView(resolveButton, wrapWrap());
            }
            parent.addView(row, matchWrap());
            addDivider(parent);
        }
    }

    private View buildTripDetailsScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Datos del viaje", 22, Color.WHITE, true);
        addText(content, "Combustible, operación y cuenta asociada.",
                13, color(R.color.zrouter_muted), false);

        MaterialCardView fuelCard = card();
        LinearLayout fuelBody = cardBody(fuelCard);
        String savedFuel = TrackingPreferences.getTripFuel(this);
        tripFuelField = inputField(
                "Combustible (%)",
                savedFuel.isEmpty() ? "75" : savedFuel
        );
        tripFuelField.getEditText().setInputType(InputType.TYPE_CLASS_NUMBER);
        fuelBody.addView(iconFieldRow(tripFuelField, R.drawable.ic_fuel), matchWrap());

        FuelTankView fuelTankView = new FuelTankView(this);
        fuelTankView.setLevel(parseFuelPercent(savedFuel));
        LinearLayout.LayoutParams fuelTankParams = matchWrap();
        fuelTankParams.topMargin = dp(10);
        fuelBody.addView(fuelTankView, fuelTankParams);

        SeekBar fuelSeekBar = new SeekBar(this);
        fuelSeekBar.setMax(100);
        fuelSeekBar.setProgress(parseFuelPercent(savedFuel));
        fuelSeekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_cyan)
        ));
        fuelSeekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(
                Color.WHITE
        ));
        fuelSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && tripFuelField.getEditText() != null) {
                    tripFuelField.getEditText().setText(String.valueOf(progress));
                }
                fuelTankView.setLevel(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        LinearLayout.LayoutParams fuelSeekParams = matchWrap();
        fuelSeekParams.topMargin = dp(8);
        fuelBody.addView(fuelSeekBar, fuelSeekParams);
        LinearLayout fuelScale = horizontalRow();
        addText(fuelScale, "0%", 11, color(R.color.zrouter_muted), false);
        TextView fuelMiddle = text("50%", 11, color(R.color.zrouter_muted), false);
        fuelMiddle.setGravity(Gravity.CENTER);
        fuelScale.addView(fuelMiddle, weightedColumn());
        TextView fuelMax = text("100%", 11, color(R.color.zrouter_muted), false);
        fuelMax.setGravity(Gravity.END);
        fuelScale.addView(fuelMax, weightedColumn());
        fuelBody.addView(fuelScale, matchWrap());
        tripFuelField.getEditText().addTextChangedListener(
                new android.text.TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                    }

                    @Override
                    public void onTextChanged(CharSequence text, int start, int before, int count) {
                        int progress = parseFuelPercent(text.toString());
                        if (fuelSeekBar.getProgress() != progress) {
                            fuelSeekBar.setProgress(progress);
                        }
                        fuelTankView.setLevel(progress);
                    }

                    @Override
                    public void afterTextChanged(android.text.Editable editable) {
                    }
                }
        );

        makeCollapsibleSection(fuelBody, "Combustible", R.drawable.ic_fuel, true);
        content.addView(fuelCard, matchWrap());

        MaterialCardView operationCard = card();
        LinearLayout operationBody = cardBody(operationCard);
        selectedTripMode = TrackingPreferences.getTripMode(this);
        selectedTripModes.clear();
        if (!selectedTripMode.trim().isEmpty()) {
            for (String mode : selectedTripMode.split(",")) {
                String normalized = mode.trim();
                if (!normalized.isEmpty()) {
                    selectedTripModes.add(normalized);
                }
            }
        }
        selectedTripMode = String.join(", ", selectedTripModes);
        LinearLayout operationHeading = horizontalRow();
        addText(operationHeading, "Tipo de operación", 11,
                color(R.color.zrouter_muted), false);
        TextView selectedModeBadge = pill(selectedTripMode.isEmpty()
                ? "Ninguna" : selectedTripMode,
                color(R.color.zrouter_cyan));
        selectedModeBadge.setGravity(Gravity.END);
        operationHeading.addView(selectedModeBadge, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        operationBody.addView(operationHeading, matchWrap());
        LinearLayout modeGrid = verticalColumn();
        String[] modes = {"Carga", "Descarga", "Reparación", "Incidencia"};
        String[] modeDescriptions = {
                "Producto que se recoge, entrega o transporta.",
                "Producto que se deja en destino o punto de entrega.",
                "Unidad en mantenimiento o reparación.",
                "Evento, falla o situación que requiere atención."
        };
        int[] modeIcons = {
                R.drawable.ic_cargo,
                R.drawable.ic_download,
                R.drawable.ic_build,
                R.drawable.ic_warning
        };
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            MaterialCardView toggleCard = card();
            toggleCard.setRadius(dp(18));
            toggleCard.setCardElevation(dp(5));
            toggleCard.setStrokeWidth(dp(1));
            toggleCard.setMinimumHeight(dp(82));
            toggleCard.setMaxCardElevation(dp(5));
            toggleCard.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(82)
            ));
            toggleCard.setClickable(true);
            toggleCard.setFocusable(true);
            LinearLayout toggleBody = cardBody(toggleCard);
            toggleBody.setOrientation(LinearLayout.HORIZONTAL);
            toggleBody.setPadding(dp(12), dp(10), dp(12), dp(10));
            toggleBody.setGravity(Gravity.CENTER_VERTICAL);
            toggleBody.setMinimumHeight(dp(82));
            toggleBody.setLayoutParams(new MaterialCardView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(82)
            ));
            ImageView icon = new ImageView(this);
            icon.setImageResource(modeIcons[i]);
            icon.setColorFilter(color(R.color.zrouter_cyan));
            toggleBody.addView(icon, new LinearLayout.LayoutParams(dp(30), dp(30)));
            LinearLayout modeText = verticalColumn();
            modeText.setPadding(dp(10), 0, dp(8), 0);
            TextView label = text(mode, 13, Color.WHITE, true);
            modeText.addView(label, matchWrap());
            TextView description = text(modeDescriptions[i], 10,
                    color(R.color.zrouter_muted), false);
            description.setMaxLines(2);
            description.setEllipsize(TextUtils.TruncateAt.END);
            modeText.addView(description, matchWrap());
            LinearLayout statusRow = horizontalRow();
            statusRow.setGravity(Gravity.CENTER_VERTICAL);
            ImageView statusIcon = new ImageView(this);
            statusIcon.setImageResource(R.drawable.ic_inactive);
            statusIcon.setColorFilter(color(R.color.zrouter_muted));
            statusRow.addView(statusIcon, new LinearLayout.LayoutParams(dp(14), dp(14)));
            TextView statusLabel = text("INACTIVO", 9,
                    color(R.color.zrouter_muted), true);
            statusLabel.setPadding(dp(5), 0, 0, 0);
            statusRow.addView(statusLabel, wrapWrap());
            modeText.addView(statusRow, matchWrap());
            toggleBody.addView(modeText, new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1
            ));
            SwitchCompat operationSwitch = new SwitchCompat(this);
            operationSwitch.setChecked(selectedTripModes.contains(mode));
            operationSwitch.setOnCheckedChangeListener((button, checked) -> {
                if (checked) {
                    selectedTripModes.add(mode);
                } else {
                    selectedTripModes.remove(mode);
                }
                selectedTripMode = String.join(", ", selectedTripModes);
                selectedModeBadge.setText(selectedTripMode.isEmpty()
                        ? "Ninguna" : selectedTripMode);
                updateOperationToggleCard(
                        toggleCard,
                        icon,
                        label,
                        description,
                        statusIcon,
                        statusLabel,
                        checked
                );
            });
            toggleBody.addView(operationSwitch, wrapWrap());
            toggleCard.setOnClickListener(view -> {
                operationSwitch.setChecked(!operationSwitch.isChecked());
                view.setPressed(true);
                view.post(() -> view.setPressed(false));
            });
            updateOperationToggleCard(
                    toggleCard,
                    icon,
                    label,
                    description,
                    statusIcon,
                    statusLabel,
                    selectedTripModes.contains(mode)
            );
            modeGrid.addView(toggleCard, matchWrap());
        }
        operationBody.addView(modeGrid, matchWrap());
        makeCollapsibleSection(operationBody, "Tipo de operación",
                R.drawable.ic_cargo, true);
        content.addView(operationCard, matchWrap());

        MaterialCardView accountCard = card();
        LinearLayout accountBody = cardBody(accountCard);
        tripLoadDetailField = inputField(
                "Cuenta de carga/descarga",
                TrackingPreferences.getTripLoadDetail(this)
        );
        accountBody.addView(iconFieldRow(tripLoadDetailField, R.drawable.ic_account),
                matchWrap());
        tripIncidentField = inputField(
                "Incidencia / reparación",
                TrackingPreferences.getTripIncident(this)
        );
        accountBody.addView(iconFieldRow(tripIncidentField, R.drawable.ic_warning),
                matchWrap());
        makeCollapsibleSection(accountBody, "Cuenta e incidencia",
                R.drawable.ic_account, false);
        content.addView(accountCard, matchWrap());

        MaterialButton saveButton = makeButton("Guardar datos del viaje", true);
        saveButton.setIconResource(R.drawable.ic_arrow_forward);
        saveButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        saveButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        saveButton.setIconPadding(dp(8));
        saveButton.setCornerRadius(dp(18));
        saveButton.setElevation(dp(10));
        saveButton.setOnClickListener(view -> {
            saveTripDetailsFields();
            Snackbar.make(screenContainer, "Datos del viaje guardados.",
                    Snackbar.LENGTH_SHORT).show();
            showScreen(SCREEN_HOME);
        });
        LinearLayout.LayoutParams saveParams = matchWrap();
        saveParams.topMargin = dp(12);
        content.addView(saveButton, saveParams);
        return wrapScroll(content);
    }

    private void makeCollapsibleSection(
            LinearLayout body,
            String title,
            int iconResource,
            boolean initiallyExpanded
    ) {
        LinearLayout header = horizontalRow();
        header.setClickable(true);
        header.setFocusable(true);
        header.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                        adjustAlpha(color(R.color.zrouter_cyan), 0.18f)
                ),
                null,
                null
        ));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        header.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));

        TextView titleView = text(title, 15, Color.WHITE, true);
        titleView.setPadding(dp(10), 0, 0, 0);
        header.addView(titleView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));

        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(R.drawable.ic_expand_more);
        expandIcon.setColorFilter(color(R.color.zrouter_cyan));
        header.addView(expandIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        body.addView(header, 0);

        for (int i = 1; i < body.getChildCount(); i++) {
            body.getChildAt(i).setVisibility(initiallyExpanded
                    ? View.VISIBLE : View.GONE);
        }
        expandIcon.setRotation(initiallyExpanded ? 180f : 0f);
        header.setContentDescription((initiallyExpanded ? "Ocultar " : "Mostrar ") + title);
        header.setOnClickListener(view -> {
            boolean expanded = body.getChildAt(1).getVisibility() == View.VISIBLE;
            for (int i = 1; i < body.getChildCount(); i++) {
                animateVisibility(body.getChildAt(i), !expanded);
            }
            expandIcon.setRotation(expanded ? 0f : 180f);
            header.setContentDescription((expanded ? "Mostrar " : "Ocultar ") + title);
        });
    }

    private MaterialButton operationModeButton(String label, int iconResource) {
        MaterialButton button = makeButton(label, false);
        button.setTextSize(13);
        button.setTextColor(color(R.color.zrouter_cyan));
        button.setMinimumHeight(dp(66));
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_cyan)
        ));
        button.setIconSize(dp(28));
        button.setIconPadding(dp(10));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setCornerRadius(dp(20));
        button.setStrokeWidth(dp(1));
        button.setElevation(dp(7));
        button.setTranslationZ(dp(3));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_surface_alt)
        ));
        applyPressAnimation(button);
        return button;
    }

    private void updateOperationToggleCard(
            MaterialCardView card,
            ImageView icon,
            TextView label,
            TextView description,
            ImageView statusIcon,
            TextView statusLabel,
            boolean active
    ) {
        card.setCardBackgroundColor(color(active
                ? R.color.zrouter_violet : R.color.zrouter_surface_alt));
        card.setStrokeColor(color(active
                ? R.color.zrouter_cyan : R.color.zrouter_violet));
        card.setStrokeWidth(active ? dp(2) : dp(1));
        card.setCardElevation(dp(5));
        card.setMaxCardElevation(dp(5));
        card.setTranslationZ(active ? dp(2) : 0f);
        icon.setColorFilter(active ? Color.WHITE : color(R.color.zrouter_cyan));
        label.setTextColor(active ? Color.WHITE : color(R.color.zrouter_cyan));
        description.setTextColor(active
                ? adjustAlpha(Color.WHITE, 0.78f)
                : color(R.color.zrouter_muted));
        statusIcon.setImageResource(active ? R.drawable.ic_active : R.drawable.ic_inactive);
        statusIcon.setColorFilter(active
                ? color(R.color.zrouter_cyan)
                : color(R.color.zrouter_muted));
        statusLabel.setText(active ? "ACTIVO" : "INACTIVO");
        statusLabel.setTextColor(active
                ? color(R.color.zrouter_cyan)
                : color(R.color.zrouter_muted));
    }

    private int parseFuelPercent(String value) {
        try {
            return Math.max(0, Math.min(100, Integer.parseInt(value.trim())));
        } catch (NumberFormatException exception) {
            return 75;
        }
    }

    private LinearLayout iconFieldRow(TextInputLayout field, int iconResource) {
        LinearLayout row = horizontalRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        field.setLayoutParams(weightedColumn());
        LinearLayout.LayoutParams fieldParams = weightedColumn();
        fieldParams.setMarginStart(dp(10));
        field.setLayoutParams(fieldParams);
        row.addView(field, fieldParams);
        return row;
    }

    private View buildUnitDetailsScreen() {
        LinearLayout content = verticalPage();

        MaterialCardView introCard = card();
        introCard.setCardBackgroundColor(color(R.color.zrouter_surface_alt));
        introCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_violet), 0.45f));
        introCard.setCardElevation(dp(6));
        LinearLayout introBody = cardBody(introCard);
        LinearLayout titleRow = horizontalRow();
        ImageView unitIcon = new ImageView(this);
        unitIcon.setImageResource(R.drawable.ic_nav_truck);
        unitIcon.setColorFilter(Color.WHITE);
        unitIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable unitIconBackground = new GradientDrawable();
        unitIconBackground.setShape(GradientDrawable.OVAL);
        unitIconBackground.setColor(color(R.color.zrouter_violet));
        unitIcon.setBackground(unitIconBackground);
        titleRow.addView(unitIcon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = text("Unidad y acompañantes", 18, Color.WHITE, true);
        LinearLayout.LayoutParams titleParams = weightedColumn();
        titleParams.setMarginStart(dp(12));
        titleRow.addView(title, titleParams);
        introBody.addView(titleRow, matchWrap());

        LinearLayout descriptionRow = horizontalRow();
        ImageView companionsIcon = new ImageView(this);
        companionsIcon.setImageResource(R.drawable.ic_account);
        companionsIcon.setColorFilter(color(R.color.zrouter_cyan));
        LinearLayout.LayoutParams companionsIconParams = new LinearLayout.LayoutParams(
                dp(18), dp(18)
        );
        companionsIconParams.setMarginStart(dp(3));
        companionsIconParams.setMarginEnd(dp(10));
        descriptionRow.addView(companionsIcon, companionsIconParams);
        TextView description = text(
                "Identificación de la unidad y personas que acompañan.",
                12,
                color(R.color.zrouter_muted),
                false
        );
        descriptionRow.addView(description, weightedColumn());
        LinearLayout.LayoutParams descriptionRowParams = matchWrap();
        descriptionRowParams.topMargin = dp(12);
        introBody.addView(descriptionRow, descriptionRowParams);
        content.addView(introCard, matchWrap());

        LinearLayout unitBadge = horizontalRow();
        unitBadge.setPadding(dp(11), dp(7), dp(13), dp(7));
        GradientDrawable unitBadgeBackground = new GradientDrawable();
        unitBadgeBackground.setColor(adjustAlpha(color(R.color.zrouter_violet), 0.12f));
        unitBadgeBackground.setCornerRadius(dp(30));
        unitBadgeBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.45f)
        );
        unitBadge.setBackground(unitBadgeBackground);
        ImageView unitBadgeIcon = new ImageView(this);
        unitBadgeIcon.setImageResource(R.drawable.ic_device_phone);
        unitBadgeIcon.setColorFilter(color(R.color.zrouter_violet));
        unitBadge.addView(unitBadgeIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView unitBadgeLabel = text("DATOS DE LA UNIDAD", 11,
                color(R.color.zrouter_violet), true);
        LinearLayout.LayoutParams unitBadgeLabelParams = wrapWrap();
        unitBadgeLabelParams.setMarginStart(dp(7));
        unitBadge.addView(unitBadgeLabel, unitBadgeLabelParams);
        LinearLayout.LayoutParams unitBadgeParams = wrapWrap();
        unitBadgeParams.topMargin = dp(10);
        unitBadgeParams.bottomMargin = dp(12);
        content.addView(unitBadge, unitBadgeParams);

        unitNumberField = inputField(
                "Número de unidad",
                TrackingPreferences.getUnitNumber(this)
        );
        content.addView(unitDialogCard(
                "Número de unidad",
                "Identificador interno de la unidad.",
                R.drawable.ic_device_id,
                unitNumberField,
                "Ingresa el número de unidad"
        ), matchWrap());

        unitPlateField = inputField("Placas", TrackingPreferences.getUnitPlate(this));
        content.addView(unitDialogCard(
                "Placas",
                "Matrícula visible del vehículo.",
                R.drawable.ic_device_phone,
                unitPlateField,
                "Ingresa las placas"
        ), matchWrap());

        unitTypeField = unitTypeDropdownField(
                "Tipo de unidad",
                TrackingPreferences.getUnitType(this)
        );
        content.addView(unitCollapsibleCard(
                "Tipo de unidad",
                "Clasificación del vehículo.",
                R.drawable.ic_nav_truck,
                unitTypeField
        ), matchWrap());

        tripCompanionsField = inputField(
                "Acompañantes (nombres separados por comas)",
                TrackingPreferences.getTripCompanions(this)
        );
        content.addView(unitDialogCard(
                "Acompañantes",
                "Personas que viajan con el operador.",
                R.drawable.ic_account,
                tripCompanionsField,
                "Ingresa los acompañantes"
        ), matchWrap());

        content.addView(buildCustodySection(), matchWrap());

        MaterialButton saveButton = makeButton("Guardar datos de unidad", true);
        saveButton.setIconResource(R.drawable.ic_arrow_forward);
        saveButton.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        saveButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        saveButton.setIconPadding(dp(8));
        saveButton.setCornerRadius(dp(18));
        saveButton.setElevation(dp(10));
        saveButton.setOnClickListener(view -> {
            saveUnitDetailsFields();
            Snackbar.make(screenContainer, "Datos de unidad guardados.",
                    Snackbar.LENGTH_SHORT).show();
            showScreen(SCREEN_HOME);
        });
        LinearLayout.LayoutParams saveParams = matchWrap();
        saveParams.topMargin = dp(12);
        content.addView(saveButton, saveParams);
        return wrapScroll(content);
    }

    private View buildCustodySection() {
        LinearLayout section = verticalColumn();

        MaterialCardView headerCard = card();
        headerCard.setCardBackgroundColor(color(R.color.zrouter_surface_alt));
        headerCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_violet), 0.45f));
        LinearLayout headerBody = cardBody(headerCard);
        LinearLayout header = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_account);
        icon.setColorFilter(Color.WHITE);
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_violet));
        icon.setBackground(iconBackground);
        header.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout headerText = verticalColumn();
        headerText.setPadding(dp(10), 0, 0, 0);
        addText(headerText, "Custodia", 16, Color.WHITE, true);
        addText(headerText, "Información individual de cada custodio.",
                11, color(R.color.zrouter_muted), false);
        header.addView(headerText, weightedColumn());
        headerBody.addView(header, matchWrap());
        section.addView(headerCard, matchWrap());

        custodianListContainer = verticalColumn();
        LinearLayout.LayoutParams listParams = matchWrap();
        listParams.topMargin = dp(8);
        section.addView(custodianListContainer, listParams);
        renderCustodianCards();

        MaterialButton addButton = makeButton("Agregar custodio", false);
        addButton.setIconResource(R.drawable.ic_account);
        addButton.setIconTint(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        addButton.setOnClickListener(view -> showCustodianDialog(-1, null));
        LinearLayout.LayoutParams addParams = matchWrap();
        addParams.topMargin = dp(4);
        addParams.bottomMargin = dp(14);
        section.addView(addButton, addParams);
        return section;
    }

    private void renderCustodianCards() {
        if (custodianListContainer == null) {
            return;
        }
        custodianListContainer.removeAllViews();
        List<TrackingPreferences.Custodian> custodians =
                TrackingPreferences.getCustodians(this);
        if (custodians.isEmpty()) {
            TextView emptyState = text(
                    "Aún no agregas custodios.",
                    12,
                    color(R.color.zrouter_muted),
                    false
            );
            emptyState.setPadding(dp(4), dp(8), dp(4), dp(8));
            custodianListContainer.addView(emptyState, matchWrap());
            return;
        }

        for (int index = 0; index < custodians.size(); index++) {
            TrackingPreferences.Custodian custodian = custodians.get(index);
            final int custodianIndex = index;
            MaterialCardView itemCard = card();
            itemCard.setCardBackgroundColor(color(R.color.zrouter_surface));
            itemCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_violet), 0.3f));
            LinearLayout body = cardBody(itemCard);
            LinearLayout itemHeading = horizontalRow();
            ImageView personIcon = new ImageView(this);
            personIcon.setImageResource(R.drawable.ic_account);
            personIcon.setColorFilter(color(R.color.zrouter_cyan));
            itemHeading.addView(personIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView name = text(
                    custodian.fullName().isEmpty()
                            ? "Custodio " + (index + 1)
                            : custodian.fullName(),
                    14,
                    Color.WHITE,
                    true
            );
            LinearLayout.LayoutParams nameParams = weightedColumn();
            nameParams.setMarginStart(dp(8));
            itemHeading.addView(name, nameParams);
            TextView weaponBadge = pill(
                    custodian.carriesWeapon ? "PORTA ARMA" : "SIN ARMA",
                    custodian.carriesWeapon
                            ? color(R.color.zrouter_error)
                            : color(R.color.zrouter_success)
            );
            itemHeading.addView(weaponBadge, wrapWrap());
            body.addView(itemHeading, matchWrap());

            addCustodianDetailRow(body, R.drawable.ic_trip_timer,
                    "Edad", custodian.age);
            addCustodianDetailRow(body, R.drawable.ic_device_id,
                    "Cartilla militar", custodian.militaryId);
            addCustodianDetailRow(body, R.drawable.ic_account,
                    "Correo", custodian.email);
            addCustodianDetailRow(body, R.drawable.ic_device_phone,
                    "Teléfono", custodian.phone);
            addCustodianDetailRow(body, R.drawable.ic_warning,
                    "Unidad médica", custodian.medicalUnit);
            itemCard.setClickable(true);
            itemCard.setFocusable(true);
            itemCard.setOnClickListener(view ->
                    showCustodianDialog(custodianIndex, custodian));
            applyPressAnimation(itemCard);
            custodianListContainer.addView(itemCard, matchWrap());
        }
    }

    private void addCustodianDetailRow(
            LinearLayout parent,
            int iconResource,
            String label,
            String value
    ) {
        LinearLayout row = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_muted));
        row.addView(icon, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView detail = text(
                label + ": " + (value.isEmpty() ? "No indicado" : value),
                11,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams detailParams = weightedColumn();
        detailParams.setMarginStart(dp(8));
        row.addView(detail, detailParams);
        LinearLayout.LayoutParams rowParams = matchWrap();
        rowParams.topMargin = dp(7);
        parent.addView(row, rowParams);
    }

    private TextInputLayout custodianInputField(
            String hint,
            String value,
            int inputType,
            int iconResource
    ) {
        TextInputLayout field = inputField(hint, value);
        field.setStartIconDrawable(iconResource);
        field.setStartIconTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        EditText editText = field.getEditText();
        if (editText != null) {
            editText.setInputType(inputType);
        }
        return field;
    }

    private void showCustodianDialog(
            int editIndex,
            TrackingPreferences.Custodian existing
    ) {
        boolean editing = existing != null;
        TextInputLayout firstName = custodianInputField(
                "Nombre",
                editing ? existing.firstName : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                R.drawable.ic_account
        );
        TextInputLayout lastName = custodianInputField(
                "Apellido",
                editing ? existing.lastName : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                R.drawable.ic_account
        );
        TextInputLayout age = custodianInputField(
                "Edad",
                editing ? existing.age : "",
                InputType.TYPE_CLASS_NUMBER,
                R.drawable.ic_trip_timer
        );
        TextInputLayout militaryId = custodianInputField(
                "Número de cartilla militar",
                editing ? existing.militaryId : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS,
                R.drawable.ic_device_id
        );
        TextInputLayout email = custodianInputField(
                "Correo electrónico",
                editing ? existing.email : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                R.drawable.ic_account
        );
        TextInputLayout phone = custodianInputField(
                "Número de teléfono",
                editing ? existing.phone : "",
                InputType.TYPE_CLASS_PHONE,
                R.drawable.ic_device_phone
        );
        TextInputLayout medicalUnit = custodianInputField(
                "Unidad médica",
                editing ? existing.medicalUnit : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                R.drawable.ic_warning
        );

        LinearLayout content = verticalColumn();
        content.setPadding(dp(20), dp(20), dp(20), dp(18));
        LinearLayout titleRow = horizontalRow();
        ImageView titleIcon = new ImageView(this);
        titleIcon.setImageResource(R.drawable.ic_account);
        titleIcon.setColorFilter(Color.WHITE);
        titleIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable titleIconBackground = new GradientDrawable();
        titleIconBackground.setShape(GradientDrawable.OVAL);
        titleIconBackground.setColor(color(R.color.zrouter_violet));
        titleIcon.setBackground(titleIconBackground);
        titleRow.addView(titleIcon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout titleText = verticalColumn();
        titleText.setPadding(dp(11), 0, 0, 0);
        addText(titleText, editing ? "EDITAR REGISTRO" : "NUEVO REGISTRO",
                10, color(R.color.zrouter_violet), true);
        titleText.addView(text(editing ? existing.fullName() : "Datos del custodio",
                17, Color.WHITE, true), matchWrap());
        titleRow.addView(titleText, weightedColumn());
        TextView removeAction = null;
        if (editing) {
            removeAction = text("Eliminar", 11, color(R.color.zrouter_error), true);
            removeAction.setPadding(dp(8), dp(8), 0, dp(8));
            titleRow.addView(removeAction, wrapWrap());
        }
        content.addView(titleRow, matchWrap());

        TextView privacyNote = text("La información se guarda en este dispositivo.",
                11, color(R.color.zrouter_muted), false);
        privacyNote.setPadding(0, dp(10), 0, dp(12));
        content.addView(privacyNote, matchWrap());

        LinearLayout fields = verticalColumn();
        LinearLayout nameRow = horizontalRow();
        LinearLayout.LayoutParams firstNameParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
        );
        firstNameParams.setMarginEnd(dp(6));
        nameRow.addView(firstName, firstNameParams);
        LinearLayout.LayoutParams lastNameParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
        );
        lastNameParams.setMarginStart(dp(6));
        nameRow.addView(lastName, lastNameParams);
        fields.addView(nameRow, matchWrap());
        fields.addView(age, matchWrap());
        fields.addView(militaryId, matchWrap());
        fields.addView(email, matchWrap());
        fields.addView(phone, matchWrap());
        fields.addView(medicalUnit, matchWrap());

        ScrollView fieldsScroll = new ScrollView(this);
        fieldsScroll.setFillViewport(false);
        fieldsScroll.setClipToPadding(false);
        fieldsScroll.addView(fields);
        content.addView(fieldsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(285)
        ));

        LinearLayout weaponRow = horizontalRow();
        TextView weaponLabel = text("¿Porta arma?", 13, Color.WHITE, true);
        weaponRow.addView(weaponLabel, weightedColumn());
        SwitchCompat weaponSwitch = new SwitchCompat(this);
        weaponSwitch.setChecked(editing && existing.carriesWeapon);
        weaponSwitch.setThumbTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        weaponSwitch.setTrackTintList(android.content.res.ColorStateList.valueOf(
                adjustAlpha(color(R.color.zrouter_violet), 0.45f)
        ));
        weaponRow.addView(weaponSwitch, wrapWrap());
        LinearLayout.LayoutParams weaponParams = matchWrap();
        weaponParams.topMargin = dp(10);
        weaponParams.bottomMargin = dp(12);
        content.addView(weaponRow, weaponParams);

        LinearLayout actions = horizontalRow();
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        MaterialButton cancelButton = makeButton("Cancelar", false);
        cancelButton.setAllCaps(false);
        MaterialButton saveButton = makeButton("Guardar", true);
        saveButton.setAllCaps(false);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                0, dp(46), 1
        );
        cancelParams.setMarginEnd(dp(8));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, dp(46), 1
        );
        actions.addView(cancelButton, cancelParams);
        actions.addView(saveButton, saveParams);
        content.addView(actions, matchWrap());

        int displayHeightDp = (int) (getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density);
        int formHeightDp = Math.max(150, Math.min(285, displayHeightDp - 265));
        ViewGroup.LayoutParams scrollParams = fieldsScroll.getLayoutParams();
        scrollParams.height = dp(formHeightDp);
        fieldsScroll.setLayoutParams(scrollParams);

        GradientDrawable dialogBackground = new GradientDrawable();
        dialogBackground.setShape(GradientDrawable.RECTANGLE);
        dialogBackground.setColor(color(R.color.zrouter_dialog));
        dialogBackground.setCornerRadius(dp(24));
        dialogBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.7f)
        );
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(
                this,
                R.style.ThemeOverlay_ZRouterGPS_MaterialAlertDialog
        )
                .setBackground(dialogBackground)
                .setView(content, 0, 0, 0, 0)
                .create();
        content.setBackground(dialogBackground);
        cancelButton.setOnClickListener(view -> dialog.dismiss());
        if (removeAction != null) {
            removeAction.setOnClickListener(view -> new MaterialAlertDialogBuilder(
                    this,
                    R.style.ThemeOverlay_ZRouterGPS_MaterialAlertDialog
            )
                    .setTitle("Eliminar custodio")
                    .setMessage("Se eliminará el registro de " + existing.fullName() + ".")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Eliminar", (confirmation, which) -> {
                        List<TrackingPreferences.Custodian> custodians =
                                TrackingPreferences.getCustodians(this);
                        if (editIndex >= 0 && editIndex < custodians.size()) {
                            custodians.remove(editIndex);
                            TrackingPreferences.saveCustodians(this, custodians);
                            renderCustodianCards();
                        }
                        dialog.dismiss();
                    })
                    .show());
        }
        saveButton.setOnClickListener(view -> {
            if (inputValue(firstName).isEmpty()) {
                firstName.setError("Ingresa el nombre");
                return;
            }
            if (inputValue(lastName).isEmpty()) {
                lastName.setError("Ingresa el apellido");
                return;
            }
            firstName.setError(null);
            lastName.setError(null);
            List<TrackingPreferences.Custodian> custodians =
                    TrackingPreferences.getCustodians(this);
            TrackingPreferences.Custodian updated = new TrackingPreferences.Custodian(
                    inputValue(firstName),
                    inputValue(lastName),
                    inputValue(age),
                    inputValue(militaryId),
                    inputValue(email),
                    inputValue(phone),
                    inputValue(medicalUnit),
                    weaponSwitch.isChecked()
            );
            if (editing && editIndex >= 0 && editIndex < custodians.size()) {
                custodians.set(editIndex, updated);
            } else {
                custodians.add(updated);
            }
            TrackingPreferences.saveCustodians(this, custodians);
            renderCustodianCards();
            dialog.dismiss();
        });
        dialog.show();
    }

    private MaterialCardView unitDialogCard(
            String title,
            String description,
            int iconResource,
            TextInputLayout field,
            String dialogHint
    ) {
        MaterialCardView fieldCard = card();
        fieldCard.setCardElevation(dp(8));
        fieldCard.setTranslationZ(dp(3));
        fieldCard.setStrokeWidth(dp(1));
        fieldCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_cyan), 0.55f));
        LinearLayout body = cardBody(fieldCard);

        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout headingText = verticalColumn();
        headingText.setPadding(dp(10), 0, 0, 0);
        addText(headingText, title, 14, Color.WHITE, true);
        addText(headingText, description, 10, color(R.color.zrouter_muted), false);
        heading.addView(headingText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        body.addView(heading, matchWrap());
        TextView valueText = text(inputValue(field).isEmpty()
                ? "Toca para ingresar" : inputValue(field), 12,
                color(R.color.zrouter_cyan), true);
        valueText.setPadding(0, dp(8), 0, 0);
        body.addView(valueText, matchWrap());
        fieldCard.setClickable(true);
        fieldCard.setFocusable(true);
        fieldCard.setOnClickListener(view -> showUnitDialog(
                title,
                description,
                iconResource,
                dialogHint,
                field,
                valueText
        ));
        applyPressAnimation(fieldCard);
        return fieldCard;
    }

    private MaterialCardView unitCollapsibleCard(
            String title,
            String description,
            int iconResource,
            TextInputLayout field
    ) {
        MaterialCardView fieldCard = card();
        fieldCard.setCardElevation(dp(8));
        fieldCard.setTranslationZ(dp(3));
        fieldCard.setStrokeWidth(dp(1));
        fieldCard.setStrokeColor(adjustAlpha(color(R.color.zrouter_cyan), 0.55f));
        LinearLayout body = cardBody(fieldCard);
        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout headingText = verticalColumn();
        headingText.setPadding(dp(10), 0, 0, 0);
        addText(headingText, title, 14, Color.WHITE, true);
        addText(headingText, description, 10, color(R.color.zrouter_muted), false);
        heading.addView(headingText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(R.drawable.ic_expand_more);
        expandIcon.setColorFilter(color(R.color.zrouter_cyan));
        heading.addView(expandIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        body.addView(heading, matchWrap());
        body.addView(field, matchWrap());
        field.setVisibility(View.GONE);
        heading.setClickable(true);
        heading.setFocusable(true);
        heading.setOnClickListener(view -> {
            boolean expanded = field.getVisibility() == View.VISIBLE;
            animateVisibility(field, !expanded);
            expandIcon.setRotation(expanded ? 0f : 180f);
        });
        return fieldCard;
    }

    private void showUnitDialog(
            String title,
            String description,
            int iconResource,
            String hint,
            TextInputLayout field,
            TextView valueText
    ) {
        TextInputLayout dialogField = inputField(hint, inputValue(field));

        GradientDrawable dialogBackground = new GradientDrawable();
        dialogBackground.setShape(GradientDrawable.RECTANGLE);
        dialogBackground.setColor(color(R.color.zrouter_dialog));
        dialogBackground.setCornerRadius(dp(24));
        dialogBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.7f)
        );

        LinearLayout content = verticalColumn();
        content.setPadding(dp(20), dp(20), dp(20), dp(18));

        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(Color.WHITE);
        icon.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_violet));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout headingText = verticalColumn();
        headingText.setPadding(dp(12), 0, 0, 0);
        addText(headingText, "EDITAR INFORMACIÓN", 10, color(R.color.zrouter_violet), true);
        TextView titleView = text(title, 18, Color.WHITE, true);
        headingText.addView(titleView, matchWrap());
        heading.addView(headingText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        content.addView(heading, matchWrap());

        TextView descriptionView = text(description, 12, color(R.color.zrouter_muted), false);
        descriptionView.setPadding(0, dp(12), 0, dp(16));
        content.addView(descriptionView, matchWrap());

        GradientDrawable fieldBackground = new GradientDrawable();
        fieldBackground.setShape(GradientDrawable.RECTANGLE);
        fieldBackground.setColor(color(R.color.zrouter_surface_alt));
        fieldBackground.setCornerRadius(dp(16));
        fieldBackground.setStroke(
                dp(1),
                adjustAlpha(color(R.color.zrouter_violet), 0.35f)
        );
        LinearLayout fieldPanel = verticalColumn();
        fieldPanel.setPadding(dp(12), dp(12), dp(12), dp(2));
        fieldPanel.setBackground(fieldBackground);
        fieldPanel.addView(dialogField, matchWrap());
        content.addView(fieldPanel, matchWrap());

        TextView helperText = text("Tus cambios se aplican al guardar.", 11,
                color(R.color.zrouter_muted), false);
        helperText.setPadding(dp(2), dp(10), 0, dp(16));
        content.addView(helperText, matchWrap());

        LinearLayout actions = horizontalRow();
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        MaterialButton cancelButton = makeButton("Cancelar", false);
        cancelButton.setAllCaps(false);
        MaterialButton saveButton = makeButton("Guardar", true);
        saveButton.setAllCaps(false);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                0, dp(46), 1
        );
        cancelParams.setMarginEnd(dp(8));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, dp(46), 1
        );
        actions.addView(cancelButton, cancelParams);
        actions.addView(saveButton, saveParams);
        content.addView(actions, matchWrap());

        androidx.appcompat.app.AlertDialog alertDialog = new MaterialAlertDialogBuilder(
                this,
                R.style.ThemeOverlay_ZRouterGPS_MaterialAlertDialog
        )
                .setBackground(dialogBackground)
                .setView(content, 0, 0, 0, 0)
                .create();
        content.setBackground(dialogBackground);
        cancelButton.setOnClickListener(view -> alertDialog.dismiss());
        saveButton.setOnClickListener(view -> {
            String value = inputValue(dialogField);
            EditText editText = field.getEditText();
            if (editText != null) {
                editText.setText(value);
            }
            valueText.setText(value.isEmpty() ? "Toca para ingresar" : value);
            alertDialog.dismiss();
        });
        alertDialog.show();
    }

    private TextInputLayout unitTypeDropdownField(String hint, String value) {
        TextInputLayout field = new TextInputLayout(this);
        field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        field.setHint(hint);
        field.setBoxStrokeColor(color(R.color.zrouter_violet));
        field.setDefaultHintTextColor(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_muted)
        ));
        field.setEndIconMode(TextInputLayout.END_ICON_DROPDOWN_MENU);

        MaterialAutoCompleteTextView editText = new MaterialAutoCompleteTextView(
                field.getContext()
        );
        editText.setText(value);
        editText.setTextColor(Color.WHITE);
        editText.setHintTextColor(color(R.color.zrouter_muted));
        editText.setSingleLine(true);
        editText.setAdapter(new android.widget.ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                new String[]{
                        "Camión de carga",
                        "Camión caja seca",
                        "Tráiler",
                        "Unidad ligera",
                        "Vehículo de apoyo",
                        "Otro"
                }
        ));
        field.addView(editText, new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(10);
        field.setLayoutParams(params);
        return field;
    }

    private View buildReportsScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Tablero de operación", 22, Color.WHITE, true);
        addText(content, "Indicadores calculados con los registros de este dispositivo.",
                13, color(R.color.zrouter_muted), false);
        addText(content, "Aún no incluye datos de otros vehículos ni reproducción de ruta GPS.",
                11, color(R.color.zrouter_muted), false);
        addSpace(content, 8);

        List<LocalLogisticsStore.Stop> stops = logisticsStore.getStops();
        int deliveredStops = 0;
        for (LocalLogisticsStore.Stop stop : stops) {
            if (stop.delivered) {
                deliveredStops++;
            }
        }
        int openIncidents = logisticsStore.getIncidentCount(false);
        int pendingSync = logisticsStore.getQueuedLocationCount()
                + logisticsStore.getPendingOperationEventCount();

        LinearLayout kpiRow = horizontalRow();
        kpiRow.addView(kpiCard(
                        "Entregas",
                        deliveredStops + " / " + stops.size(),
                        "Paradas actuales",
                        R.drawable.ic_download
                ),
                weightedColumn());
        kpiRow.addView(kpiCard(
                        "Viajes cerrados",
                        Integer.toString(logisticsStore.getOperationEventCount("trip_finished")),
                        "Registro local",
                        R.drawable.ic_nav_truck
                ),
                weightedColumn());
        content.addView(kpiRow, matchWrap());

        LinearLayout kpiRowTwo = horizontalRow();
        kpiRowTwo.addView(kpiCard(
                        "Incidencias",
                        Integer.toString(openIncidents),
                        "Abiertas",
                        R.drawable.ic_warning
                ),
                weightedColumn());
        kpiRowTwo.addView(kpiCard(
                        "Pendientes",
                        Integer.toString(pendingSync),
                        "Por sincronizar",
                        R.drawable.ic_nav_map
                ),
                weightedColumn());
        content.addView(kpiRowTwo, matchWrap());

        MaterialCardView activityCard = card();
        LinearLayout activityBody = cardBody(activityCard);
        addText(activityBody, "Actividad local", 16, Color.WHITE, true);
        addText(activityBody, "Eventos registrados · últimos 7 días",
                11, color(R.color.zrouter_muted), false);
        Calendar firstDay = Calendar.getInstance();
        firstDay.set(Calendar.HOUR_OF_DAY, 0);
        firstDay.set(Calendar.MINUTE, 0);
        firstDay.set(Calendar.SECOND, 0);
        firstDay.set(Calendar.MILLISECOND, 0);
        firstDay.add(Calendar.DAY_OF_YEAR, -6);
        float[] dailyEventCounts = new float[7];
        String[] dayLabels = new String[7];
        int totalWeekEvents = 0;
        Calendar bucketStart = (Calendar) firstDay.clone();
        SimpleDateFormat dayLabelFormat = new SimpleDateFormat("EE", Locale.getDefault());
        for (int day = 0; day < dailyEventCounts.length; day++) {
            long start = bucketStart.getTimeInMillis();
            dayLabels[day] = dayLabelFormat.format(bucketStart.getTime());
            bucketStart.add(Calendar.DAY_OF_YEAR, 1);
            long end = bucketStart.getTimeInMillis();
            int count = logisticsStore.getOperationEventCountBetween(start, end);
            dailyEventCounts[day] = count;
            totalWeekEvents += count;
        }
        BarChartView barChart = new BarChartView(this);
        barChart.setValues(dailyEventCounts);
        barChart.setLabels(dayLabels);
        activityBody.addView(barChart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(190)
        ));
        if (totalWeekEvents == 0) {
            addText(activityBody, "Todavía no hay eventos registrados esta semana.",
                    11, color(R.color.zrouter_muted), false);
        }
        content.addView(activityCard, matchWrap());

        MaterialCardView statusCard = card();
        LinearLayout statusBody = cardBody(statusCard);
        addText(statusBody, "Estado de esta unidad", 16, Color.WHITE, true);
        String unitName = TrackingPreferences.getUnitNumber(this).trim();
        if (unitName.isEmpty()) {
            unitName = TrackingPreferences.getOperatorUnit(this).trim();
        }
        addText(statusBody,
                unitName.isEmpty() ? "Unidad sin identificar" : "Unidad · " + unitName,
                12, color(R.color.zrouter_muted), false);
        addText(statusBody,
                TrackingPreferences.getActiveTripStartedAt(this) > 0
                        ? "Viaje en curso · " + trackingStatus
                        : "Sin viaje activo · " + trackingStatus,
                13, Color.WHITE, true);
        MaterialButton historyButton = makeChatActionButton(
                "Historial de viajes",
                R.drawable.ic_trip_schedule,
                () -> showScreen(SCREEN_TRIP_HISTORY)
        );
        LinearLayout.LayoutParams historyButtonParams = matchWrap();
        historyButtonParams.topMargin = dp(8);
        statusBody.addView(historyButton, historyButtonParams);
        content.addView(statusCard, matchWrap());

        MaterialCardView incidentsCard = card();
        LinearLayout incidentsBody = cardBody(incidentsCard);
        LinearLayout incidentsHeading = horizontalRow();
        TextView incidentsTitle = text("Incidencias locales", 16, Color.WHITE, true);
        incidentsHeading.addView(incidentsTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1
        ));
        MaterialButton addIncidentButton = makeChatActionButton(
                "Registrar",
                R.drawable.ic_warning,
                this::showAddIncidentDialog
        );
        incidentsHeading.addView(addIncidentButton, wrapWrap());
        incidentsBody.addView(incidentsHeading, matchWrap());
        renderIncidents(incidentsBody);
        content.addView(incidentsCard, matchWrap());

        MaterialCardView logCard = card();
        LinearLayout logBody = cardBody(logCard);
        addText(logBody, "Historial de eventos en este dispositivo", 16, Color.WHITE, true);
        List<LocalLogisticsStore.OperationEvent> events = logisticsStore.getOperationEvents(30);
        if (events.isEmpty()) {
            addText(logBody, "Los eventos de viajes, paradas, checklist e incidencias aparecerán aquí.",
                    12, color(R.color.zrouter_muted), false);
        } else {
            SimpleDateFormat eventDateFormat = new SimpleDateFormat(
                    "dd/MM HH:mm:ss",
                    Locale.getDefault()
            );
            for (LocalLogisticsStore.OperationEvent event : events) {
                addReportLog(
                        logBody,
                        eventDateFormat.format(new Date(event.createdAt)),
                        event.title,
                        event.detail + (event.synced
                                ? " · Sincronizado"
                                : " · Pendiente de confirmación del servidor")
                );
            }
        }
        content.addView(logCard, matchWrap());
        return wrapScroll(content);
    }

    private View buildTripHistoryScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Historial de viajes", 22, Color.WHITE, true);
        addText(content,
                "Inicios, cierres y duración guardados localmente. El trazado GPS detallado no se conserva todavía.",
                12, color(R.color.zrouter_muted), false);
        addSpace(content, 8);

        List<LocalLogisticsStore.OperationEvent> events = logisticsStore.getTripEvents(500);
        List<TripHistoryEntry> trips = new ArrayList<>();
        LocalLogisticsStore.OperationEvent pendingStart = null;
        for (int index = events.size() - 1; index >= 0; index--) {
            LocalLogisticsStore.OperationEvent event = events.get(index);
            if ("trip_started".equals(event.type)) {
                if (pendingStart != null) {
                    trips.add(new TripHistoryEntry(pendingStart, null));
                }
                pendingStart = event;
            } else if ("trip_finished".equals(event.type)) {
                trips.add(new TripHistoryEntry(pendingStart, event));
                pendingStart = null;
            }
        }
        if (pendingStart != null) {
            trips.add(new TripHistoryEntry(pendingStart, null));
        }

        long activeTripStartedAt = TrackingPreferences.getActiveTripStartedAt(this);
        boolean activeTripInHistory = false;
        if (activeTripStartedAt > 0) {
            for (int index = trips.size() - 1; index >= 0; index--) {
                TripHistoryEntry trip = trips.get(index);
                if (trip.started != null && trip.started.createdAt == activeTripStartedAt) {
                    activeTripInHistory = true;
                    break;
                }
            }
            if (!activeTripInHistory) {
                addTripHistoryCard(content, null, null, activeTripStartedAt);
            }
        }

        if (trips.isEmpty() && !activeTripInHistory && activeTripStartedAt <= 0) {
            addText(content, "Todavía no hay viajes registrados. Inicia un viaje para crear historial.",
                    13, color(R.color.zrouter_muted), false);
        } else {
            for (int index = trips.size() - 1; index >= 0; index--) {
                TripHistoryEntry trip = trips.get(index);
                addTripHistoryCard(
                        content,
                        trip.started,
                        trip.finished,
                        trip.timestamp()
                );
            }
        }

        MaterialButton reportsButton = makeChatActionButton(
                "Volver al tablero",
                R.drawable.ic_nav_map,
                () -> showScreen(SCREEN_REPORTS)
        );
        LinearLayout.LayoutParams reportsButtonParams = matchWrap();
        reportsButtonParams.topMargin = dp(8);
        content.addView(reportsButton, reportsButtonParams);
        return wrapScroll(content);
    }

    private void addTripHistoryCard(
            LinearLayout parent,
            LocalLogisticsStore.OperationEvent started,
            LocalLogisticsStore.OperationEvent finished,
            long fallbackStartedAt
    ) {
        MaterialCardView tripCard = card();
        LinearLayout tripBody = cardBody(tripCard);
        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_trip_schedule);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        heading.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView title = text("Viaje", 15, Color.WHITE, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        );
        titleParams.setMarginStart(dp(8));
        heading.addView(title, titleParams);

        long activeTripStartedAt = TrackingPreferences.getActiveTripStartedAt(this);
        boolean active = started != null && started.createdAt == activeTripStartedAt
                || started == null && activeTripStartedAt == fallbackStartedAt;
        String state = active ? "EN CURSO"
                : finished != null ? "FINALIZADO" : "SIN CIERRE";
        heading.addView(pill(
                state,
                color(active || finished != null
                        ? R.color.zrouter_success : R.color.zrouter_muted)
        ), wrapWrap());
        tripBody.addView(heading, matchWrap());

        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "dd MMM yyyy · HH:mm",
                Locale.getDefault()
        );
        long startedAt = started == null ? fallbackStartedAt : started.createdAt;
        if (started == null && finished != null) {
            addText(tripBody, "Fin registrado · "
                            + dateFormat.format(new Date(finished.createdAt)),
                    12, color(R.color.zrouter_muted), false);
            addText(tripBody, "No se encontró el inicio de este viaje.",
                    12, color(R.color.zrouter_muted), false);
        } else {
            addText(tripBody, "Inicio · " + dateFormat.format(new Date(startedAt)),
                    12, color(R.color.zrouter_muted), false);
        }
        if (finished != null && started != null) {
            addText(tripBody, "Fin · " + dateFormat.format(new Date(finished.createdAt)),
                    12, color(R.color.zrouter_muted), false);
            addText(tripBody, "Duración · " + formatTripDuration(
                            Math.max(0, finished.createdAt - startedAt)),
                    13, Color.WHITE, true);
        } else if (finished == null && active) {
            addText(tripBody, "Transcurrido · " + formatTripDuration(
                            Math.max(0, System.currentTimeMillis() - startedAt)),
                    13, Color.WHITE, true);
        } else if (finished == null) {
            addText(tripBody, "No se registró el cierre de este viaje.",
                    12, color(R.color.zrouter_muted), false);
        }
        if (started != null && !started.detail.trim().isEmpty()) {
            addText(tripBody, started.detail, 11, color(R.color.zrouter_muted), false);
        }
        parent.addView(tripCard, matchWrap());
    }

    private String formatTripDuration(long durationMillis) {
        long totalMinutes = durationMillis / 60_000L;
        return String.format(
                Locale.getDefault(),
                "%dh %02dm",
                totalMinutes / 60L,
                totalMinutes % 60L
        );
    }

    private MaterialCardView kpiCard(
            String label,
            String value,
            String detail,
            int iconResource
    ) {
        MaterialCardView card = card();
        card.setCardElevation(dp(9));
        card.setTranslationZ(dp(3));
        LinearLayout body = cardBody(card);
        LinearLayout heading = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView detailView = text(detail, 10, color(R.color.zrouter_muted), false);
        detailView.setGravity(Gravity.END);
        heading.addView(detailView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        body.addView(heading, matchWrap());
        addText(body, value, 22, Color.WHITE, true);
        addText(body, label, 11, color(R.color.zrouter_muted), false);
        return card;
    }

    private void addReportLog(
            LinearLayout parent,
            String time,
            String title,
            String detail
    ) {
        LinearLayout row = horizontalRow();
        row.setPadding(0, dp(8), 0, dp(8));
        TextView timeView = text(time, 11, color(R.color.zrouter_cyan), true);
        timeView.setMinWidth(dp(52));
        row.addView(timeView, wrapWrap());
        LinearLayout details = verticalColumn();
        details.setPadding(dp(10), 0, 0, 0);
        addText(details, title, 13, Color.WHITE, true);
        addText(details, detail, 11, color(R.color.zrouter_muted), false);
        row.addView(details, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        parent.addView(row, matchWrap());
        addDivider(parent);
    }

    private View buildChatScreen() {
        LinearLayout content = verticalColumn();
        content.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout heading = horizontalRow();
        heading.setPadding(dp(10), dp(10), dp(10), dp(10));
        heading.setBackgroundColor(color(R.color.zrouter_surface));
        GradientDrawable headingBackground = new GradientDrawable();
        headingBackground.setColor(color(R.color.zrouter_surface));
        headingBackground.setCornerRadius(dp(18));
        heading.setBackground(headingBackground);
        FrameLayout chatAvatar = createOperatorAvatar("Monitoreo Zrouter", dp(44), true);
        heading.addView(chatAvatar, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout headingText = verticalColumn();
        headingText.setPadding(dp(12), 0, 0, 0);
        addText(headingText, "Chat de operación", 16, Color.WHITE, true);
        LinearLayout statusRow = horizontalRow();
        View statusDot = new View(this);
        GradientDrawable statusDotBackground = new GradientDrawable();
        statusDotBackground.setShape(GradientDrawable.OVAL);
        boolean connected = MobileTelemetryCredentials.hasToken(this);
        statusDotBackground.setColor(color(connected
                ? R.color.zrouter_success : R.color.zrouter_muted));
        statusDot.setBackground(statusDotBackground);
        chatStatusDot = statusDot;
        chatStatusDotBackground = statusDotBackground;
        statusRow.addView(statusDot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        TextView statusText = text(
                connected ? "Conectando a Django…" : "Vincula Django en Perfil",
                11,
                connected ? color(R.color.zrouter_success) : color(R.color.zrouter_muted),
                false
        );
        chatStatusValue = statusText;
        LinearLayout.LayoutParams statusTextParams = wrapWrap();
        statusTextParams.setMarginStart(dp(6));
        statusRow.addView(statusText, statusTextParams);
        headingText.addView(statusRow, matchWrap());
        TextView liveLabel = text("PostgreSQL", 9, color(R.color.zrouter_violet), true);
        liveLabel.setBackground(pillBackground(color(R.color.zrouter_surface_alt)));
        liveLabel.setPadding(dp(8), dp(4), dp(8), dp(4));
        headingText.addView(liveLabel, wrapWrap());
        heading.addView(headingText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        content.addView(heading, matchWrap());

        MaterialCardView messageCard = card();
        LinearLayout messageBody = verticalColumn();
        messageBody.setPadding(dp(8), dp(8), dp(8), dp(8));
        messageCard.setCardBackgroundColor(color(R.color.zrouter_background));
        messageCard.setStrokeWidth(0);
        messageCard.setRadius(dp(18));
        LinearLayout.LayoutParams messageCardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1
        );
        messageCardParams.topMargin = dp(8);
        messageCardParams.bottomMargin = dp(8);
        messageCard.setLayoutParams(messageCardParams);
        chatMessageBody = messageBody;
        ScrollView messageScroll = new ScrollView(this);
        messageScroll.setFillViewport(true);
        messageScroll.setVerticalScrollBarEnabled(false);
        messageScroll.addView(messageBody);
        chatMessageScroll = messageScroll;
        messageCard.addView(messageScroll, new MaterialCardView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        content.addView(messageCard, messageCardParams);
        renderChatMessages();

        MaterialCardView composerCard = card();
        LinearLayout composer = cardBody(composerCard);
        composer.setPadding(dp(10), dp(10), dp(10), dp(10));
        composerCard.setRadius(dp(18));
        addPendingChatAttachments(composer);

        TextInputLayout messageInput = inputField("Escribe un mensaje...", "");
        chatMessageInput = messageInput;
        messageInput.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        EditText messageEditText = messageInput.getEditText();
        if (messageEditText != null) {
            messageEditText.setSingleLine(false);
            messageEditText.setMinLines(1);
            messageEditText.setMaxLines(4);
            messageEditText.setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            );
            messageEditText.setGravity(Gravity.TOP | Gravity.START);
        }
        composer.addView(messageInput, matchWrap());

        LinearLayout actionRow = horizontalRow();
        actionRow.setGravity(Gravity.END);
        actionRow.setPadding(0, dp(8), 0, 0);
        MaterialButton attachmentButton = makeChatActionButton(
                "",
                R.drawable.ic_chat_attach,
                () -> {
                }
        );
        attachmentButton.setContentDescription("Seleccionar archivo");
        attachmentButton.setIconSize(dp(24));
        attachmentButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        attachmentButton.setIconPadding(0);
        attachmentButton.setMinimumWidth(dp(48));
        attachmentButton.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams attachmentParams = wrapWrap();
        attachmentParams.setMarginEnd(dp(8));
        attachmentButton.setOnClickListener(view ->
                showChatAttachmentMenu(attachmentButton)
        );
        actionRow.addView(attachmentButton, attachmentParams);
        MaterialButton sendButton = makeChatActionButton("", R.drawable.ic_chat_send, () ->
                sendChatMessage(messageInput));
        chatSendButton = sendButton;
        sendButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        sendButton.setContentDescription("Enviar mensaje");
        sendButton.setIconSize(dp(24));
        sendButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        sendButton.setIconPadding(0);
        sendButton.setMinimumWidth(dp(48));
        sendButton.setMinimumHeight(dp(48));
        actionRow.addView(sendButton, wrapWrap());
        composer.addView(actionRow, matchWrap());
        TextView attachmentCount = text(
                getResources().getQuantityString(
                        R.plurals.chat_attachment_count,
                        pendingChatAttachments.size(),
                        pendingChatAttachments.size()
                ),
                11,
                color(R.color.zrouter_muted),
                false
        );
        LinearLayout.LayoutParams attachmentCountParams = matchWrap();
        attachmentCountParams.topMargin = dp(6);
        composer.addView(attachmentCount, attachmentCountParams);
        content.addView(composerCard, matchWrap());
        return content;
    }

    private void renderChatMessages() {
        if (chatMessageBody == null) {
            return;
        }
        boolean keepScrollAtBottom = chatMessageScroll == null
                || chatMessageScroll.getChildAt(0) == null
                || chatMessageScroll.getChildAt(0).getHeight()
                - chatMessageScroll.getScrollY()
                <= chatMessageScroll.getHeight() + dp(80);
        chatMessageBody.removeAllViews();
        if (chatMessages.isEmpty()) {
            LinearLayout emptyState = verticalColumn();
            emptyState.setGravity(Gravity.CENTER);
            ImageView emptyIcon = new ImageView(this);
            emptyIcon.setImageResource(R.drawable.ic_nav_chat);
            emptyIcon.setColorFilter(color(R.color.zrouter_violet));
            emptyIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            emptyState.addView(emptyIcon, new LinearLayout.LayoutParams(dp(40), dp(40)));
            addText(emptyState, "Chat listo", 14, Color.WHITE, true);
            addText(emptyState, MobileTelemetryCredentials.hasToken(this)
                            ? "Aún no hay mensajes del equipo."
                            : "Vincula una cuenta Django aprobada desde Perfil para usar el chat.",
                    11, color(R.color.zrouter_muted), false);
            chatMessageBody.addView(emptyState, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        } else {
            for (ChatMessage message : chatMessages) {
                addChatBubble(chatMessageBody, message);
            }
        }
        if (keepScrollAtBottom && chatMessageScroll != null) {
            chatMessageScroll.post(() -> chatMessageScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void setChatStatus(String message, boolean connected) {
        if (chatStatusValue != null) {
            chatStatusValue.setText(message);
            chatStatusValue.setTextColor(color(
                    connected ? R.color.zrouter_success : R.color.zrouter_muted
            ));
        }
        if (chatStatusDotBackground != null) {
            chatStatusDotBackground.setColor(color(
                    connected ? R.color.zrouter_success : R.color.zrouter_muted
            ));
            if (chatStatusDot != null) {
                chatStatusDot.setBackground(chatStatusDotBackground);
            }
        }
    }

    private void initializeChatTextToSpeech() {
        chatTextToSpeech = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || chatTextToSpeech == null) {
                Log.w("ZRouterChat", "Chat text-to-speech is unavailable.");
                return;
            }
            int languageResult = chatTextToSpeech.setLanguage(Locale.forLanguageTag("es-MX"));
            chatTextToSpeechReady = languageResult == TextToSpeech.LANG_AVAILABLE
                    || languageResult == TextToSpeech.LANG_COUNTRY_AVAILABLE
                    || languageResult == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE;
            if (!chatTextToSpeechReady) {
                Log.w("ZRouterChat", "A Spanish text-to-speech voice is unavailable for chat.");
                return;
            }
            while (!pendingChatVoiceMessages.isEmpty()) {
                int result = speakChatText(
                        pendingChatVoiceMessages.removeFirst(),
                        "zrouter_chat_message_" + System.currentTimeMillis()
                );
                if (result != TextToSpeech.SUCCESS) {
                    Log.w("ZRouterChat", "Could not speak a queued chat message.");
                }
            }
        });
    }

    private void announceTeamChatMessage(ChatMessage message) {
        if (message.outgoing) {
            return;
        }
        String text = TrackingPreferences.getChatVoiceMode(this)
                == TrackingPreferences.CHAT_VOICE_READ_MESSAGE
                ? message.sender + ". " + message.text
                : "Tienes un nuevo mensaje de tu organización.";
        if (!chatTextToSpeechReady || chatTextToSpeech == null) {
            if (pendingChatVoiceMessages.size() == 10) {
                pendingChatVoiceMessages.removeFirst();
            }
            pendingChatVoiceMessages.addLast(text);
            Log.i("ZRouterChat", "Queued a chat voice message until text-to-speech is ready.");
            return;
        }
        int result = speakChatText(text, "zrouter_chat_message_" + System.currentTimeMillis());
        if (result != TextToSpeech.SUCCESS) {
            Log.w("ZRouterChat", "Could not speak the incoming chat message.");
        }
    }

    private int speakChatText(String text, String utteranceId) {
        if (!chatTextToSpeechReady || chatTextToSpeech == null) {
            return TextToSpeech.ERROR;
        }
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId);
        params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC);
        return chatTextToSpeech.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId);
    }

    private void synchronizeTeamChat() {
        if (!activityResumed || currentScreen != SCREEN_CHAT || chatSyncInProgress) {
            return;
        }
        chatSyncInProgress = true;
        long afterId = chatLastMessageId;
        boolean voiceCursorInitialized =
                TrackingPreferences.isTeamChatCursorInitialized(this);
        long voiceAfterId = TrackingPreferences.getTeamChatLastMessageId(this);
        chatExecutor.execute(() -> {
            ArrayList<ChatMessage> receivedMessages = new ArrayList<>();
            ArrayList<ChatMessage> voiceMessages = new ArrayList<>();
            long latestId = afterId;
            String failureMessage = null;
            try {
                String endpoint = TrackingPreferences.getEndpoint(this).trim();
                String token = MobileTelemetryCredentials.getToken(this);
                if (endpoint.isEmpty() || token.isEmpty()) {
                    failureMessage = "Vincula una cuenta Django aprobada desde Perfil.";
                } else {
                    JSONObject response = MobileTeamChatClient.fetchMessages(endpoint, token, 0);
                    org.json.JSONArray items = response.optJSONArray("messages");
                    if (items == null) {
                        throw new IOException("Django no devolvió el historial del chat.");
                    }
                    for (int index = 0; index < items.length(); index++) {
                        JSONObject item = items.optJSONObject(index);
                        if (item == null) {
                            continue;
                        }
                        ChatMessage message = chatMessageFromJson(item);
                        receivedMessages.add(message);
                        if (message.id > latestId) {
                            if (voiceCursorInitialized && message.id > voiceAfterId
                                    && !message.outgoing) {
                                voiceMessages.add(message);
                            }
                            latestId = message.id;
                        }
                    }
                    latestId = Math.max(latestId, response.optLong("latest_id", afterId));
                }
            } catch (IOException | JSONException | URISyntaxException
                     | java.security.GeneralSecurityException exception) {
                failureMessage = exception.getMessage() == null
                        ? "No se pudo consultar el chat Django."
                        : exception.getMessage();
            }

            long syncedLatestId = latestId;
            String error = failureMessage;
            runOnUiThread(() -> {
                chatSyncInProgress = false;
                if (isFinishing()) {
                    return;
                }
                if (error != null) {
                    setChatStatus(error, false);
                    return;
                }
                chatMessages.clear();
                chatMessages.addAll(receivedMessages);
                chatLastMessageId = Math.max(chatLastMessageId, syncedLatestId);
                TrackingPreferences.setTeamChatLastMessageId(this, chatLastMessageId);
                for (ChatMessage message : voiceMessages) {
                    announceTeamChatMessage(message);
                }
                while (chatMessages.size() > 100) {
                    chatMessages.remove(0);
                }
                renderChatMessages();
                setChatStatus("Conectado · chat guardado en PostgreSQL", true);
            });
        });
    }

    private ChatMessage chatMessageFromJson(JSONObject item) {
        String text = item.optString("text", "");
        org.json.JSONArray attachments = item.optJSONArray("attachments");
        if (attachments != null && attachments.length() > 0) {
            StringBuilder attachmentNames = new StringBuilder();
            for (int index = 0; index < attachments.length(); index++) {
                JSONObject attachment = attachments.optJSONObject(index);
                if (attachment == null) {
                    continue;
                }
                if (attachmentNames.length() > 0) {
                    attachmentNames.append(", ");
                }
                attachmentNames.append(attachment.optString("name", "Archivo"));
            }
            if (attachmentNames.length() > 0) {
                text = text.isEmpty()
                        ? "Adjuntos: " + attachmentNames
                        : text + "\nAdjuntos: " + attachmentNames;
            }
        }
        return new ChatMessage(
                item.optLong("id", 0),
                item.optString("sender_name", "Equipo"),
                text,
                item.optBoolean("is_own", false),
                item.optBoolean("edited", false)
        );
    }

    private void sendChatMessage(TextInputLayout messageInput) {
        String message = inputValue(messageInput).trim();
        ArrayList<PendingChatAttachment> selectedAttachments =
                new ArrayList<>(pendingChatAttachments);
        if (message.isEmpty() && selectedAttachments.isEmpty()) {
            messageInput.setError("Escribe un mensaje o adjunta un archivo.");
            return;
        }
        if (chatSendInProgress) {
            return;
        }
        chatSendInProgress = true;
        if (chatSendButton != null) {
            chatSendButton.setEnabled(false);
        }
        setChatStatus("Enviando al chat del equipo…", false);

        StringBuilder retrySignatureBuilder = new StringBuilder(message);
        for (PendingChatAttachment attachment : selectedAttachments) {
            retrySignatureBuilder.append('|').append(attachment.displayName);
        }
        String retrySignature = retrySignatureBuilder.toString();
        String eventId = retrySignature.equals(chatRetrySignature)
                && chatRetryEventId != null
                ? chatRetryEventId
                : UUID.randomUUID().toString();

        chatExecutor.execute(() -> {
            ChatMessage sentMessage = null;
            String failureMessage = null;
            try {
                String endpoint = TrackingPreferences.getEndpoint(this).trim();
                String token = MobileTelemetryCredentials.getToken(this);
                if (endpoint.isEmpty() || token.isEmpty()) {
                    throw new IOException("Vincula una cuenta Django aprobada desde Perfil.");
                }
                ArrayList<MobileTeamChatClient.Attachment> uploads =
                        readChatAttachments(selectedAttachments);
                JSONObject response = MobileTeamChatClient.sendMessage(
                        endpoint,
                        token,
                        eventId,
                        message,
                        uploads
                );
                JSONObject serializedMessage = response.optJSONObject("message");
                if (serializedMessage == null) {
                    throw new IOException("Django no devolvió el mensaje guardado.");
                }
                sentMessage = chatMessageFromJson(serializedMessage);
            } catch (IOException | JSONException | URISyntaxException
                     | java.security.GeneralSecurityException exception) {
                failureMessage = exception.getMessage() == null
                        ? "No se pudo enviar el mensaje."
                        : exception.getMessage();
            }

            ChatMessage result = sentMessage;
            String error = failureMessage;
            runOnUiThread(() -> {
                chatSendInProgress = false;
                if (chatSendButton != null) {
                    chatSendButton.setEnabled(true);
                }
                if (isFinishing()) {
                    return;
                }
                if (error != null) {
                    chatRetryEventId = eventId;
                    chatRetrySignature = retrySignature;
                    setChatStatus(error, false);
                    Snackbar.make(screenContainer, error, Snackbar.LENGTH_LONG)
                            .setAction("Perfil", view -> showScreen(SCREEN_PROFILE))
                            .show();
                    return;
                }
                if (result != null) {
                    if (result.id > chatLastMessageId) {
                        chatMessages.add(result);
                        chatLastMessageId = result.id;
                    }
                    TrackingPreferences.setTeamChatLastMessageId(this, chatLastMessageId);
                    while (chatMessages.size() > 100) {
                        chatMessages.remove(0);
                    }
                }
                pendingChatAttachments.removeAll(selectedAttachments);
                if (chatMessageInput != null && chatMessageInput.getEditText() != null
                        && message.equals(inputValue(chatMessageInput).trim())) {
                    chatMessageInput.getEditText().setText("");
                }
                chatRetryEventId = null;
                chatRetrySignature = null;
                renderChatMessages();
                setChatStatus("Mensaje guardado en PostgreSQL.", true);
                if (currentScreen == SCREEN_CHAT && screenContainer != null) {
                    String remainingDraft = chatMessageInput == null
                            ? ""
                            : inputValue(chatMessageInput).trim();
                    showScreen(SCREEN_CHAT);
                    if (chatMessageInput != null && chatMessageInput.getEditText() != null) {
                        chatMessageInput.getEditText().setText(remainingDraft);
                    }
                }
            });
        });
    }

    private ArrayList<MobileTeamChatClient.Attachment> readChatAttachments(
            List<PendingChatAttachment> selectedAttachments
    ) throws IOException {
        if (selectedAttachments.size() > 5) {
            throw new IOException("Puedes adjuntar hasta 5 archivos por mensaje.");
        }
        ArrayList<MobileTeamChatClient.Attachment> uploads = new ArrayList<>();
        for (PendingChatAttachment attachment : selectedAttachments) {
            byte[] content;
            String name = attachment.displayName;
            String contentType = attachment.mimeType;
            if (attachment.uri != null) {
                content = readChatAttachment(attachment.uri);
            } else if (attachment.thumbnail != null) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!attachment.thumbnail.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                    throw new IOException("No se pudo preparar la foto adjunta.");
                }
                content = output.toByteArray();
                contentType = "image/jpeg";
            } else {
                throw new IOException("No se pudo leer uno de los archivos adjuntos.");
            }
            if (content.length > 10 * 1024 * 1024) {
                throw new IOException("Cada archivo debe pesar como máximo 10 MB.");
            }
            name = ensureChatAttachmentExtension(name, contentType);
            uploads.add(new MobileTeamChatClient.Attachment(name, contentType, content));
        }
        return uploads;
    }

    private String ensureChatAttachmentExtension(String name, String contentType) {
        if (name.toLowerCase(Locale.ROOT)
                .matches(".*\\.(jpg|jpeg|png|webp|gif|pdf|docx|xlsx)$")) {
            return name;
        }
        String extension;
        switch (contentType) {
            case "image/jpeg":
                extension = ".jpg";
                break;
            case "image/png":
                extension = ".png";
                break;
            case "image/webp":
                extension = ".webp";
                break;
            case "image/gif":
                extension = ".gif";
                break;
            case "application/pdf":
                extension = ".pdf";
                break;
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document":
                extension = ".docx";
                break;
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":
                extension = ".xlsx";
                break;
            default:
                return name;
        }
        return name + extension;
    }

    private byte[] readChatAttachment(Uri uri) throws IOException {
        try (InputStream input = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) {
                throw new IOException("No se pudo abrir un archivo adjunto.");
            }
            byte[] buffer = new byte[8192];
            int totalBytes = 0;
            int bytesRead;
            while ((bytesRead = input.read(buffer)) != -1) {
                totalBytes += bytesRead;
                if (totalBytes > 10 * 1024 * 1024) {
                    throw new IOException("Cada archivo debe pesar como máximo 10 MB.");
                }
                output.write(buffer, 0, bytesRead);
            }
            return output.toByteArray();
        }
    }

    private void showChatAttachmentMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "Cámara");
        menu.getMenu().add(0, 2, 1, "Galería");
        menu.getMenu().add(0, 3, 2, "Archivos");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                cameraPreviewLauncher.launch(null);
            } else if (item.getItemId() == 2) {
                photoPickerLauncher.launch("image/*");
            } else if (item.getItemId() == 3) {
                filePickerLauncher.launch(new String[]{"*/*"});
            }
            return true;
        });
        menu.show();
    }

    private View chatAttachmentAction(String label, int iconResource, Runnable action) {
        MaterialCardView actionCard = new MaterialCardView(this);
        actionCard.setRadius(dp(12));
        actionCard.setCardElevation(0);
        actionCard.setStrokeWidth(dp(1));
        actionCard.setStrokeColor(color(R.color.zrouter_violet));
        actionCard.setCardBackgroundColor(color(R.color.zrouter_surface_alt));
        actionCard.setRippleColor(android.content.res.ColorStateList.valueOf(
                adjustAlpha(color(R.color.zrouter_cyan), 0.18f)
        ));
        actionCard.setClickable(true);
        actionCard.setFocusable(true);

        LinearLayout actionContent = horizontalRow();
        actionContent.setGravity(Gravity.CENTER_VERTICAL);
        actionContent.setPadding(dp(12), dp(8), dp(12), dp(8));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        actionContent.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));

        TextView title = text(label, 10, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        );
        titleParams.setMarginStart(dp(10));
        actionContent.addView(title, titleParams);
        actionCard.addView(actionContent, new MaterialCardView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
        ));
        actionCard.setMinimumHeight(dp(44));
        actionCard.setContentDescription(label);
        applyPressAnimation(actionCard);
        actionCard.setOnClickListener(view -> action.run());
        return actionCard;
    }

    private MaterialButton makeChatActionButton(String label, int iconResource, Runnable action) {
        MaterialButton button = makeButton(label, false);
        button.setTextSize(11);
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_cyan)));
        button.setIconPadding(dp(5));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private ChipGroup badgeActionGroup() {
        ChipGroup group = new ChipGroup(this);
        group.setSingleLine(false);
        group.setChipSpacingHorizontal(dp(6));
        group.setChipSpacingVertical(dp(4));
        return group;
    }

    private Chip badgeAction(String label, int iconResource, Runnable action) {
        Chip chip = new Chip(this);
        chip.setText(label);
        chip.setTextSize(11);
        chip.setTextColor(Color.WHITE);
        chip.setChipIconResource(iconResource);
        chip.setChipIconVisible(true);
        chip.setChipIconSize(dp(17));
        chip.setChipIconTint(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_cyan)
        ));
        chip.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_surface_alt)
        ));
        chip.setChipStrokeColor(android.content.res.ColorStateList.valueOf(
                adjustAlpha(color(R.color.zrouter_cyan), 0.55f)
        ));
        chip.setChipStrokeWidth(dp(1));
        chip.setRippleColor(android.content.res.ColorStateList.valueOf(
                adjustAlpha(color(R.color.zrouter_cyan), 0.2f)
        ));
        chip.setCheckable(false);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setEnsureMinTouchTargetSize(true);
        chip.setContentDescription(label);
        chip.setOnClickListener(view -> action.run());
        return chip;
    }

    private void addChatBubble(LinearLayout parent, ChatMessage message) {
        LinearLayout row = horizontalRow();
        row.setGravity(message.outgoing ? Gravity.END : Gravity.START);

        FrameLayout avatar = createOperatorAvatar(
                message.outgoing ? displayOperatorName() : message.sender,
                dp(34),
                message.outgoing
        );
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(34), dp(34));
        avatarParams.bottomMargin = dp(10);
        avatarParams.setMarginEnd(dp(7));
        avatarParams.setMarginStart(dp(7));

        LinearLayout bubbleContent = verticalColumn();
        TextView senderLabel = text(
                message.outgoing ? "Tú" : message.sender,
                10,
                color(message.outgoing ? R.color.zrouter_cyan : R.color.zrouter_muted),
                true
        );
        bubbleContent.addView(senderLabel, wrapWrap());

        TextView messageText = text(message.text, 13, Color.WHITE, false);
        messageText.setMaxWidth(dp(250));
        messageText.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable bubbleBackground = new GradientDrawable();
        bubbleBackground.setColor(color(message.outgoing
                ? R.color.zrouter_violet
                : R.color.zrouter_surface_alt));
        bubbleBackground.setCornerRadius(dp(14));
        messageText.setBackground(bubbleBackground);
        LinearLayout.LayoutParams messageParams = wrapWrap();
        messageParams.topMargin = dp(4);
        bubbleContent.addView(messageText, messageParams);
        if (message.edited) {
            TextView editedLabel = text(
                    "Editado",
                    9,
                    color(R.color.zrouter_muted),
                    false
            );
            bubbleContent.addView(editedLabel, wrapWrap());
        }

        LinearLayout.LayoutParams bubbleParams = wrapWrap();
        bubbleParams.bottomMargin = dp(10);
        if (message.outgoing) {
            row.addView(bubbleContent, bubbleParams);
            row.addView(avatar, avatarParams);
        } else {
            row.addView(avatar, avatarParams);
            row.addView(bubbleContent, bubbleParams);
        }
        parent.addView(row, matchWrap());
    }

    private void setupOperatorPhotoPickerLauncher() {
        operatorPhotoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::saveOperatorPhoto
        );
    }

    private void saveOperatorPhoto(Uri uri) {
        if (uri == null) {
            return;
        }
        File photoFile = new File(getFilesDir(), "operator_photo.jpg");
        File temporaryFile = new File(getFilesDir(), "operator_photo.tmp");
        try {
            Bitmap photo = loadImageBitmap(uri, dp(512));
            try (FileOutputStream output = new FileOutputStream(temporaryFile)) {
                if (!photo.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                    throw new IOException("No se pudo comprimir la foto del operador.");
                }
            }
            if (photoFile.exists() && !photoFile.delete()) {
                throw new IOException("No se pudo reemplazar la foto anterior.");
            }
            if (!temporaryFile.renameTo(photoFile)) {
                throw new IOException("No se pudo guardar la foto del operador.");
            }
            if (currentScreen == SCREEN_PROFILE || currentScreen == SCREEN_ACCESS) {
                showScreen(currentScreen);
            }
            Snackbar.make(screenContainer, "Foto del operador guardada.", Snackbar.LENGTH_SHORT).show();
        } catch (IOException exception) {
            Snackbar.make(screenContainer, "No se pudo guardar la foto del operador.",
                    Snackbar.LENGTH_LONG).show();
        } finally {
            if (temporaryFile.exists()) {
                temporaryFile.delete();
            }
        }
    }

    private Bitmap loadOperatorPhoto() {
        File photoFile = new File(getFilesDir(), "operator_photo.jpg");
        return photoFile.exists() ? BitmapFactory.decodeFile(photoFile.getAbsolutePath()) : null;
    }

    private FrameLayout createOperatorAvatar(String name, int size, boolean useSavedPhoto) {
        FrameLayout avatar = new FrameLayout(this);
        avatar.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        avatar.setClipToOutline(true);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{color(R.color.zrouter_violet), color(R.color.zrouter_cyan)}
        );
        background.setShape(GradientDrawable.OVAL);
        avatar.setBackground(background);

        Bitmap photo = useSavedPhoto ? loadOperatorPhoto() : null;
        ImageView photoView = new ImageView(this);
        photoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photoView.setClipToOutline(true);
        photoView.setVisibility(photo == null ? View.GONE : View.VISIBLE);
        if (photo != null) {
            photoView.setImageBitmap(photo);
        }
        avatar.addView(photoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        TextView initialsView = text(initials(name), Math.max(10, size / 3),
                Color.WHITE, true);
        initialsView.setGravity(Gravity.CENTER);
        initialsView.setVisibility(photo == null ? View.VISIBLE : View.GONE);
        avatar.addView(initialsView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        avatar.setContentDescription("Foto del operador " + name);
        return avatar;
    }

    private void setupChatAttachmentLaunchers() {
        cameraPreviewLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicturePreview(),
                bitmap -> {
                    if (bitmap == null) {
                        return;
                    }
                    pendingChatAttachments.add(new PendingChatAttachment(
                            "Foto de cámara",
                            "image/jpeg",
                            null,
                            bitmap
                    ));
                    showScreen(SCREEN_CHAT);
                }
        );
        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::addSelectedImage
        );
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri == null) {
                        return;
                    }
                    String mimeType = getContentResolver().getType(uri);
                    pendingChatAttachments.add(new PendingChatAttachment(
                            getDisplayName(uri),
                            mimeType == null ? "application/octet-stream" : mimeType,
                            uri,
                            null
                    ));
                    showScreen(SCREEN_CHAT);
                }
        );
    }

    private void addSelectedImage(Uri uri) {
        if (uri == null) {
            return;
        }
        try {
            Bitmap thumbnail = loadImageThumbnail(uri);
            String mimeType = getContentResolver().getType(uri);
            pendingChatAttachments.add(new PendingChatAttachment(
                    getDisplayName(uri),
                    mimeType == null ? "image/jpeg" : mimeType,
                    uri,
                    thumbnail
            ));
            showScreen(SCREEN_CHAT);
        } catch (IOException exception) {
            Snackbar.make(screenContainer, "No se pudo abrir la imagen seleccionada.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private Bitmap loadImageThumbnail(Uri uri) throws IOException {
        return loadImageBitmap(uri, dp(80));
    }

    private Bitmap loadImageBitmap(Uri uri, int maxDimension) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
        return ImageDecoder.decodeBitmap(source, (decoder, imageInfo, sourceInfo) -> {
            int width = imageInfo.getSize().getWidth();
            int height = imageInfo.getSize().getHeight();
            float scale = Math.min(1f, (float) maxDimension / Math.max(width, height));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetSize(
                    Math.max(1, Math.round(width * scale)),
                    Math.max(1, Math.round(height * scale))
            );
        });
    }

    private String getDisplayName(Uri uri) {
        Cursor cursor = getContentResolver().query(
                uri,
                new String[]{OpenableColumns.DISPLAY_NAME},
                null,
                null,
                null
        );
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    int nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameColumn >= 0) {
                        String name = cursor.getString(nameColumn);
                        if (name != null && !name.trim().isEmpty()) {
                            return name;
                        }
                    }
                }
            } finally {
                cursor.close();
            }
        }
        String path = uri.getLastPathSegment();
        return path == null || path.trim().isEmpty() ? "Archivo seleccionado" : path;
    }

    private void addPendingChatAttachments(LinearLayout composer) {
        for (int i = 0; i < pendingChatAttachments.size(); i++) {
            PendingChatAttachment attachment = pendingChatAttachments.get(i);
            LinearLayout attachmentRow = horizontalRow();
            View preview;
            if (attachment.thumbnail != null) {
                ImageView image = new ImageView(this);
                image.setImageBitmap(attachment.thumbnail);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(attachment.displayName);
                preview = image;
            } else {
                TextView fileBadge = text(
                        attachment.mimeType.startsWith("image/") ? "IMG" : "FILE",
                        10,
                        color(R.color.zrouter_cyan),
                        true
                );
                fileBadge.setGravity(Gravity.CENTER);
                GradientDrawable badgeBackground = new GradientDrawable();
                badgeBackground.setColor(color(R.color.zrouter_surface_alt));
                badgeBackground.setCornerRadius(dp(10));
                fileBadge.setBackground(badgeBackground);
                preview = fileBadge;
            }
            attachmentRow.addView(preview, new LinearLayout.LayoutParams(dp(48), dp(48)));

            LinearLayout attachmentInfo = verticalColumn();
            attachmentInfo.setPadding(dp(10), 0, dp(6), 0);
            TextView attachmentName = text(attachment.displayName, 12, Color.WHITE, true);
            attachmentName.setSingleLine(true);
            attachmentName.setEllipsize(TextUtils.TruncateAt.END);
            attachmentInfo.addView(attachmentName, matchWrap());
            TextView attachmentType = text(attachment.mimeType, 10, color(R.color.zrouter_muted), false);
            attachmentType.setSingleLine(true);
            attachmentType.setEllipsize(TextUtils.TruncateAt.END);
            attachmentInfo.addView(attachmentType, matchWrap());
            attachmentRow.addView(attachmentInfo, new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1
            ));

            int attachmentIndex = i;
            MaterialButton removeButton = makeButton("", false);
            removeButton.setText("");
            removeButton.setIconResource(R.drawable.ic_chat_delete);
            removeButton.setIconTint(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_error)));
            removeButton.setIconSize(dp(22));
            removeButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            removeButton.setIconPadding(0);
            removeButton.setInsetTop(0);
            removeButton.setInsetBottom(0);
            removeButton.setMinimumWidth(dp(48));
            removeButton.setMinimumHeight(dp(48));
            removeButton.setContentDescription("Quitar adjunto");
            removeButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    color(R.color.zrouter_surface_alt)
            ));
            removeButton.setOnClickListener(view -> {
                pendingChatAttachments.remove(attachmentIndex);
                showScreen(SCREEN_CHAT);
            });
            attachmentRow.addView(removeButton, wrapWrap());
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.topMargin = dp(8);
            composer.addView(attachmentRow, rowParams);
        }
    }

    private View buildProfileScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Perfil", 22, Color.WHITE, true);
        addText(content, "Identidad del dispositivo y preferencias de seguimiento.", 13, color(R.color.zrouter_muted), false);
        addSpace(content, 8);

        MaterialCardView identityCard = card();
        LinearLayout identityBody = cardBody(identityCard);
        LinearLayout identityHeader = horizontalRow();
        LinearLayout identitySummary = horizontalRow();
        FrameLayout identityAvatar = createOperatorAvatar(displayOperatorName(), dp(48), true);
        identitySummary.addView(identityAvatar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout identityDetails = verticalColumn();
        identityDetails.setPadding(dp(12), 0, 0, 0);
        addText(identityDetails, displayOperatorName(), 16, Color.WHITE, true);
        String savedCode = TrackingPreferences.getOperatorCode(this);
        addText(identityDetails, "Operador · " + (savedCode.isEmpty() ? "Sin código" : savedCode),
                12, color(R.color.zrouter_muted), false);
        identitySummary.addView(identityDetails, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        identityHeader.addView(identitySummary, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        ImageView identityExpandIcon = new ImageView(this);
        identityExpandIcon.setImageResource(R.drawable.ic_expand_more);
        identityExpandIcon.setColorFilter(color(R.color.zrouter_cyan));
        identityHeader.addView(identityExpandIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        identityBody.addView(identityHeader, matchWrap());

        LinearLayout operatorDetails = verticalColumn();
        operatorDetails.setVisibility(View.GONE);
        addText(operatorDetails, "ID de dispositivo · " + TrackingPreferences.getDeviceId(this),
                11, color(R.color.zrouter_muted), false);
        addText(operatorDetails, "Estado · " + trackingStatus, 12, color(R.color.zrouter_cyan), true);
        addDivider(operatorDetails);
        TextInputLayout nameField = inputField("Nombre del operador", TrackingPreferences.getOperatorName(this));
        TextInputLayout codeField = inputField("Código de operador", TrackingPreferences.getOperatorCode(this));
        TextInputLayout phoneField = inputField("Teléfono", TrackingPreferences.getOperatorPhone(this));
        phoneField.getEditText().setInputType(InputType.TYPE_CLASS_PHONE);
        TextInputLayout emailField = inputField("Correo electrónico", TrackingPreferences.getOperatorEmail(this));
        emailField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        );
        TextInputLayout unitField = inputField("Unidad o vehículo", TrackingPreferences.getOperatorUnit(this));
        TextInputLayout shiftField = inputField("Turno", TrackingPreferences.getOperatorShift(this));
        TextInputLayout licenseField = inputField("Licencia", TrackingPreferences.getOperatorLicense(this));
        operatorDetails.addView(nameField, matchWrap());
        operatorDetails.addView(codeField, matchWrap());
        operatorDetails.addView(phoneField, matchWrap());
        operatorDetails.addView(emailField, matchWrap());
        operatorDetails.addView(unitField, matchWrap());
        operatorDetails.addView(shiftField, matchWrap());
        operatorDetails.addView(licenseField, matchWrap());
        addButton(operatorDetails, "Cargar foto del operador", () ->
                operatorPhotoPickerLauncher.launch("image/*")
        );
        addButton(operatorDetails, "Guardar perfil", () -> {
            String name = inputValue(nameField);
            String code = inputValue(codeField);
            if (name.isEmpty() || code.isEmpty()) {
                Snackbar.make(screenContainer, "Nombre y código son obligatorios.", Snackbar.LENGTH_LONG).show();
                return;
            }
            TrackingPreferences.saveOperatorProfile(
                    this,
                    name,
                    code,
                    inputValue(phoneField),
                    inputValue(emailField),
                    inputValue(unitField),
                    inputValue(shiftField),
                    inputValue(licenseField)
            );
            Snackbar.make(screenContainer, "Perfil guardado en este dispositivo.", Snackbar.LENGTH_SHORT).show();
        });
        identityBody.addView(operatorDetails, matchWrap());
        identityHeader.setClickable(true);
        identityHeader.setContentDescription("Mostrar información del operador");
        identityHeader.setOnClickListener(view -> {
            boolean expanded = operatorDetails.getVisibility() != View.VISIBLE;
            animateVisibility(operatorDetails, expanded);
            identityExpandIcon.setRotation(expanded ? 180f : 0f);
            identityHeader.setContentDescription((expanded ? "Ocultar" : "Mostrar")
                    + " información del operador");
        });
        content.addView(identityCard, matchWrap());

        boolean djangoAccountLinked = MobileTelemetryCredentials.hasToken(this);
        if (TrackingPreferences.hasLocalOperatorAccount(this) || djangoAccountLinked) {
            MaterialCardView accountCard = card();
            LinearLayout accountBody = cardBody(accountCard);
            addText(accountBody,
                    djangoAccountLinked ? "Cuenta Django" : "Cuenta local del operador",
                    15, Color.WHITE, true);
            addText(accountBody, djangoAccountLinked
                            ? TrackingPreferences.getOperatorEmail(this)
                            : TrackingPreferences.getLocalOperatorEmail(this),
                    12, color(R.color.zrouter_cyan), false);
            MaterialButton logoutButton = makeButton("Cerrar sesión", false);
            logoutButton.setAllCaps(false);
            logoutButton.setOnClickListener(view -> {
                TrackingPreferences.setChatBackgroundEnabled(this, false);
                TrackingForegroundService.stopTracking(this);
                TrackingPreferences.setTrackingRequested(this, false);
                TrackingPreferences.setLocalOperatorAuthenticated(this, false);
                MobileTelemetryCredentials.clearToken(this);
                MobileTelemetryCredentials.clearJwtTokens(this);
                showScreen(SCREEN_OPERATOR_AUTH);
            });
            accountBody.addView(logoutButton, matchWrap());
            content.addView(accountCard, matchWrap());
        }

        MaterialCardView overlayCard = card();
        LinearLayout overlayBody = cardBody(overlayCard);
        addText(overlayBody,
                "Muestra una burbuja de chat sobre otras apps cuando recibas un mensaje.",
                12, color(R.color.zrouter_muted), false);
        overlayStatusValue = text(
                "Estado · " + getOverlayPermissionStatus(),
                12,
                color(R.color.zrouter_cyan),
                true
        );
        overlayBody.addView(overlayStatusValue, matchWrap());
        addPermissionButton(overlayBody,
                TrackingPreferences.isAppHeadEnabled(this)
                        ? "Desactivar burbuja de app" : "Activar burbuja de app",
                R.drawable.ic_nav_chat, () -> toggleAppHead());
        addText(overlayBody, "Voz para mensajes recibidos", 13,
                Color.WHITE, true);
        RadioGroup chatVoiceOptions = new RadioGroup(this);
        chatVoiceOptions.setOrientation(LinearLayout.VERTICAL);
        RadioButton announceOnly = new RadioButton(this);
        announceOnly.setId(View.generateViewId());
        announceOnly.setText("Solo avisar que llegó un mensaje nuevo");
        announceOnly.setTextColor(color(R.color.white));
        announceOnly.setButtonTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_cyan)
        ));
        RadioButton readMessage = new RadioButton(this);
        readMessage.setId(View.generateViewId());
        readMessage.setText("Leer el mensaje recibido en voz alta");
        readMessage.setTextColor(color(R.color.white));
        readMessage.setButtonTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_cyan)
        ));
        chatVoiceOptions.addView(announceOnly, matchWrap());
        chatVoiceOptions.addView(readMessage, matchWrap());
        chatVoiceOptions.check(
                TrackingPreferences.getChatVoiceMode(this)
                        == TrackingPreferences.CHAT_VOICE_READ_MESSAGE
                        ? readMessage.getId() : announceOnly.getId()
        );
        chatVoiceOptions.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == announceOnly.getId()) {
                TrackingPreferences.setChatVoiceMode(
                        this,
                        TrackingPreferences.CHAT_VOICE_ANNOUNCE
                );
            } else if (checkedId == readMessage.getId()) {
                TrackingPreferences.setChatVoiceMode(
                        this,
                        TrackingPreferences.CHAT_VOICE_READ_MESSAGE
                );
            }
        });
        overlayBody.addView(chatVoiceOptions, matchWrap());
        makeProfileCardCollapsible(overlayBody, "Burbuja de chat", R.drawable.ic_nav_chat);
        content.addView(overlayCard, matchWrap());

        MaterialCardView mdmCard = card();
        LinearLayout mdmBody = cardBody(mdmCard);
        addText(mdmBody,
                "La activación de Device Owner debe realizarse por el administrador mediante aprovisionamiento Android Enterprise.",
                12, color(R.color.zrouter_muted), false);
        mdmStatusValue = text(
                "Estado · " + MdmPolicyManager.getStatus(this),
                12,
                color(R.color.zrouter_cyan),
                true
        );
        mdmBody.addView(mdmStatusValue, matchWrap());
        makeProfileCardCollapsible(mdmBody, "Administración MDM", R.drawable.ic_device_id);
        content.addView(mdmCard, matchWrap());

        MaterialCardView supportCard = card();
        LinearLayout supportBody = cardBody(supportCard);
        addText(supportBody,
                "Describe el problema para solicitar asistencia remota.",
                12, color(R.color.zrouter_muted), false);
        addSupportButton(supportBody, "Notificar soporte técnico", () ->
                showSupportProblemDialog("")
        );
        makeProfileCardCollapsible(supportBody, "Soporte técnico", R.drawable.ic_support_headset);
        content.addView(supportCard, matchWrap());

        MaterialCardView deviceCard = card();
        LinearLayout deviceBody = cardBody(deviceCard);
        LinearLayout deviceHeader = horizontalRow();
        ImageView deviceHeaderIcon = new ImageView(this);
        deviceHeaderIcon.setImageResource(R.drawable.ic_device_phone);
        deviceHeaderIcon.setColorFilter(color(R.color.zrouter_cyan));
        deviceHeaderIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable deviceIconBackground = new GradientDrawable();
        deviceIconBackground.setShape(GradientDrawable.OVAL);
        deviceIconBackground.setColor(color(R.color.zrouter_surface_alt));
        deviceHeaderIcon.setBackground(deviceIconBackground);
        deviceHeader.addView(deviceHeaderIcon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout deviceHeaderText = verticalColumn();
        deviceHeaderText.setPadding(dp(12), 0, 0, 0);
        addText(deviceHeaderText, "Datos del dispositivo", 15, Color.WHITE, true);
        TextView deviceHeaderSubtitle = text("Toca para ver la información", 11,
                color(R.color.zrouter_muted), false);
        deviceHeaderText.addView(deviceHeaderSubtitle, matchWrap());
        deviceHeader.addView(deviceHeaderText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        ImageView deviceExpandIcon = new ImageView(this);
        deviceExpandIcon.setImageResource(R.drawable.ic_expand_more);
        deviceExpandIcon.setColorFilter(color(R.color.zrouter_cyan));
        deviceHeader.addView(deviceExpandIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        deviceHeader.setClickable(true);
        deviceHeader.setFocusable(true);
        deviceHeader.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(adjustAlpha(color(R.color.zrouter_cyan), 0.18f)),
                null,
                null
        ));
        LinearLayout deviceDetails = verticalColumn();
        deviceDetails.setVisibility(View.GONE);
        addDivider(deviceDetails);
        addSectionTitle(deviceDetails, "Identificación");
        addDeviceDataRow(deviceDetails, "Marca", Build.MANUFACTURER, R.drawable.ic_device_phone, false);
        addDeviceDataRow(deviceDetails, "Modelo", Build.MODEL, R.drawable.ic_device_phone, false);
        addDeviceDataRow(deviceDetails, "IMEI", "No disponible · restringido por Android",
                R.drawable.ic_device_id, true);
        addDivider(deviceDetails);
        addSectionTitle(deviceDetails, "Sistema y hardware");
        addDeviceDataRow(deviceDetails, "Versión de Android",
                Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
                R.drawable.ic_device_android, false);
        addDeviceDataRow(deviceDetails, "Arquitectura CPU",
                Build.SUPPORTED_ABIS.length == 0 ? "No disponible" : TextUtils.join(", ", Build.SUPPORTED_ABIS),
                R.drawable.ic_device_cpu, false);
        String processor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Build.SOC_MODEL : "";
        if (processor == null || processor.trim().isEmpty() || "unknown".equalsIgnoreCase(processor)) {
            processor = Build.HARDWARE;
        }
        addDeviceDataRow(deviceDetails, "Procesador", processor, R.drawable.ic_device_cpu, false);
        ActivityManager activityManager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        if (activityManager != null) {
            activityManager.getMemoryInfo(memoryInfo);
        }
        addDeviceDataRow(deviceDetails, "RAM", activityManager == null
                ? "No disponible"
                : String.format(Locale.getDefault(), "%.1f GB", memoryInfo.totalMem / (1024d * 1024d * 1024d)),
                R.drawable.ic_device_ram, false);
        deviceHeader.setContentDescription("Mostrar datos del dispositivo");
        deviceHeader.setOnClickListener(view -> {
            boolean expanded = deviceDetails.getVisibility() != View.VISIBLE;
            animateVisibility(deviceDetails, expanded);
            deviceExpandIcon.setRotation(expanded ? 180f : 0f);
            deviceHeaderSubtitle.setText(expanded
                    ? "Toca para ocultar la información"
                    : "Toca para ver la información");
            deviceHeader.setContentDescription((expanded ? "Ocultar" : "Mostrar")
                    + " datos del dispositivo");
        });
        deviceBody.addView(deviceHeader, matchWrap());
        deviceBody.addView(deviceDetails, matchWrap());
        content.addView(deviceCard, matchWrap());

        MaterialCardView soundCard = card();
        LinearLayout soundBody = cardBody(soundCard);
        addText(soundBody, "Reproduce el sonido Yahoo Classic al pulsar botones y controles.",
                12, color(R.color.zrouter_muted), false);
        SwitchCompat soundSwitch = new SwitchCompat(this);
        soundSwitch.setText("Activar sonido de botones");
        soundSwitch.setTextColor(Color.WHITE);
        soundSwitch.setChecked(TrackingPreferences.isButtonSoundEnabled(this));
        soundSwitch.setOnCheckedChangeListener((button, checked) ->
                TrackingPreferences.setButtonSoundEnabled(this, checked)
        );
        soundBody.addView(soundSwitch, matchWrap());
        makeProfileCardCollapsible(soundBody, "Efectos de sonido", R.drawable.ic_notification);
        content.addView(soundCard, matchWrap());

        MaterialCardView serverCard = card();
        LinearLayout serverBody = cardBody(serverCard);
        addText(serverBody, "La ubicación se guarda primero en el teléfono y se sincroniza al servidor Django cuando hay conexión. El chat grupal de equipo también se sincroniza con Django y se conserva en la base de datos.", 12,
                color(R.color.zrouter_muted), false);
        TextInputLayout endpointField = inputField(
                "URL del servidor (HTTP local o HTTPS)",
                TrackingPreferences.getEndpoint(this)
        );
        endpointField.setTag("socketio_endpoint");
        endpointField.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        serverBody.addView(endpointField, matchWrap());
        addButton(serverBody, "Guardar servidor", () -> {
            String endpoint = inputValue(endpointField).trim();
            if (endpoint.isEmpty()) {
                TrackingPreferences.setEndpoint(this, "");
                TrackingForegroundService.refreshTelemetryConnection(this);
                Snackbar.make(screenContainer, "Servidor eliminado. Las ubicaciones seguirán guardándose en el teléfono.",
                        Snackbar.LENGTH_SHORT).show();
                return;
            }
            try {
                SocketEndpoint.parseEndpoint(endpoint);
                TrackingPreferences.setEndpoint(this, endpoint);
                TrackingForegroundService.refreshTelemetryConnection(this);
                Snackbar.make(screenContainer, "URL del servidor guardada.",
                        Snackbar.LENGTH_SHORT).show();
            } catch (URISyntaxException | IllegalArgumentException exception) {
                endpointField.setError("Usa HTTPS o una IP privada por HTTP para desarrollo.");
            }
        });

        boolean telemetryLinked = MobileTelemetryCredentials.hasToken(this);
        TextView telemetryLinkStatus = text(
                telemetryLinked
                        ? "Cuenta Django vinculada · token cifrado en este dispositivo."
                        : "Cuenta Django sin vincular.",
                11,
                telemetryLinked ? color(R.color.zrouter_cyan) : color(R.color.zrouter_muted),
                false
        );
        serverBody.addView(telemetryLinkStatus, matchWrap());
        TextInputLayout djangoAccountField = inputField("Usuario o correo de Django", "");
        djangoAccountField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        );
        serverBody.addView(djangoAccountField, matchWrap());
        TextInputLayout djangoPasswordField = inputField("Contraseña de Django", "");
        djangoPasswordField.getEditText().setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );
        serverBody.addView(djangoPasswordField, matchWrap());

        MaterialButton linkAccountButton = makeButton("Vincular cuenta Django", true);
        MaterialButton unlinkAccountButton = makeButton("Desvincular cuenta Django", false);
        unlinkAccountButton.setVisibility(telemetryLinked ? View.VISIBLE : View.GONE);
        linkAccountButton.setOnClickListener(view -> {
            String endpoint = inputValue(endpointField).trim();
            String username = inputValue(djangoAccountField).trim();
            char[] password = inputValue(djangoPasswordField).toCharArray();
            if (endpoint.isEmpty()) {
                endpointField.setError("Guarda primero la URL del servidor.");
                Arrays.fill(password, '\0');
                return;
            }
            if (username.isEmpty() || password.length == 0) {
                djangoAccountField.setError(username.isEmpty() ? "Ingresa tu cuenta de Django." : null);
                djangoPasswordField.setError(password.length == 0 ? "Ingresa tu contraseña." : null);
                Arrays.fill(password, '\0');
                return;
            }
            try {
                SocketEndpoint.parseEndpoint(endpoint);
            } catch (URISyntaxException | IllegalArgumentException exception) {
                endpointField.setError("Usa HTTPS o una IP privada por HTTP para desarrollo.");
                Arrays.fill(password, '\0');
                return;
            }

            linkAccountButton.setEnabled(false);
            djangoPasswordField.getEditText().setText("");
            new Thread(() -> {
                String failureMessage = null;
                try {
                    ApiService api = RetrofitClient.createPublic(endpoint);
                    retrofit2.Response<LoginResponse> response = api.login(new LoginRequest(
                            username,
                            new String(password),
                            TrackingPreferences.getDeviceId(this)
                    )).execute();
                    if (!response.isSuccessful() || response.body() == null) {
                        failureMessage = getApiErrorMessage(response);
                    } else if (response.body().access == null
                            || response.body().refresh == null
                            || response.body().deviceToken == null
                            || response.body().deviceToken.isEmpty()) {
                        failureMessage = getDeviceTokenError(response.body());
                    } else {
                        MobileTelemetryCredentials.saveJwtTokens(
                                this,
                                response.body().access,
                                response.body().refresh
                        );
                        MobileTelemetryCredentials.saveToken(this, response.body().deviceToken);
                    }
                } catch (IOException | URISyntaxException
                         | java.security.GeneralSecurityException exception) {
                    failureMessage = exception.getMessage() == null
                            ? "Error de conexión o autenticación."
                            : exception.getMessage();
                } finally {
                    Arrays.fill(password, '\0');
                }

                String result = failureMessage;
                runOnUiThread(() -> {
                    if (isFinishing()) {
                        return;
                    }
                    linkAccountButton.setEnabled(true);
                    if (result == null) {
                        telemetryLinkStatus.setText(
                                "Cuenta Django vinculada · token cifrado en este dispositivo."
                        );
                        telemetryLinkStatus.setTextColor(color(R.color.zrouter_cyan));
                        unlinkAccountButton.setVisibility(View.VISIBLE);
                        TrackingForegroundService.refreshTelemetryConnection(this);
                        Snackbar.make(screenContainer,
                                "Cuenta Django vinculada; el servicio sincronizará la cola guardada.",
                                Snackbar.LENGTH_LONG).show();
                    } else {
                        Snackbar.make(screenContainer,
                                "No se pudo vincular la cuenta: " + result,
                                Snackbar.LENGTH_LONG).show();
                    }
                });
            }, "DjangoTelemetryLink").start();
        });
        serverBody.addView(linkAccountButton, matchWrap());
        unlinkAccountButton.setOnClickListener(view -> {
            MobileTelemetryCredentials.clearToken(this);
            MobileTelemetryCredentials.clearJwtTokens(this);
            telemetryLinkStatus.setText("Cuenta Django sin vincular.");
            telemetryLinkStatus.setTextColor(color(R.color.zrouter_muted));
            unlinkAccountButton.setVisibility(View.GONE);
            TrackingForegroundService.refreshTelemetryConnection(this);
            Snackbar.make(screenContainer,
                    "Cuenta desvinculada. Los puntos pendientes permanecen guardados localmente.",
                    Snackbar.LENGTH_LONG).show();
        });
        serverBody.addView(unlinkAccountButton, matchWrap());
        MaterialButton sendReportButton = makeButton("Enviar reporte GPS ahora", false);
        sendReportButton.setOnClickListener(view -> {
            String reportEndpoint = inputValue(endpointField).trim();
            if (!MobileTelemetryCredentials.hasJwtTokens(this)) {
                Snackbar.make(screenContainer,
                        "Primero vincula tu cuenta Django para enviar reportes.",
                        Snackbar.LENGTH_LONG).show();
                return;
            }
            if (reportEndpoint.isEmpty()) {
                Snackbar.make(screenContainer,
                        "Configura primero la URL del servidor Django.",
                        Snackbar.LENGTH_LONG).show();
                return;
            }
            if (!hasRecentLocation(10 * 60_000L)) {
                Snackbar.make(screenContainer,
                        "Espera a recibir una ubicación GPS reciente antes de enviar el reporte.",
                        Snackbar.LENGTH_LONG).show();
                return;
            }
            sendReportButton.setEnabled(false);
            new Thread(() -> {
                String result;
                try {
                    java.util.Map<String, Object> payload = new java.util.HashMap<>();
                    payload.put("provider", lastLocationProvider);
                    payload.put("tracking_status", trackingStatus);
                    ZRouterReportRequest report = new ZRouterReportRequest(
                            TrackingPreferences.getDeviceId(this),
                            lastLocationLatitude,
                            lastLocationLongitude,
                            lastLocationAccuracyMeters >= 0
                                    ? (double) lastLocationAccuracyMeters
                                    : null,
                            (double) lastLocationSpeedKmh,
                            trackingStatus,
                            payload,
                            java.time.Instant.ofEpochMilli(lastLocationTimeMillis).toString()
                    );
                    retrofit2.Response<ZRouterReport> response = RetrofitClient
                            .createAuthenticated(reportEndpoint, this)
                            .sendReport(report)
                            .execute();
                    result = response.isSuccessful()
                            ? "Reporte GPS guardado en Django."
                            : "No se pudo guardar el reporte: " + getApiErrorMessage(response);
                } catch (IOException | URISyntaxException exception) {
                    result = exception.getMessage() == null
                            ? "Error de conexión al enviar el reporte."
                            : exception.getMessage();
                }
                String message = result;
                runOnUiThread(() -> {
                    sendReportButton.setEnabled(true);
                    if (!isFinishing()) {
                        Snackbar.make(screenContainer, message, Snackbar.LENGTH_LONG).show();
                    }
                });
            }, "ZRouterReportSend").start();
        });
        serverBody.addView(sendReportButton, matchWrap());
        MaterialButton listReportsButton = makeButton("Consultar mis reportes", false);
        listReportsButton.setOnClickListener(view -> {
            String reportEndpoint = inputValue(endpointField).trim();
            if (!MobileTelemetryCredentials.hasJwtTokens(this)) {
                Snackbar.make(screenContainer,
                        "Primero vincula tu cuenta Django para consultar reportes.",
                        Snackbar.LENGTH_LONG).show();
                return;
            }
            if (reportEndpoint.isEmpty()) {
                Snackbar.make(screenContainer,
                        "Configura primero la URL del servidor Django.",
                        Snackbar.LENGTH_LONG).show();
                return;
            }
            listReportsButton.setEnabled(false);
            new Thread(() -> {
                String result;
                try {
                    retrofit2.Response<ZRouterReportsResponse> response = RetrofitClient
                            .createAuthenticated(reportEndpoint, this)
                            .getReports()
                            .execute();
                    if (response.isSuccessful() && response.body() != null) {
                        int count = response.body().reports == null
                                ? 0
                                : response.body().reports.size();
                        result = "Reportes guardados para tu cuenta: " + count + ".";
                    } else {
                        result = "No se pudieron consultar los reportes: "
                                + getApiErrorMessage(response);
                    }
                } catch (IOException | URISyntaxException exception) {
                    result = exception.getMessage() == null
                            ? "Error de conexión al consultar reportes."
                            : exception.getMessage();
                }
                String message = result;
                runOnUiThread(() -> {
                    listReportsButton.setEnabled(true);
                    if (!isFinishing()) {
                        Snackbar.make(screenContainer, message, Snackbar.LENGTH_LONG).show();
                    }
                });
            }, "ZRouterReportList").start();
        });
        serverBody.addView(listReportsButton, matchWrap());
        addText(serverBody, "Se envían ubicación, velocidad GPS, distancia acumulada y temperatura ambiental de Open-Meteo. Temperatura del vehículo y odómetro quedan opcionales hasta conectar sensores.", 11,
                color(R.color.zrouter_muted), false);
        makeProfileCardCollapsible(serverBody, "Servidor en tiempo real", R.drawable.ic_settings);
        content.addView(serverCard, matchWrap());

        MaterialCardView backgroundCard = card();
        LinearLayout backgroundBody = cardBody(backgroundCard);
        addText(backgroundBody, "El servicio solo se reanuda si lo iniciaste antes, diste permiso de ubicación todo el tiempo y Android permite el inicio después del arranque.", 12,
                color(R.color.zrouter_muted), false);
        SwitchCompat autoStart = new SwitchCompat(this);
        autoStart.setText("Reanudar seguimiento tras reinicio");
        autoStart.setTextColor(Color.WHITE);
        autoStart.setChecked(TrackingPreferences.shouldAutoStart(this));
        autoStart.setOnCheckedChangeListener((button, checked) -> {
            TrackingPreferences.setAutoStart(this, checked);
            if (checked && !hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
                Snackbar.make(screenContainer, "Para el reinicio automático, permite ubicación todo el tiempo.", Snackbar.LENGTH_LONG)
                        .setAction("Configurar", view -> openAppSettings())
                        .show();
            }
        });
        backgroundBody.addView(autoStart, matchWrap());
        MaterialButton backgroundPermission = makeButton("Permitir ubicación todo el tiempo", false);
        backgroundPermission.setOnClickListener(view -> openAppSettings());
        backgroundBody.addView(backgroundPermission, matchWrap());
        makeProfileCardCollapsible(backgroundBody, "Inicio tras reinicio", R.drawable.ic_device_android);
        content.addView(backgroundCard, matchWrap());

        MaterialCardView accessibilityCard = card();
        LinearLayout accessibilityBody = cardBody(accessibilityCard);
        addText(accessibilityBody, "Reacciona únicamente a cambios de pantalla dentro de ZRouter. No lee texto, contenido ni eventos de otras apps; requiere activación manual en Ajustes.", 12,
                color(R.color.zrouter_muted), false);
        MaterialButton accessibilityButton = makeButton("Abrir ajustes de accesibilidad", false);
        accessibilityButton.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        accessibilityBody.addView(accessibilityButton, matchWrap());
        makeProfileCardCollapsible(accessibilityBody, "Accesibilidad opcional", R.drawable.ic_accessibility);
        content.addView(accessibilityCard, matchWrap());

        MaterialCardView statusCard = card();
        LinearLayout statusBody = cardBody(statusCard);
        addText(statusBody, trackingStatus, 13, color(R.color.zrouter_cyan), true);
        addButton(statusBody, TrackingPreferences.isTrackingRequested(this)
                ? "Detener seguimiento" : "Iniciar seguimiento", () -> {
            if (TrackingPreferences.isTrackingRequested(this)) {
                TrackingForegroundService.stopTracking(this);
            } else {
                requestTrackingStart();
            }
        });
        makeProfileCardCollapsible(statusBody, "Estado del servicio", R.drawable.ic_nav_map);
        content.addView(statusCard, matchWrap());
        return wrapScroll(content);
    }

    private GradientDrawable pillBackground(int backgroundColor) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(backgroundColor);
        background.setCornerRadius(dp(12));
        return background;
    }

    private void makeProfileCardCollapsible(
            LinearLayout body,
            String title,
            int iconResource
    ) {
        LinearLayout header = horizontalRow();
        header.setClickable(true);
        header.setFocusable(true);
        header.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(adjustAlpha(color(R.color.zrouter_cyan), 0.18f)),
                null,
                null
        ));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(R.color.zrouter_cyan));
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        header.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView titleView = text(title, 16, Color.WHITE, true);
        titleView.setPadding(dp(10), 0, 0, 0);
        header.addView(titleView, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(R.drawable.ic_expand_more);
        expandIcon.setColorFilter(color(R.color.zrouter_cyan));
        header.addView(expandIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        body.addView(header, 0);

        for (int i = 1; i < body.getChildCount(); i++) {
            body.getChildAt(i).setVisibility(View.GONE);
        }
        header.setContentDescription("Mostrar " + title);
        header.setOnClickListener(view -> {
            boolean expanded = body.getChildAt(1).getVisibility() == View.VISIBLE;
            for (int i = 1; i < body.getChildCount(); i++) {
                animateVisibility(body.getChildAt(i), !expanded);
            }
            expandIcon.setRotation(expanded ? 0f : 180f);
            header.setContentDescription((expanded ? "Mostrar " : "Ocultar ") + title);
        });
    }

    private View buildSupportScreen() {
        LinearLayout content = verticalPage();
        LinearLayout supportHeading = horizontalRow();
        ImageView supportHeadingIcon = new ImageView(this);
        supportHeadingIcon.setImageResource(R.drawable.ic_support_headset);
        supportHeadingIcon.setColorFilter(color(R.color.zrouter_cyan));
        supportHeadingIcon.setPadding(dp(8), dp(8), dp(8), dp(8));
        supportHeading.addView(supportHeadingIcon,
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView supportHeadingTitle = text("Soporte técnico", 22, Color.WHITE, true);
        supportHeadingTitle.setPadding(dp(8), 0, 0, 0);
        supportHeading.addView(supportHeadingTitle, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        content.addView(supportHeading, matchWrap());
        addText(content,
                "Describe el problema. Después te pediremos instalar TeamViewer QuickSupport para permitir asistencia remota.",
                13, color(R.color.zrouter_muted), false);

        MaterialCardView supportCard = card();
        LinearLayout supportBody = cardBody(supportCard);
        TextInputLayout problemField = inputField("Describe el problema", "");
        EditText problemEditText = problemField.getEditText();
        if (problemEditText != null) {
            problemEditText.setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            );
            problemEditText.setSingleLine(false);
            problemEditText.setMinLines(4);
            problemEditText.setMaxLines(6);
        }
        supportBody.addView(problemField, matchWrap());
        addSupportButton(supportBody, "Notificar soporte técnico", () ->
                showSupportProblemDialog(inputValue(problemField))
        );
        content.addView(supportCard, matchWrap());
        return wrapScroll(content);
    }

    private void showSupportProblemDialog(String initialProblem) {
        TextInputLayout problemField = inputField("Describe el problema", initialProblem);
        EditText problemEditText = problemField.getEditText();
        if (problemEditText != null) {
            problemEditText.setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            );
            problemEditText.setSingleLine(false);
            problemEditText.setMinLines(4);
            problemEditText.setMaxLines(6);
        }

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Notificar a soporte técnico")
                .setView(problemField)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Continuar", (dialogInterface, which) -> {
                    String problem = inputValue(problemField);
                    if (problem.isEmpty()) {
                        Snackbar.make(screenContainer, "Describe el problema antes de continuar.",
                                Snackbar.LENGTH_LONG).show();
                        return;
                    }
                    showTeamViewerInstallDialog(problem);
                });
        dialog.show();
    }

    private void showTeamViewerInstallDialog(String problem) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Instalar TeamViewer QuickSupport")
                .setMessage("Problema reportado:\n" + problem
                        + "\n\nInstala TeamViewer QuickSupport para que soporte técnico pueda ayudarte de forma remota.")
                .setPositiveButton("Instalar app", (dialog, which) ->
                        openTeamViewerQuickSupport()
                )
                .setNegativeButton("Más tarde", null)
                .show();
    }

    private void openTeamViewerQuickSupport() {
        Intent downloadIntent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://download.teamviewer.com/download/TeamViewerQS.apk")
        );
        try {
            startActivity(downloadIntent);
        } catch (RuntimeException exception) {
            Snackbar.make(screenContainer,
                    "No se pudo abrir el enlace de TeamViewer QuickSupport.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void addSupportButton(LinearLayout parent, String label, Runnable action) {
        MaterialButton button = makeButton(label, true);
        button.setIconResource(R.drawable.ic_support_headset);
        button.setIconTint(android.content.res.ColorStateList.valueOf(Color.WHITE));
        button.setIconSize(dp(20));
        button.setIconPadding(dp(8));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(8);
        parent.addView(button, params);
    }

    private View buildPermissionsScreen() {
        LinearLayout content = verticalPage();
        addText(content, "Permisos y servicio", 22, Color.WHITE, true);
        addText(content, "Revisa los permisos y abre los ajustes oficiales de Android.",
                13, color(R.color.zrouter_muted), false);

        MaterialCardView statusCard = card();
        LinearLayout statusBody = cardBody(statusCard);
        addText(statusBody, "Estado actual", 16, Color.WHITE, true);
        permissionSummaryValue = text(getPermissionsSummary(), 13, color(R.color.zrouter_muted), false);
        permissionSummaryValue.setLineSpacing(dp(5), 1f);
        statusBody.addView(permissionSummaryValue, matchWrap());
        addPermissionButton(statusBody, "Permitir notificaciones",
                R.drawable.ic_notification, () -> requestServiceNotificationPermission());
        addPermissionButton(statusBody, "Ajustes de notificaciones",
                R.drawable.ic_settings, () -> openNotificationSettings());
        addPermissionButton(statusBody, "Ajustes de accesibilidad",
                R.drawable.ic_accessibility, () -> openAccessibilitySettings());
        addPermissionButton(statusBody, "Mostrar burbuja sobre otras apps",
                R.drawable.ic_nav_chat, () -> openOverlaySettings());
        addText(statusBody,
                "Accesibilidad es opcional y no concede permisos automáticamente. Android requiere que confirmes cualquier cambio en Ajustes.",
                11, color(R.color.zrouter_muted), false);
        content.addView(statusCard, matchWrap());

        MaterialCardView serviceCard = card();
        LinearLayout serviceBody = cardBody(serviceCard);
        addText(serviceBody, "Servicio de ubicación en primer plano", 16, Color.WHITE, true);
        addText(serviceBody,
                "Inícialo desde aquí después de conceder ubicación y notificaciones. La notificación permanecerá visible mientras el servicio esté activo; Android puede detenerlo si fuerzas la detención de la app.",
                12, color(R.color.zrouter_muted), false);
        boolean serviceActive = TrackingPreferences.isTrackingRequested(this);
        addText(serviceBody, "Estado · " + trackingStatus, 12, color(R.color.zrouter_cyan), true);
        addPermissionButton(serviceBody, serviceActive
                        ? "Detener seguimiento" : "Iniciar servicio",
                R.drawable.ic_nav_map, () -> {
                    if (TrackingPreferences.isTrackingRequested(this)) {
                        if (TrackingPreferences.getActiveTripStartedAt(this) > 0) {
                            finishTrip();
                        } else {
                            TrackingForegroundService.stopTracking(this);
                        }
                    } else {
                        requestTrackingStart();
                    }
                });
        content.addView(serviceCard, matchWrap());
        return wrapScroll(content);
    }

    private void addPermissionButton(
            LinearLayout parent,
            String label,
            int iconResource,
            Runnable action
    ) {
        MaterialButton button = makeButton(label, false);
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_cyan)));
        button.setIconSize(dp(20));
        button.setIconPadding(dp(8));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(6);
        parent.addView(button, params);
    }

    private String getPermissionsSummary() {
        String locationStatus = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                ? "Precisa"
                : hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                        ? "Aproximada"
                        : "No concedida";
        String notificationStatus = Build.VERSION.SDK_INT < 33
                || hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                ? "Concedidas"
                : "No concedidas";
        String accessibilityStatus = isAccessibilityServiceEnabled()
                ? "Activada (opcional)"
                : "Desactivada (opcional)";
        return "Ubicación: " + locationStatus
                + "\nNotificaciones: " + notificationStatus
                + "\nAccesibilidad ZRouter: " + accessibilityStatus
                + "\nBurbuja sobre otras apps: " + getOverlayPermissionStatus();
    }

    private boolean isAccessibilityServiceEnabled() {
        AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) {
            return false;
        }
        for (AccessibilityServiceInfo service : manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )) {
            if (service.getResolveInfo() != null
                    && service.getResolveInfo().serviceInfo != null
                    && getPackageName().equals(service.getResolveInfo().serviceInfo.packageName)
                    && ZRouterAccessibilityService.class.getName()
                    .equals(service.getResolveInfo().serviceInfo.name)) {
                return true;
            }
        }
        return false;
    }

    private void refreshPermissionSummary() {
        if (permissionSummaryValue != null) {
            permissionSummaryValue.setText(getPermissionsSummary());
        }
        if (overlayStatusValue != null) {
            overlayStatusValue.setText("Estado · " + getOverlayPermissionStatus());
        }
        if (mdmStatusValue != null) {
            mdmStatusValue.setText("Estado · " + MdmPolicyManager.getStatus(this));
        }
    }

    private String getOverlayPermissionStatus() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || Settings.canDrawOverlays(this)
                ? "Permitida"
                : "No permitida";
    }

    private void requestServiceNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            serviceNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            Snackbar.make(screenContainer, "El permiso de notificaciones ya está disponible.",
                    Snackbar.LENGTH_SHORT).show();
        }
    }

    private void openAccessibilitySettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void openNotificationSettings() {
        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        startActivity(settings);
    }

    private void openOverlaySettings() {
        Intent settings = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
        );
        startActivity(settings);
    }

    private void activateAppHead() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this)) {
            Snackbar.make(screenContainer,
                    "Activa primero «Mostrar sobre otras apps» en Ajustes.",
                    Snackbar.LENGTH_LONG)
                    .setAction("Ajustes", view -> openOverlaySettings())
                    .show();
            return;
        }
        TrackingForegroundService.showAppHead(this);
        showScreen(SCREEN_PROFILE);
        Snackbar.make(screenContainer,
                "Burbuja activada. Aparecerá al salir de ZRouter y mostrará los mensajes nuevos.",
                Snackbar.LENGTH_LONG).show();
    }

    private void toggleAppHead() {
        if (TrackingPreferences.isAppHeadEnabled(this)) {
            TrackingForegroundService.hideAppHead(this);
            showScreen(SCREEN_PROFILE);
            Snackbar.make(screenContainer, "Burbuja de chat desactivada.", Snackbar.LENGTH_SHORT).show();
            return;
        }
        activateAppHead();
    }

    private List<Overlay> addRouteOverlays(MapView routeMap) {
        List<Overlay> routeOverlays = new ArrayList<>();
        List<GeoPoint> route = new ArrayList<>();
        for (int i = 0; i < ROUTE_COORDINATES.length; i++) {
            GeoPoint point = new GeoPoint(ROUTE_COORDINATES[i][0], ROUTE_COORDINATES[i][1]);
            route.add(point);
            Marker marker = new Marker(routeMap);
            marker.setPosition(point);
            marker.setTitle(routePlaceName(i));
            marker.setSnippet(ROUTE_NAMES[i]);
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            routeMap.getOverlays().add(marker);
            routeOverlays.add(marker);
        }
        Polyline line = new Polyline(routeMap);
        line.setPoints(route);
        line.setColor(color(R.color.zrouter_violet));
        line.setWidth(dp(4));
        routeMap.getOverlays().add(0, line);
        routeOverlays.add(0, line);
        routeMap.invalidate();
        return routeOverlays;
    }

    private MaterialButton mapLayerButton(String label, int iconResource, Runnable action) {
        MaterialButton button = makeButton(label, false);
        button.setText("");
        button.setTextSize(11);
        button.setMaxLines(1);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setIconResource(iconResource);
        button.setIconTint(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_cyan)));
        button.setIconSize(dp(22));
        button.setIconPadding(dp(6));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setInsetLeft(0);
        button.setInsetRight(0);
        button.setPadding(dp(8), dp(10), dp(8), dp(10));
        button.setMinimumWidth(dp(72));
        button.setMinimumHeight(dp(72));
        button.setCornerRadius(dp(18));
        button.setElevation(dp(9));
        button.setTranslationZ(dp(4));
        button.setStrokeWidth(dp(1));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_violet)
        ));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                color(R.color.zrouter_surface_alt)
        ));
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(72)));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private void setMapLayerButtonActive(MaterialButton button, boolean active) {
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                active ? color(R.color.zrouter_violet) : color(R.color.zrouter_surface_alt)
        ));
        button.setIconTint(android.content.res.ColorStateList.valueOf(
                active ? Color.WHITE : color(R.color.zrouter_cyan)
        ));
        button.setTextColor(active ? Color.WHITE : color(R.color.zrouter_cyan));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(
                active ? color(R.color.zrouter_cyan) : color(R.color.zrouter_violet)
        ));
        button.setElevation(active ? dp(12) : dp(7));
        button.setTranslationZ(active ? dp(5) : dp(2));
        button.setTag(active ? "active" : "inactive");
    }

    private void requestMapCurrentLocation() {
        if (mapView == null || mapStatusValue == null) {
            return;
        }
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            mapLocationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
            return;
        }

        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null) {
            mapStatusValue.setText("El servicio de ubicación no está disponible.");
            return;
        }
        String provider;
        try {
            if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                provider = LocationManager.GPS_PROVIDER;
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                provider = LocationManager.NETWORK_PROVIDER;
            } else {
                mapStatusValue.setText("Activa la ubicación del dispositivo e inténtalo de nuevo.");
                return;
            }
            mapStatusValue.setText("Buscando tu ubicación…");
            locationManager.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(this),
                    location -> {
                        if (mapStatusValue == null || mapView == null) {
                            return;
                        }
                        if (location == null) {
                            mapStatusValue.setText("No se pudo obtener tu ubicación.");
                            return;
                        }
                        updateLiveLocation(location.getLatitude(), location.getLongitude());
                        mapStatusValue.setText("Ubicación actualizada en el mapa.");
                    }
            );
        } catch (SecurityException exception) {
            mapStatusValue.setText("Android no permitió acceder a la ubicación.");
        }
    }

    private void assignCurrentLocationAsRouteStart(
            MapView routeMap,
            List<Overlay> routeOverlays,
            TextView pointName,
            TextView pointCoordinates
    ) {
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            pendingMapLocationAction = () -> assignCurrentLocationAsRouteStart(
                    routeMap,
                    routeOverlays,
                    pointName,
                    pointCoordinates
            );
            mapLocationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
            return;
        }

        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null) {
            mapStatusValue.setText("El servicio de ubicación no está disponible.");
            return;
        }
        String provider;
        try {
            if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                provider = LocationManager.GPS_PROVIDER;
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                provider = LocationManager.NETWORK_PROVIDER;
            } else {
                mapStatusValue.setText("Activa la ubicación para asignar el inicio.");
                return;
            }
            mapStatusValue.setText("Asignando tu ubicación como inicio…");
            locationManager.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(this),
                    location -> {
                        if (location == null || routeOverlays.size() < 2) {
                            mapStatusValue.setText("No se pudo asignar la ubicación actual.");
                            return;
                        }
                        ROUTE_COORDINATES[0][0] = location.getLatitude();
                        ROUTE_COORDINATES[0][1] = location.getLongitude();
                        GeoPoint startPoint = new GeoPoint(
                                location.getLatitude(),
                                location.getLongitude()
                        );
                        Marker startMarker = (Marker) routeOverlays.get(1);
                        startMarker.setPosition(startPoint);
                        startMarker.setTitle("Inicio · mi ubicación");
                        Polyline routeLine = (Polyline) routeOverlays.get(0);
                        List<GeoPoint> updatedRoute = new ArrayList<>();
                        for (double[] coordinate : ROUTE_COORDINATES) {
                            updatedRoute.add(new GeoPoint(coordinate[0], coordinate[1]));
                        }
                        routeLine.setPoints(updatedRoute);
                        pointName.setText("Inicio · mi ubicación");
                        pointCoordinates.setText(String.format(
                                Locale.getDefault(),
                                "%.4f, %.4f",
                                location.getLatitude(),
                                location.getLongitude()
                        ));
                        routeMap.getController().animateTo(startPoint);
                        routeMap.invalidate();
                        mapStatusValue.setText("Ubicación actual asignada como inicio.");
                    }
            );
        } catch (SecurityException exception) {
            mapStatusValue.setText("Android no permitió acceder a la ubicación.");
        }
    }

    private void toggleRadarOverlay(MapView targetMap, MaterialButton radarButton) {
        if (radarTilesOverlay != null) {
            targetMap.getOverlays().remove(radarTilesOverlay);
            if (radarTileProvider != null) {
                radarTileProvider.detach();
            }
            radarTilesOverlay = null;
            radarTileProvider = null;
            radarButton.setContentDescription("Radar oculto");
            setMapLayerButtonActive(radarButton, false);
            if (mapStatusValue != null) {
                mapStatusValue.setText("Radar meteorológico oculto.");
            }
            targetMap.invalidate();
            return;
        }
        if (radarLoading) {
            return;
        }

        radarLoading = true;
        radarButton.setEnabled(false);
        if (mapStatusValue != null) {
            mapStatusValue.setText("Cargando la última imagen del radar…");
        }
        weatherExecutor.execute(() -> {
            try {
                RadarClient.RadarFrame frame = RadarClient.fetchLatestFrame();
                mainHandler.post(() -> {
                    radarLoading = false;
                    radarButton.setEnabled(true);
                    if (mapView != targetMap) {
                        return;
                    }
                    XYTileSource tileSource = new XYTileSource(
                            "RainViewer-" + frame.time,
                            0,
                            7,
                            256,
                            "/2/1_1.png",
                            new String[]{frame.host + frame.path + "/256/"}
                    );
                    radarTileProvider = new MapTileProviderBasic(this, tileSource);
                    radarTilesOverlay = new TilesOverlay(radarTileProvider, this);
                    targetMap.getOverlays().add(0, radarTilesOverlay);
                    targetMap.invalidate();
                    radarButton.setContentDescription("Radar activo");
                    setMapLayerButtonActive(radarButton, true);
                    if (mapStatusValue != null) {
                        mapStatusValue.setText("Radar RainViewer actualizado · " + new SimpleDateFormat(
                                "HH:mm",
                                Locale.getDefault()
                        ).format(new Date(frame.time * 1000)));
                    }
                });
            } catch (IOException exception) {
                mainHandler.post(() -> {
                    radarLoading = false;
                    radarButton.setEnabled(true);
                    if (mapView == targetMap && mapStatusValue != null) {
                        mapStatusValue.setText("No se pudo cargar el radar. Revisa la conexión e inténtalo de nuevo.");
                    }
                });
            }
        });
    }

    private void updateHomeConnectionCard() {
        if (homeLocationAccuracyValue != null) {
            if (lastLocationTimeMillis <= 0) {
                homeLocationAccuracyValue.setText("Esperando ubicación");
                homeLocationUpdatedValue.setText("Aún sin datos");
            } else {
                String source = LocationManager.GPS_PROVIDER.equalsIgnoreCase(lastLocationProvider)
                        ? "GPS"
                        : "Red";
                String accuracy = lastLocationAccuracyMeters >= 0
                        ? String.format(Locale.getDefault(), "± %.0f m", lastLocationAccuracyMeters)
                        : "precisión no disponible";
                homeLocationAccuracyValue.setText(source + " · " + accuracy);
                String updatedAt = new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        .format(new Date(lastLocationTimeMillis));
                homeLocationUpdatedValue.setText("Último dato · " + updatedAt);
            }
        }

        if (homeConnectionStatusValue == null || homeConnectionStatusDotBackground == null) {
            return;
        }
        boolean connected = trackingStatus.startsWith("Conectado");
        String normalizedStatus = trackingStatus.toLowerCase(Locale.getDefault());
        boolean connecting = normalizedStatus.contains("conectando")
                || normalizedStatus.contains("reconexión")
                || normalizedStatus.contains("reintentando");
        boolean trackingRequested = TrackingPreferences.isTrackingRequested(this);
        String connectionLabel = connected
                ? "Conectado"
                : connecting
                        ? "Conectando"
                        : trackingRequested ? "Sin conexión" : "Inactivo";
        int statusColor = connected
                ? color(R.color.zrouter_success)
                : connecting
                        ? color(R.color.zrouter_cyan)
                        : trackingRequested
                                ? color(R.color.zrouter_error)
                                : color(R.color.zrouter_muted);
        homeConnectionStatusValue.setText(connectionLabel);
        homeConnectionStatusValue.setTextColor(statusColor);
        homeConnectionStatusDotBackground.setColor(statusColor);
        homeConnectionDetailValue.setText(trackingStatus);
    }

    private void updateLiveLocation(double latitude, double longitude) {
        if (mapView == null || latitude == 0 && longitude == 0) {
            return;
        }
        GeoPoint point = new GeoPoint(latitude, longitude);
        if (liveLocationMarker == null) {
            liveLocationMarker = new Marker(mapView);
            liveLocationMarker.setTitle("Ubicación actual");
            liveLocationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            mapView.getOverlays().add(liveLocationMarker);
        }
        liveLocationMarker.setPosition(point);
        mapView.getController().animateTo(point);
        mapView.invalidate();
    }

    private void requestTrackingStart() {
        if (TrackingPreferences.getOperatorCode(this).trim().isEmpty()) {
            startTripAfterTracking = false;
            showScreen(SCREEN_ACCESS);
            return;
        }
        ArrayList<String> missing = new ArrayList<>();
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!missing.isEmpty()) {
            permissionLauncher.launch(missing.toArray(new String[0]));
            return;
        }
        continueTrackingPermissionFlow();
    }

    private void continueTrackingPermissionFlow() {
        if (TrackingPreferences.shouldAutoStart(this)
                && !hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
            MaterialAlertDialogBuilder permissionDialog = new MaterialAlertDialogBuilder(this)
                    .setTitle("Permiso para reinicio automático")
                    .setMessage("Para reanudar el seguimiento después de reiniciar, Android requiere que permitas la ubicación todo el tiempo. También puedes iniciar solo mientras usas la app.")
                    .setNegativeButton("Solo ahora", (dialog, which) -> startTrackingService())
                    .setPositiveButton("Configurar", (dialog, which) -> {
                        pendingBackgroundPermissionStart = true;
                        openAppSettings();
                    });
            permissionDialog.setOnCancelListener(ignored -> startTripAfterTracking = false);
            permissionDialog.show();
            return;
        }
        startTrackingService();
    }

    private void startTrackingService() {
        try {
            TrackingForegroundService.startTracking(this);
            if (startTripAfterTracking) {
                long startedAt = System.currentTimeMillis();
                TrackingPreferences.setActiveTripStartedAt(this, startedAt);
                String tripMode = TrackingPreferences.getTripMode(this).trim();
                recordTripHistoryEvent(
                        "trip_started",
                        "Viaje iniciado",
                        tripMode.isEmpty() ? "Seguimiento de viaje iniciado." : tripMode,
                        startedAt
                );
                TripReminderReceiver.cancel(this);
                startTripAfterTracking = false;
            }
            trackingStatus = "Iniciando seguimiento…";
            showScreen(SCREEN_HOME);
        } catch (RuntimeException exception) {
            startTripAfterTracking = false;
            Snackbar.make(screenContainer, "Android no permitió iniciar el servicio. Revisa permisos y configuración.", Snackbar.LENGTH_LONG).show();
        }
    }

    private void beginTripNow() {
        if (TrackingPreferences.getActiveTripStartedAt(this) > 0) {
            Snackbar.make(screenContainer, "Ya hay un viaje en curso.", Snackbar.LENGTH_SHORT).show();
            return;
        }
        saveCurrentTripDetails();
        logisticsStore.resetRouteForNewTrip();
        startTripAfterTracking = true;
        requestTrackingStart();
    }

    private void finishTrip() {
        long startedAt = TrackingPreferences.getActiveTripStartedAt(this);
        if (startedAt > 0) {
            long finishedAt = System.currentTimeMillis();
            List<LocalLogisticsStore.Stop> stops = logisticsStore.getStops();
            int deliveredStops = 0;
            for (LocalLogisticsStore.Stop stop : stops) {
                if (stop.delivered) {
                    deliveredStops++;
                }
            }
            String detail = "Duración " + formatTripDuration(
                    Math.max(0, finishedAt - startedAt))
                    + " · Entregas " + deliveredStops + "/" + stops.size();
            recordTripHistoryEvent(
                    "trip_finished",
                    "Viaje finalizado",
                    detail,
                    finishedAt
            );
        }
        TrackingPreferences.setActiveTripStartedAt(this, 0);
        TrackingPreferences.startNextTripChecklist(this);
        startTripAfterTracking = false;
        if (TrackingPreferences.isTrackingRequested(this)) {
            TrackingForegroundService.stopTracking(this);
        }
        showScreen(SCREEN_HOME);
    }

    private void recordTripHistoryEvent(
            String type,
            String title,
            String detail,
            long createdAt
    ) {
        boolean hasLocation = hasRecentLocation(2 * 60_000L);
        try {
            logisticsStore.addOperationEvent(
                    type,
                    title,
                    detail,
                    hasLocation ? lastLocationLatitude : Double.NaN,
                    hasLocation ? lastLocationLongitude : Double.NaN,
                    createdAt
            );
            TrackingForegroundService.requestOperationEventSync(this);
        } catch (android.database.sqlite.SQLiteException exception) {
            android.util.Log.e("MainActivity", "Could not save trip history locally.", exception);
            Snackbar.make(
                    screenContainer,
                    "El viaje se guardó, pero no se pudo registrar en el historial.",
                    Snackbar.LENGTH_LONG
            ).show();
        }
    }

    private void showTripDatePicker() {
        new DatePickerDialog(
                this,
                (picker, year, month, dayOfMonth) -> {
                    selectedTripDateTime.set(Calendar.YEAR, year);
                    selectedTripDateTime.set(Calendar.MONTH, month);
                    selectedTripDateTime.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    tripDateTimeTouched = true;
                    updateTripSelectedTimeValue();
                },
                selectedTripDateTime.get(Calendar.YEAR),
                selectedTripDateTime.get(Calendar.MONTH),
                selectedTripDateTime.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTripTimePicker() {
        new TimePickerDialog(
                this,
                (picker, hourOfDay, minute) -> {
                    selectedTripDateTime.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    selectedTripDateTime.set(Calendar.MINUTE, minute);
                    selectedTripDateTime.set(Calendar.SECOND, 0);
                    selectedTripDateTime.set(Calendar.MILLISECOND, 0);
                    tripDateTimeTouched = true;
                    updateTripSelectedTimeValue();
                },
                selectedTripDateTime.get(Calendar.HOUR_OF_DAY),
                selectedTripDateTime.get(Calendar.MINUTE),
                android.text.format.DateFormat.is24HourFormat(this)
        ).show();
    }

    private void updateTripSelectedTimeValue() {
        if (tripSelectedTimeValue != null) {
            tripSelectedTimeValue.setText(formatTripDateTime(selectedTripDateTime.getTimeInMillis()));
        }
    }

    private String formatTripDateTime(long timestamp) {
        String formatted = new SimpleDateFormat(
                "EEEE d 'de' MMMM yyyy · HH:mm",
                new Locale("es", "MX")
        ).format(new Date(timestamp));
        return formatted.substring(0, 1).toUpperCase(new Locale("es", "MX"))
                + formatted.substring(1);
    }

    private void scheduleSelectedTrip() {
        saveCurrentTripDetails();
        long scheduledAt = selectedTripDateTime.getTimeInMillis();
        if (scheduledAt <= System.currentTimeMillis()) {
            Snackbar.make(screenContainer, "Elige una fecha y hora futuras para programar el recordatorio.",
                    Snackbar.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            pendingTripReminderAt = scheduledAt;
            tripNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        scheduleTripReminder(scheduledAt);
    }

    private void saveCurrentTripDetails() {
        saveTripDetailsFields();
        saveUnitDetailsFields();
    }

    private void saveTripDetailsFields() {
        if (tripFuelField == null || tripLoadDetailField == null
                || tripIncidentField == null) {
            return;
        }
        TrackingPreferences.saveTripDetails(
                this,
                inputValue(tripFuelField),
                selectedTripMode,
                inputValue(tripLoadDetailField),
                inputValue(tripIncidentField),
                TrackingPreferences.getUnitNumber(this),
                TrackingPreferences.getUnitPlate(this),
                TrackingPreferences.getUnitType(this),
                TrackingPreferences.getTripCompanions(this)
        );
    }

    private void saveUnitDetailsFields() {
        if (unitNumberField == null || unitPlateField == null
                || unitTypeField == null || tripCompanionsField == null) {
            return;
        }
        TrackingPreferences.saveTripDetails(
                this,
                TrackingPreferences.getTripFuel(this),
                TrackingPreferences.getTripMode(this),
                TrackingPreferences.getTripLoadDetail(this),
                TrackingPreferences.getTripIncident(this),
                inputValue(unitNumberField),
                inputValue(unitPlateField),
                inputValue(unitTypeField),
                inputValue(tripCompanionsField)
        );
    }

    private void setTripModeButtonActive(MaterialButton button, boolean active) {
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                active ? color(R.color.zrouter_violet) : color(R.color.zrouter_surface_alt)
        ));
        button.setTextColor(active ? Color.WHITE : color(R.color.zrouter_cyan));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(
                active ? color(R.color.zrouter_cyan) : color(R.color.zrouter_violet)
        ));
        button.setIconTint(android.content.res.ColorStateList.valueOf(
                active ? Color.WHITE : color(R.color.zrouter_cyan)
        ));
        button.setTextColor(active ? Color.WHITE : color(R.color.zrouter_cyan));
        button.setElevation(active ? dp(12) : dp(7));
        button.setTranslationZ(active ? dp(5) : dp(3));
        button.setStrokeWidth(active ? dp(2) : dp(1));
    }

    private void scheduleTripReminder(long scheduledAt) {
        if (scheduledAt <= System.currentTimeMillis()) {
            Snackbar.make(screenContainer, "La hora seleccionada ya pasó. Elige otra fecha u hora.",
                    Snackbar.LENGTH_LONG).show();
            return;
        }
        try {
            TripReminderReceiver.schedule(this, scheduledAt);
            if (tripScheduleStatusValue != null) {
                tripScheduleStatusValue.setText("Recordatorio: " + formatTripDateTime(scheduledAt));
            }
            Snackbar.make(screenContainer, "Recordatorio del viaje programado.", Snackbar.LENGTH_SHORT).show();
        } catch (IllegalStateException | SecurityException exception) {
            Snackbar.make(screenContainer, "No se pudo programar el recordatorio del viaje.",
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void openAppSettings() {
        Intent settings = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null)
        );
        startActivity(settings);
    }

    private void registerTrackingReceiver() {
        if (receiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(TrackingForegroundService.ACTION_STATUS);
        filter.addAction(TrackingForegroundService.ACTION_LOCATION_UPDATE);
        filter.addAction(TrackingForegroundService.ACTION_OPERATION_EVENT);
        ContextCompat.registerReceiver(this, trackingReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        receiverRegistered = true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        TrackingForegroundService.setChatScreenVisible(this, currentScreen == SCREEN_CHAT);
        TrackingForegroundService.setAppVisible(this, true);
        if (currentScreen == SCREEN_CHAT
                && !mainHandler.hasCallbacks(chatSyncRunnable)) {
            mainHandler.post(chatSyncRunnable);
        }
        lastMovementTimestamp = 0;
        filteredMovementAcceleration = 0;
        gravityInitialized = false;
        speedEstimator.reset();
        updateEstimatedSpeedMetric(0);
        updateMovementStatus(false);
        updateMovementSensorRegistration();
        registerTrackingReceiver();
        MdmPolicyManager.applyDeviceOwnerPolicy(this);
        refreshPermissionSummary();
        if (mapView != null) {
            mapView.onResume();
        }
        if (pendingBackgroundPermissionStart) {
            pendingBackgroundPermissionStart = false;
            if (hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
                startTrackingService();
            } else {
                startTripAfterTracking = false;
                Toast.makeText(this, "El seguimiento no se inició. Aún puedes iniciarlo solo mientras usas la app.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onStop() {
        TrackingForegroundService.setChatScreenVisible(this, false);
        TrackingForegroundService.setAppVisible(this, false);
        super.onStop();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        mainHandler.removeCallbacks(chatSyncRunnable);
        updateMovementSensorRegistration();
        lastMovementTimestamp = 0;
        filteredMovementAcceleration = 0;
        updateMovementStatus(false);
        if (mapView != null) {
            mapView.onPause();
        }
        super.onPause();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float x;
        float y;
        float z;
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            if (!gravityInitialized) {
                System.arraycopy(event.values, 0, gravityValues, 0, gravityValues.length);
                gravityInitialized = true;
                return;
            }
            for (int i = 0; i < gravityValues.length; i++) {
                gravityValues[i] = 0.8f * gravityValues[i] + 0.2f * event.values[i];
            }
            x = event.values[0] - gravityValues[0];
            y = event.values[1] - gravityValues[1];
            z = event.values[2] - gravityValues[2];
        } else {
            x = event.values[0];
            y = event.values[1];
            z = event.values[2];
        }

        float accelerationMagnitude = (float) Math.sqrt(x * x + y * y + z * z);
        updateEstimatedSpeedMetric(speedEstimator.update(x, y, z, event.timestamp));
        filteredMovementAcceleration = 0.55f * filteredMovementAcceleration
                + 0.45f * accelerationMagnitude;
        long now = SystemClock.elapsedRealtime();
        if (filteredMovementAcceleration >= MOVEMENT_THRESHOLD_METERS_PER_SECOND_SQUARED) {
            lastMovementTimestamp = now;
        }
        updateMovementStatus(lastMovementTimestamp > 0
                && now - lastMovementTimestamp <= MOVEMENT_RECENT_DURATION_MS);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void updateMovementSensorRegistration() {
        boolean shouldRegister = activityResumed
                && currentScreen == SCREEN_HOME
                && sensorManager != null
                && movementSensor != null;
        if (shouldRegister && !movementSensorRegistered) {
            movementSensorRegistered = sensorManager.registerListener(
                    this,
                    movementSensor,
                    SensorManager.SENSOR_DELAY_UI
            );
            if (!movementSensorRegistered) {
                if (movementStatusValue != null) {
                    movementStatusValue.setText(R.string.home_motion_unavailable);
                    movementStatusValue.setTextColor(color(R.color.zrouter_muted));
                }
            }
        } else if (!shouldRegister && movementSensorRegistered) {
            sensorManager.unregisterListener(this);
            movementSensorRegistered = false;
        }
    }

    private void updateMovementStatus(boolean moving) {
        if (movementStatusValue == null || movementSensor == null) {
            return;
        }
        movementStatusValue.setText(getString(moving
                ? R.string.home_motion_detected
                : R.string.home_motion_idle));
        movementStatusValue.setTextColor(color(moving
                ? R.color.zrouter_success
                : R.color.zrouter_muted));
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(chatSyncRunnable);
        chatExecutor.shutdownNow();
        pendingChatVoiceMessages.clear();
        if (chatTextToSpeech != null) {
            chatTextToSpeech.stop();
            chatTextToSpeech.shutdown();
            chatTextToSpeech = null;
        }
        weatherCurrentIcon = null;
        weatherTemperatureValue = null;
        weatherConditionValue = null;
        weatherHumidityValue = null;
        weatherForecastContainer = null;
        weatherStatusValue = null;
        tripChronometer = null;
        tripSelectedTimeValue = null;
        tripScheduleStatusValue = null;
        mapStatusValue = null;
        homeLocationAccuracyValue = null;
        homeLocationUpdatedValue = null;
        homeConnectionStatusValue = null;
        homeConnectionDetailValue = null;
        homeConnectionStatusDot = null;
        homeConnectionStatusDotBackground = null;
        homeRouteSummary = null;
        homeQueueSummary = null;
        operationRouteSummary = null;
        operationQueueSummary = null;
        operationStopsContainer = null;
        weatherExecutor.shutdownNow();
        if (receiverRegistered) {
            unregisterReceiver(trackingReceiver);
            receiverRegistered = false;
        }
        releaseMapView();
        if (buttonSoundPool != null) {
            buttonSoundPool.release();
            buttonSoundPool = null;
        }
        if (logisticsStore != null) {
            logisticsStore.close();
            logisticsStore = null;
        }
        super.onDestroy();
    }

    private void releaseMapView() {
        if (mapView != null) {
            mapView.onPause();
            mapView.onDetach();
            mapView = null;
            liveLocationMarker = null;
        }
        if (radarTileProvider != null) {
            radarTileProvider.detach();
            radarTileProvider = null;
        }
        radarTilesOverlay = null;
        radarLoading = false;
    }

    private LinearLayout verticalPage() {
        LinearLayout page = verticalColumn();
        page.setPadding(dp(16), dp(16), dp(16), dp(24));
        return page;
    }

    private LinearLayout verticalColumn() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout horizontalRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private ScrollView wrapScroll(View content) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(content);
        return scroll;
    }

    private MaterialCardView card() {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(20));
        card.setCardElevation(dp(5));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(color(R.color.zrouter_surface_alt));
        card.setCardBackgroundColor(color(R.color.zrouter_surface));
        card.setUseCompatPadding(true);
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    private LinearLayout cardBody(MaterialCardView card) {
        LinearLayout body = verticalColumn();
        body.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.addView(body, new MaterialCardView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return body;
    }

    private TextView text(String value, float size, int textColor, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(textColor);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private void addText(LinearLayout parent, String value, float size, int textColor, boolean bold) {
        TextView view = text(value, size, textColor, bold);
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(7);
        parent.addView(view, params);
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        addSpace(parent, 5);
        addText(parent, title, 16, Color.WHITE, true);
    }

    private void addDeviceDataRow(
            LinearLayout parent,
            String label,
            String value,
            int iconResource,
            boolean warning
    ) {
        LinearLayout row = horizontalRow();
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(color(warning ? R.color.zrouter_error : R.color.zrouter_cyan));
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setShape(GradientDrawable.OVAL);
        iconBackground.setColor(color(R.color.zrouter_surface_alt));
        icon.setBackground(iconBackground);
        row.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout details = verticalColumn();
        details.setPadding(dp(12), dp(2), 0, dp(2));
        addText(details, label, 11, color(R.color.zrouter_muted), false);
        TextView valueView = text(
                value == null || value.trim().isEmpty() ? "No disponible" : value,
                13,
                warning ? color(R.color.zrouter_error) : Color.WHITE,
                true
        );
        valueView.setTextIsSelectable(true);
        details.addView(valueView, matchWrap());
        row.addView(details, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        ));
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(12);
        parent.addView(row, params);
    }

    private TextInputLayout inputField(String hint, String value) {
        TextInputLayout field = new TextInputLayout(this);
        field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        field.setHint(hint);
        field.setBoxStrokeColor(color(R.color.zrouter_violet));
        field.setDefaultHintTextColor(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_muted)));
        TextInputEditText editText = new TextInputEditText(field.getContext());
        editText.setText(value);
        editText.setTextColor(Color.WHITE);
        editText.setHintTextColor(color(R.color.zrouter_muted));
        editText.setSingleLine(true);
        field.addView(editText, new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(10);
        field.setLayoutParams(params);
        return field;
    }

    private String inputValue(TextInputLayout layout) {
        EditText editText = layout.getEditText();
        return editText == null || editText.getText() == null
                ? ""
                : editText.getText().toString().trim();
    }

    private MaterialButton makeButton(String label, boolean primary) {
        MaterialButton button = new MaterialButton(this);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setCornerRadius(dp(14));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                primary ? color(R.color.zrouter_violet) : color(R.color.zrouter_surface_alt)
        ));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(color(R.color.zrouter_violet)));
        button.setStrokeWidth(dp(1));
        applyPressAnimation(button);
        return button;
    }

    private void addButton(LinearLayout parent, String label, Runnable action) {
        MaterialButton button = makeButton(label, true);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(6);
        parent.addView(button, params);
    }

    private View quickAction(String label, int icon, Runnable action) {
        MaterialCardView actionCard = new MaterialCardView(this);
        actionCard.setRadius(dp(14));
        actionCard.setCardElevation(dp(2));
        actionCard.setStrokeWidth(dp(1));
        actionCard.setStrokeColor(color(R.color.zrouter_violet));
        actionCard.setCardBackgroundColor(color(R.color.zrouter_surface_alt));
        actionCard.setRippleColor(android.content.res.ColorStateList.valueOf(
                adjustAlpha(color(R.color.zrouter_violet), 0.2f)
        ));
        actionCard.setClickable(true);
        actionCard.setFocusable(true);
        actionCard.setMinimumHeight(dp(72));

        LinearLayout content = verticalColumn();
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(6), dp(8), dp(6), dp(8));
        ImageView iconView = new ImageView(this);
        iconView.setImageResource(icon);
        iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconView.setColorFilter(color(R.color.zrouter_cyan));
        content.addView(iconView, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView title = text(label, 11, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(6);
        content.addView(title, titleParams);
        actionCard.addView(content, new MaterialCardView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        actionCard.setOnClickListener(view -> action.run());
        applyPressAnimation(actionCard);
        return actionCard;
    }

    private TextView pill(String label, int accent) {
        TextView pill = text(label, 10, accent, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(9), dp(6), dp(9), dp(6));
        GradientDrawable background = new GradientDrawable();
        background.setColor(adjustAlpha(accent, 0.12f));
        background.setCornerRadius(dp(30));
        background.setStroke(dp(1), adjustAlpha(accent, 0.5f));
        pill.setBackground(background);
        return pill;
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(color(R.color.zrouter_surface_alt));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
        );
        params.topMargin = dp(8);
        params.bottomMargin = dp(8);
        parent.addView(divider, params);
    }

    private void addSpace(LinearLayout parent, int heightDp) {
        View space = new View(this);
        parent.addView(space, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(heightDp)
        ));
    }

    private String displayOperatorName() {
        String name = TrackingPreferences.getOperatorName(this);
        return name.isEmpty() ? "Operador" : name;
    }

    private String initials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "Z";
        }
        String result = parts[0].substring(0, 1);
        if (parts.length > 1) {
            result += parts[parts.length - 1].substring(0, 1);
        }
        return result.toUpperCase();
    }

    private String routePlaceName(int index) {
        if (index == 0) {
            return "Ciudad de México";
        }
        if (index == 1) {
            return "Querétaro";
        }
        if (index == 2) {
            return "San Luis Potosí";
        }
        return "Monterrey, N.L.";
    }

    private int color(int resource) {
        return ContextCompat.getColor(this, resource);
    }

    private int adjustAlpha(int color, float factor) {
        return Color.argb(
                Math.round(Color.alpha(color) * factor),
                Color.red(color),
                Color.green(color),
                Color.blue(color)
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams weightedColumn() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1
        );
        params.setMarginEnd(dp(5));
        return params;
    }

    private static final class ChatMessage {
        private final long id;
        private final String sender;
        private final String text;
        private final boolean outgoing;
        private final boolean edited;

        ChatMessage(long id, String sender, String text, boolean outgoing, boolean edited) {
            this.id = id;
            this.sender = sender;
            this.text = text;
            this.outgoing = outgoing;
            this.edited = edited;
        }
    }

    private static final class PendingChatAttachment {
        private final String displayName;
        private final String mimeType;
        private final Uri uri;
        private final Bitmap thumbnail;

        PendingChatAttachment(String displayName, String mimeType, Uri uri, Bitmap thumbnail) {
            this.displayName = displayName;
            this.mimeType = mimeType;
            this.uri = uri;
            this.thumbnail = thumbnail;
        }
    }

    private final class FuelTankView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level;

        FuelTankView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            setMinimumHeight(dp(180));
        }

        void setLevel(int level) {
            this.level = Math.max(0, Math.min(100, level));
            setContentDescription("Contenedor de combustible al " + this.level + " por ciento");
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            float tankLeft = width * 0.24f;
            float tankTop = dp(22);
            float tankRight = width * 0.76f;
            float tankBottom = height - dp(22);
            float tankRadius = dp(22);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new android.graphics.LinearGradient(
                    tankLeft,
                    tankTop,
                    tankRight,
                    tankBottom,
                    new int[]{
                            color(R.color.zrouter_surface_alt),
                            color(R.color.zrouter_background),
                            color(R.color.zrouter_surface_alt)
                    },
                    null,
                    android.graphics.Shader.TileMode.CLAMP
            ));
            paint.setShadowLayer(dp(12), 0, dp(8),
                    adjustAlpha(Color.BLACK, 0.65f));
            canvas.drawRoundRect(
                    tankLeft,
                    tankTop,
                    tankRight,
                    tankBottom,
                    tankRadius,
                    tankRadius,
                    paint
            );
            paint.clearShadowLayer();
            paint.setShader(null);

            float fluidHeight = (tankBottom - tankTop) * level / 100f;
            float fluidTop = tankBottom - fluidHeight;
            android.graphics.RectF tankBounds = new android.graphics.RectF(
                    tankLeft,
                    tankTop,
                    tankRight,
                    tankBottom
            );
            canvas.save();
            android.graphics.Path tankClip = new android.graphics.Path();
            tankClip.addRoundRect(
                    tankBounds,
                    tankRadius,
                    tankRadius,
                    android.graphics.Path.Direction.CW
            );
            canvas.clipPath(tankClip);
            paint.setShader(new android.graphics.LinearGradient(
                    tankLeft,
                    fluidTop,
                    tankRight,
                    tankBottom,
                    new int[]{
                            color(R.color.zrouter_cyan),
                            color(R.color.zrouter_violet),
                            color(R.color.zrouter_cyan)
                    },
                    null,
                    android.graphics.Shader.TileMode.CLAMP
            ));
            canvas.drawRect(tankLeft, fluidTop, tankRight, tankBottom, paint);
            paint.setShader(null);

            paint.setColor(adjustAlpha(Color.WHITE, 0.35f));
            paint.setStrokeWidth(dp(2));
            paint.setStyle(Paint.Style.STROKE);
            android.graphics.Path wave = new android.graphics.Path();
            wave.moveTo(tankLeft, fluidTop);
            wave.cubicTo(
                    tankLeft + (tankRight - tankLeft) * 0.25f,
                    fluidTop - dp(5),
                    tankLeft + (tankRight - tankLeft) * 0.75f,
                    fluidTop + dp(5),
                    tankRight,
                    fluidTop
            );
            canvas.drawPath(wave, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(adjustAlpha(Color.WHITE, 0.25f));
            float bubbleX = tankLeft + (tankRight - tankLeft) * 0.34f;
            canvas.drawCircle(bubbleX, fluidTop + dp(28), dp(4), paint);
            canvas.drawCircle(bubbleX + dp(24), fluidTop + dp(48), dp(3), paint);
            canvas.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(adjustAlpha(color(R.color.zrouter_cyan), 0.9f));
            canvas.drawRoundRect(
                    tankLeft,
                    tankTop,
                    tankRight,
                    tankBottom,
                    tankRadius,
                    tankRadius,
                    paint
            );

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(R.color.zrouter_surface_alt));
            canvas.drawRoundRect(
                    tankLeft + (tankRight - tankLeft) * 0.30f,
                    tankTop - dp(10),
                    tankRight - (tankRight - tankLeft) * 0.30f,
                    tankTop + dp(8),
                    dp(5),
                    dp(5),
                    paint
            );
            paint.setColor(color(R.color.zrouter_cyan));
            canvas.drawRoundRect(
                    tankRight - dp(5),
                    tankTop + (tankBottom - tankTop) * 0.42f,
                    tankRight + dp(34),
                    tankTop + (tankBottom - tankTop) * 0.56f,
                    dp(7),
                    dp(7),
                    paint
            );
            paint.setColor(color(R.color.zrouter_violet));
            canvas.drawCircle(tankRight + dp(34), tankTop
                    + (tankBottom - tankTop) * 0.49f, dp(14), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(tankRight + dp(34), tankTop
                    + (tankBottom - tankTop) * 0.49f, dp(5), paint);

            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(24));
            paint.setColor(Color.WHITE);
            canvas.drawText(level + "%", width / 2f, height * 0.56f, paint);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(9));
            paint.setColor(color(R.color.zrouter_muted));
            canvas.drawText("CONTENEDOR DE COMBUSTIBLE", width / 2f,
                    height * 0.64f, paint);
        }
    }

    private final class BarChartView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float[] values = new float[0];
        private String[] labels = new String[0];

        BarChartView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setValues(float[] values) {
            this.values = values;
            invalidate();
        }

        void setLabels(String[] labels) {
            this.labels = labels;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            float chartBottom = height - dp(28);
            float chartTop = dp(12);
            float maxValue = 1f;
            for (float value : values) {
                maxValue = Math.max(maxValue, value);
            }

            paint.setColor(adjustAlpha(color(R.color.zrouter_muted), 0.18f));
            paint.setStrokeWidth(dp(1));
            for (int i = 0; i <= 4; i++) {
                float y = chartTop + (chartBottom - chartTop) * i / 4f;
                canvas.drawLine(dp(8), y, width - dp(8), y, paint);
            }

            if (values.length == 0) {
                return;
            }
            float slot = (width - dp(16)) / values.length;
            float barWidth = Math.min(dp(26), slot * 0.55f);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(10));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            for (int i = 0; i < values.length; i++) {
                float centerX = dp(8) + slot * (i + 0.5f);
                float barHeight = (chartBottom - chartTop) * values[i] / maxValue;
                float top = chartBottom - barHeight;
                paint.setColor(i == values.length - 1
                        ? color(R.color.zrouter_cyan)
                        : color(R.color.zrouter_violet));
                canvas.drawRoundRect(
                        centerX - barWidth / 2f,
                        top,
                        centerX + barWidth / 2f,
                        chartBottom,
                        dp(7),
                        dp(7),
                        paint
                );
                if (i < labels.length) {
                    paint.setColor(color(R.color.zrouter_muted));
                    canvas.drawText(labels[i], centerX, height - dp(8), paint);
                }
            }
        }
    }

    private final class RoutePreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path route = new Path();

        RoutePreview(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            paint.setShader(new android.graphics.LinearGradient(
                    0, 0, width, height,
                    color(R.color.zrouter_surface_alt),
                    color(R.color.zrouter_background),
                    android.graphics.Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(0, 0, width, height, dp(18), dp(18), paint);
            paint.setShader(null);

            paint.setColor(adjustAlpha(color(R.color.zrouter_cyan), 0.10f));
            paint.setStrokeWidth(dp(1));
            for (int x = dp(16); x < width; x += dp(28)) {
                canvas.drawLine(x, 0, x - dp(30), height, paint);
            }
            for (int y = dp(12); y < height; y += dp(25)) {
                canvas.drawLine(0, y, width, y + dp(8), paint);
            }

            route.reset();
            route.moveTo(width * 0.10f, height * 0.72f);
            route.cubicTo(width * 0.28f, height * 0.64f, width * 0.35f, height * 0.44f, width * 0.50f, height * 0.52f);
            route.cubicTo(width * 0.66f, height * 0.62f, width * 0.76f, height * 0.30f, width * 0.91f, height * 0.22f);
            paint.setColor(color(R.color.zrouter_violet));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(4));
            paint.setShadowLayer(dp(9), 0, 0, color(R.color.zrouter_violet));
            canvas.drawPath(route, paint);
            paint.clearShadowLayer();
            paint.setStyle(Paint.Style.FILL);

            float[] x = {0.10f, 0.37f, 0.63f, 0.91f};
            float[] y = {0.72f, 0.49f, 0.48f, 0.22f};
            for (int i = 0; i < x.length; i++) {
                float cx = width * x[i];
                float cy = height * y[i];
                paint.setColor(adjustAlpha(color(R.color.zrouter_cyan), 0.2f));
                canvas.drawCircle(cx, cy, dp(12), paint);
                paint.setColor(color(R.color.zrouter_cyan));
                canvas.drawCircle(cx, cy, dp(5), paint);
                paint.setTextSize(dp(10));
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                canvas.drawText(ROUTE_NAMES[i], cx + dp(8), cy - dp(8), paint);
            }
        }
    }
}
