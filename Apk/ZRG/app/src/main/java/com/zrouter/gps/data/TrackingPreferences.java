package com.zrouter.gps.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.zrouter.gps.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class TrackingPreferences {
    private static final String PREFERENCES = "zrouter_tracking";
    private static final String OPERATOR_AUTH_PREFERENCES = "zrouter_operator_auth";
    private static final String KEY_ENDPOINT = "socketio_endpoint";
    private static final String KEY_OPERATOR_NAME = "operator_name";
    private static final String KEY_OPERATOR_CODE = "operator_code";
    private static final String KEY_OPERATOR_PHONE = "operator_phone";
    private static final String KEY_OPERATOR_EMAIL = "operator_email";
    private static final String KEY_OPERATOR_UNIT = "operator_unit";
    private static final String KEY_OPERATOR_SHIFT = "operator_shift";
    private static final String KEY_OPERATOR_LICENSE = "operator_license";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_AUTO_START = "auto_start_on_boot";
    private static final String KEY_TRACKING_REQUESTED = "tracking_requested";
    private static final String KEY_APP_HEAD_ENABLED = "app_head_enabled";
    private static final String KEY_APP_VISIBLE = "app_visible";
    private static final String KEY_UNREAD_CHAT_MESSAGES = "unread_chat_messages";
    private static final String KEY_CHAT_VOICE_MODE = "chat_voice_mode";
    private static final String KEY_CHAT_BACKGROUND_ENABLED = "chat_background_enabled";
    private static final String KEY_CHAT_SCREEN_VISIBLE = "chat_screen_visible";
    private static final String KEY_TEAM_CHAT_LAST_MESSAGE_ID = "team_chat_last_message_id";
    private static final String KEY_TEAM_CHAT_CURSOR_INITIALIZED = "team_chat_cursor_initialized";
    private static final String KEY_ACTIVE_TRIP_STARTED_AT = "active_trip_started_at";
    private static final String KEY_TRIP_CHECKLIST_ID = "trip_checklist_id";
    private static final String KEY_SCHEDULED_TRIP_AT = "scheduled_trip_at";
    private static final String KEY_BUTTON_SOUND_ENABLED = "button_sound_enabled";
    private static final String KEY_PANIC_BUTTON_HIDDEN = "panic_button_hidden";
    private static final String KEY_TRIP_FUEL = "trip_fuel";
    private static final String KEY_TRIP_MODE = "trip_mode";
    private static final String KEY_TRIP_LOAD_DETAIL = "trip_load_detail";
    private static final String KEY_TRIP_INCIDENT = "trip_incident";
    private static final String KEY_UNIT_NUMBER = "unit_number";
    private static final String KEY_UNIT_PLATE = "unit_plate";
    private static final String KEY_UNIT_TYPE = "unit_type";
    private static final String KEY_TRIP_COMPANIONS = "trip_companions";
    private static final String KEY_CUSTODIANS = "custodians";
    private static final String KEY_LOCAL_OPERATOR_EMAIL = "local_operator_email";
    private static final String KEY_LOCAL_OPERATOR_SALT = "local_operator_salt";
    private static final String KEY_LOCAL_OPERATOR_HASH = "local_operator_hash";
    private static final String KEY_LOCAL_OPERATOR_AUTHENTICATED = "local_operator_authenticated";
    private static final String KEY_OPERATOR_ONBOARDING_SKIPPED = "operator_onboarding_skipped";

    public static final int CHAT_VOICE_ANNOUNCE = 1;
    public static final int CHAT_VOICE_READ_MESSAGE = 2;

    public static final class Custodian {
        public final String firstName;
        public final String lastName;
        public final String age;
        public final String militaryId;
        public final String email;
        public final String phone;
        public final String medicalUnit;
        public final boolean carriesWeapon;

        public Custodian(
                String firstName,
                String lastName,
                String age,
                String militaryId,
                String email,
                String phone,
                String medicalUnit,
                boolean carriesWeapon
        ) {
            this.firstName = firstName;
            this.lastName = lastName;
            this.age = age;
            this.militaryId = militaryId;
            this.email = email;
            this.phone = phone;
            this.medicalUnit = medicalUnit;
            this.carriesWeapon = carriesWeapon;
        }

        public String fullName() {
            return (firstName + " " + lastName).trim();
        }
    }

    private TrackingPreferences() {
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static SharedPreferences operatorAuthPreferences(Context context) {
        return context.getSharedPreferences(OPERATOR_AUTH_PREFERENCES, Context.MODE_PRIVATE);
    }

    public static String getEndpoint(Context context) {
        String endpoint = preferences(context).getString(KEY_ENDPOINT, "");
        if (endpoint == null
                || endpoint.trim().isEmpty()
                || endpoint.toLowerCase(Locale.ROOT).contains(".ngrok-free.app")) {
            return BuildConfig.DJANGO_BASE_URL;
        }
        return endpoint;
    }

    public static boolean hasLocalOperatorAccount(Context context) {
        return !operatorAuthPreferences(context)
                .getString(KEY_LOCAL_OPERATOR_EMAIL, "").isEmpty();
    }

    public static String getLocalOperatorEmail(Context context) {
        return operatorAuthPreferences(context).getString(KEY_LOCAL_OPERATOR_EMAIL, "");
    }

    public static boolean isLocalOperatorAuthenticated(Context context) {
        return operatorAuthPreferences(context)
                .getBoolean(KEY_LOCAL_OPERATOR_AUTHENTICATED, false);
    }

    public static void setLocalOperatorAuthenticated(Context context, boolean authenticated) {
        operatorAuthPreferences(context).edit()
                .putBoolean(KEY_LOCAL_OPERATOR_AUTHENTICATED, authenticated)
                .apply();
    }

    public static void registerLocalOperator(
            Context context,
            String email,
            char[] password
    ) throws GeneralSecurityException {
        if (hasLocalOperatorAccount(context)) {
            throw new IllegalStateException("A local operator account already exists.");
        }
        byte[] salt = LocalOperatorCredentials.createSalt();
        byte[] hash = null;
        try {
            hash = LocalOperatorCredentials.deriveHash(password, salt);
            operatorAuthPreferences(context).edit()
                    .putString(KEY_LOCAL_OPERATOR_EMAIL, normalizeEmail(email))
                    .putString(KEY_LOCAL_OPERATOR_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(KEY_LOCAL_OPERATOR_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putBoolean(KEY_LOCAL_OPERATOR_AUTHENTICATED, true)
                    .apply();
        } finally {
            LocalOperatorCredentials.clear(salt);
            if (hash != null) {
                LocalOperatorCredentials.clear(hash);
            }
        }
    }

    public static boolean authenticateLocalOperator(
            Context context,
            String email,
            char[] password
    ) throws GeneralSecurityException {
        SharedPreferences stored = operatorAuthPreferences(context);
        String accountEmail = stored.getString(KEY_LOCAL_OPERATOR_EMAIL, "");
        if (!normalizeEmail(email).equals(accountEmail)) {
            return false;
        }
        String encodedSalt = stored.getString(KEY_LOCAL_OPERATOR_SALT, "");
        String encodedHash = stored.getString(KEY_LOCAL_OPERATOR_HASH, "");
        if (encodedSalt.isEmpty() || encodedHash.isEmpty()) {
            throw new IllegalStateException("Local operator credentials are incomplete.");
        }

        byte[] salt;
        byte[] expectedHash;
        try {
            salt = Base64.decode(encodedSalt, Base64.NO_WRAP);
            expectedHash = Base64.decode(encodedHash, Base64.NO_WRAP);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Local operator credentials are invalid.", exception);
        }
        byte[] actualHash = null;
        try {
            actualHash = LocalOperatorCredentials.deriveHash(password, salt);
            return MessageDigest.isEqual(expectedHash, actualHash);
        } finally {
            LocalOperatorCredentials.clear(salt);
            LocalOperatorCredentials.clear(expectedHash);
            if (actualHash != null) {
                LocalOperatorCredentials.clear(actualHash);
            }
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public static void setEndpoint(Context context, String endpoint) {
        preferences(context).edit().putString(KEY_ENDPOINT, endpoint.trim()).apply();
    }

    public static String getOperatorName(Context context) {
        return preferences(context).getString(KEY_OPERATOR_NAME, "");
    }

    public static String getOperatorCode(Context context) {
        return preferences(context).getString(KEY_OPERATOR_CODE, "");
    }

    public static String getOperatorPhone(Context context) {
        return preferences(context).getString(KEY_OPERATOR_PHONE, "");
    }

    public static String getOperatorEmail(Context context) {
        return preferences(context).getString(KEY_OPERATOR_EMAIL, "");
    }

    public static String getOperatorUnit(Context context) {
        return preferences(context).getString(KEY_OPERATOR_UNIT, "");
    }

    public static String getOperatorShift(Context context) {
        return preferences(context).getString(KEY_OPERATOR_SHIFT, "");
    }

    public static String getOperatorLicense(Context context) {
        return preferences(context).getString(KEY_OPERATOR_LICENSE, "");
    }

    public static void saveOperator(Context context, String name, String code) {
        preferences(context).edit()
                .putString(KEY_OPERATOR_NAME, name.trim())
                .putString(KEY_OPERATOR_CODE, code.trim())
                .apply();
    }

    public static void saveOperatorProfile(
            Context context,
            String name,
            String code,
            String phone,
            String email,
            String unit,
            String shift,
            String license
    ) {
        preferences(context).edit()
                .putString(KEY_OPERATOR_NAME, name.trim())
                .putString(KEY_OPERATOR_CODE, code.trim())
                .putString(KEY_OPERATOR_PHONE, phone.trim())
                .putString(KEY_OPERATOR_EMAIL, email.trim())
                .putString(KEY_OPERATOR_UNIT, unit.trim())
                .putString(KEY_OPERATOR_SHIFT, shift.trim())
                .putString(KEY_OPERATOR_LICENSE, license.trim())
                .apply();
    }

    public static boolean shouldAutoStart(Context context) {
        return preferences(context).getBoolean(KEY_AUTO_START, true);
    }

    public static void setAutoStart(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_AUTO_START, enabled).apply();
    }

    public static boolean isTrackingRequested(Context context) {
        return preferences(context).getBoolean(KEY_TRACKING_REQUESTED, false);
    }

    public static void setTrackingRequested(Context context, boolean requested) {
        preferences(context).edit().putBoolean(KEY_TRACKING_REQUESTED, requested).apply();
    }

    public static boolean isAppHeadEnabled(Context context) {
        return preferences(context).getBoolean(KEY_APP_HEAD_ENABLED, false);
    }

    public static void setAppHeadEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_APP_HEAD_ENABLED, enabled).apply();
    }

    public static boolean isAppVisible(Context context) {
        return preferences(context).getBoolean(KEY_APP_VISIBLE, false);
    }

    public static void setAppVisible(Context context, boolean visible) {
        preferences(context).edit().putBoolean(KEY_APP_VISIBLE, visible).apply();
    }

    public static synchronized int getUnreadChatMessages(Context context) {
        return Math.max(0, preferences(context).getInt(KEY_UNREAD_CHAT_MESSAGES, 0));
    }

    public static synchronized int incrementUnreadChatMessages(Context context) {
        int unread = getUnreadChatMessages(context);
        if (unread < Integer.MAX_VALUE) {
            unread++;
        }
        preferences(context).edit().putInt(KEY_UNREAD_CHAT_MESSAGES, unread).apply();
        return unread;
    }

    public static synchronized void clearUnreadChatMessages(Context context) {
        preferences(context).edit().putInt(KEY_UNREAD_CHAT_MESSAGES, 0).apply();
    }

    public static int getChatVoiceMode(Context context) {
        int mode = preferences(context).getInt(KEY_CHAT_VOICE_MODE, CHAT_VOICE_ANNOUNCE);
        return mode == CHAT_VOICE_READ_MESSAGE ? mode : CHAT_VOICE_ANNOUNCE;
    }

    public static void setChatVoiceMode(Context context, int mode) {
        int safeMode = mode == CHAT_VOICE_READ_MESSAGE
                ? CHAT_VOICE_READ_MESSAGE : CHAT_VOICE_ANNOUNCE;
        preferences(context).edit().putInt(KEY_CHAT_VOICE_MODE, safeMode).apply();
    }

    public static boolean isChatBackgroundEnabled(Context context) {
        return preferences(context).getBoolean(KEY_CHAT_BACKGROUND_ENABLED, false);
    }

    public static void setChatBackgroundEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_CHAT_BACKGROUND_ENABLED, enabled).apply();
    }

    public static boolean isChatScreenVisible(Context context) {
        return preferences(context).getBoolean(KEY_CHAT_SCREEN_VISIBLE, false);
    }

    public static void setChatScreenVisible(Context context, boolean visible) {
        preferences(context).edit().putBoolean(KEY_CHAT_SCREEN_VISIBLE, visible).apply();
    }

    public static long getTeamChatLastMessageId(Context context) {
        return Math.max(0, preferences(context).getLong(KEY_TEAM_CHAT_LAST_MESSAGE_ID, 0));
    }

    public static boolean isTeamChatCursorInitialized(Context context) {
        return preferences(context).getBoolean(KEY_TEAM_CHAT_CURSOR_INITIALIZED, false);
    }

    public static void setTeamChatLastMessageId(Context context, long messageId) {
        preferences(context).edit()
                .putLong(KEY_TEAM_CHAT_LAST_MESSAGE_ID, Math.max(0, messageId))
                .putBoolean(KEY_TEAM_CHAT_CURSOR_INITIALIZED, true)
                .apply();
    }

    public static long getActiveTripStartedAt(Context context) {
        return preferences(context).getLong(KEY_ACTIVE_TRIP_STARTED_AT, 0);
    }

    public static void setActiveTripStartedAt(Context context, long startedAt) {
        preferences(context).edit().putLong(KEY_ACTIVE_TRIP_STARTED_AT, startedAt).apply();
    }

    public static long getTripChecklistId(Context context) {
        SharedPreferences stored = preferences(context);
        long checklistId = stored.getLong(KEY_TRIP_CHECKLIST_ID, 1L);
        if (checklistId <= 0) {
            checklistId = 1L;
            stored.edit().putLong(KEY_TRIP_CHECKLIST_ID, checklistId).apply();
        }
        return checklistId;
    }

    public static void startNextTripChecklist(Context context) {
        long currentId = getTripChecklistId(context);
        long nextId = Math.max(System.currentTimeMillis(), currentId + 1);
        preferences(context).edit().putLong(KEY_TRIP_CHECKLIST_ID, nextId).apply();
    }

    public static long getScheduledTripAt(Context context) {
        return preferences(context).getLong(KEY_SCHEDULED_TRIP_AT, 0);
    }

    public static void setScheduledTripAt(Context context, long scheduledAt) {
        preferences(context).edit().putLong(KEY_SCHEDULED_TRIP_AT, scheduledAt).apply();
    }

    public static boolean isButtonSoundEnabled(Context context) {
        return preferences(context).getBoolean(KEY_BUTTON_SOUND_ENABLED, true);
    }

    public static void setButtonSoundEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_BUTTON_SOUND_ENABLED, enabled).apply();
    }

    public static boolean isPanicButtonHidden(Context context) {
        return preferences(context).getBoolean(KEY_PANIC_BUTTON_HIDDEN, false);
    }

    public static void setPanicButtonHidden(Context context, boolean hidden) {
        preferences(context).edit().putBoolean(KEY_PANIC_BUTTON_HIDDEN, hidden).apply();
    }

    public static String getTripFuel(Context context) {
        return preferences(context).getString(KEY_TRIP_FUEL, "");
    }

    public static String getTripMode(Context context) {
        return preferences(context).getString(KEY_TRIP_MODE, "");
    }

    public static String getTripLoadDetail(Context context) {
        return preferences(context).getString(KEY_TRIP_LOAD_DETAIL, "");
    }

    public static String getTripIncident(Context context) {
        return preferences(context).getString(KEY_TRIP_INCIDENT, "");
    }

    public static String getUnitNumber(Context context) {
        return preferences(context).getString(KEY_UNIT_NUMBER, "");
    }

    public static String getUnitPlate(Context context) {
        return preferences(context).getString(KEY_UNIT_PLATE, "");
    }

    public static String getUnitType(Context context) {
        return preferences(context).getString(KEY_UNIT_TYPE, "");
    }

    public static String getTripCompanions(Context context) {
        return preferences(context).getString(KEY_TRIP_COMPANIONS, "");
    }

    public static List<Custodian> getCustodians(Context context) {
        String serialized = preferences(context).getString(KEY_CUSTODIANS, "[]");
        List<Custodian> custodians = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(serialized);
            for (int index = 0; index < entries.length(); index++) {
                JSONObject entry = entries.optJSONObject(index);
                if (entry == null) {
                    throw new JSONException("Custodian entry must be an object");
                }
                custodians.add(new Custodian(
                        entry.optString("firstName", ""),
                        entry.optString("lastName", ""),
                        entry.optString("age", ""),
                        entry.optString("militaryId", ""),
                        entry.optString("email", ""),
                        entry.optString("phone", ""),
                        entry.optString("medicalUnit", ""),
                        entry.optBoolean("carriesWeapon", false)
                ));
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("Unable to read saved custodians", exception);
        }
        return custodians;
    }

    public static void saveCustodians(Context context, List<Custodian> custodians) {
        JSONArray entries = new JSONArray();
        try {
            for (Custodian custodian : custodians) {
                JSONObject entry = new JSONObject();
                entry.put("firstName", custodian.firstName);
                entry.put("lastName", custodian.lastName);
                entry.put("age", custodian.age);
                entry.put("militaryId", custodian.militaryId);
                entry.put("email", custodian.email);
                entry.put("phone", custodian.phone);
                entry.put("medicalUnit", custodian.medicalUnit);
                entry.put("carriesWeapon", custodian.carriesWeapon);
                entries.put(entry);
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("Unable to save custodians", exception);
        }
        preferences(context).edit().putString(KEY_CUSTODIANS, entries.toString()).apply();
    }

    public static void saveTripDetails(
            Context context,
            String fuel,
            String mode,
            String loadDetail,
            String incident,
            String unitNumber,
            String unitPlate,
            String unitType,
            String companions
    ) {
        preferences(context).edit()
                .putString(KEY_TRIP_FUEL, fuel.trim())
                .putString(KEY_TRIP_MODE, mode.trim())
                .putString(KEY_TRIP_LOAD_DETAIL, loadDetail.trim())
                .putString(KEY_TRIP_INCIDENT, incident.trim())
                .putString(KEY_UNIT_NUMBER, unitNumber.trim())
                .putString(KEY_UNIT_PLATE, unitPlate.trim())
                .putString(KEY_UNIT_TYPE, unitType.trim())
                .putString(KEY_TRIP_COMPANIONS, companions.trim())
                .apply();
    }

    public static boolean isOperatorOnboardingComplete(Context context) {
        return !getOperatorCode(context).isEmpty()
                || preferences(context).getBoolean(KEY_OPERATOR_ONBOARDING_SKIPPED, false);
    }

    public static void setOperatorOnboardingSkipped(Context context, boolean skipped) {
        preferences(context).edit()
                .putBoolean(KEY_OPERATOR_ONBOARDING_SKIPPED, skipped)
                .apply();
    }

    public static String getDeviceId(Context context) {
        SharedPreferences preferences = preferences(context);
        String deviceId = preferences.getString(KEY_DEVICE_ID, "");
        if (deviceId == null || deviceId.isEmpty()) {
            deviceId = UUID.randomUUID().toString();
            preferences.edit().putString(KEY_DEVICE_ID, deviceId).apply();
        }
        return deviceId;
    }
}
