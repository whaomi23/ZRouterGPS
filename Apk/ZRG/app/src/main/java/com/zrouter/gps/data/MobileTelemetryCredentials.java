package com.zrouter.gps.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class MobileTelemetryCredentials {
    private static final String PREFERENCES = "zrouter_telemetry_auth";
    private static final String KEY_TOKEN = "encrypted_device_token";
    private static final String KEY_JWT_ACCESS = "encrypted_jwt_access";
    private static final String KEY_JWT_REFRESH = "encrypted_jwt_refresh";
    private static final String KEY_ALIAS = "zrouter_mobile_telemetry_token";
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private MobileTelemetryCredentials() {
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(
                PREFERENCES,
                Context.MODE_PRIVATE
        );
    }

    public static boolean hasToken(Context context) {
        return preferences(context).contains(KEY_TOKEN);
    }

    public static void saveToken(Context context, String token)
            throws GeneralSecurityException, IOException {
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalArgumentException("The server token cannot be empty.");
        }
        saveEncryptedValue(context, KEY_TOKEN, token);
    }

    public static String getToken(Context context)
            throws GeneralSecurityException, IOException {
        return getEncryptedValue(context, KEY_TOKEN);
    }

    public static boolean hasJwtTokens(Context context) {
        SharedPreferences stored = preferences(context);
        return !stored.getString(KEY_JWT_ACCESS, "").isEmpty()
                && !stored.getString(KEY_JWT_REFRESH, "").isEmpty();
    }

    public static void saveJwtTokens(Context context, String access, String refresh)
            throws GeneralSecurityException, IOException {
        if (access == null || access.trim().isEmpty()
                || refresh == null || refresh.trim().isEmpty()) {
            throw new IllegalArgumentException("JWT access and refresh tokens cannot be empty.");
        }
        String encryptedAccess = encrypt(access);
        String encryptedRefresh = encrypt(refresh);
        if (!preferences(context).edit()
                .putString(KEY_JWT_ACCESS, encryptedAccess)
                .putString(KEY_JWT_REFRESH, encryptedRefresh)
                .commit()) {
            throw new IOException("Unable to persist the encrypted JWT tokens.");
        }
    }

    public static String getJwtAccessToken(Context context)
            throws GeneralSecurityException, IOException {
        return getEncryptedValue(context, KEY_JWT_ACCESS);
    }

    public static String getJwtRefreshToken(Context context)
            throws GeneralSecurityException, IOException {
        return getEncryptedValue(context, KEY_JWT_REFRESH);
    }

    public static void clearJwtTokens(Context context) {
        preferences(context).edit()
                .remove(KEY_JWT_ACCESS)
                .remove(KEY_JWT_REFRESH)
                .apply();
    }

    private static void saveEncryptedValue(Context context, String key, String value)
            throws GeneralSecurityException, IOException {
        String encryptedValue = encrypt(value);
        if (!preferences(context).edit().putString(key, encryptedValue).commit()) {
            throw new IOException("Unable to persist the encrypted server token.");
        }
    }

    private static String encrypt(String value)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] plaintext = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] ciphertext = null;
        byte[] iv = cipher.getIV();
        try {
            ciphertext = cipher.doFinal(plaintext);
            return Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":"
                    + Base64.encodeToString(ciphertext, Base64.NO_WRAP);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
            Arrays.fill(iv, (byte) 0);
            if (ciphertext != null) {
                Arrays.fill(ciphertext, (byte) 0);
            }
        }
    }

    private static String getEncryptedValue(Context context, String key)
            throws GeneralSecurityException, IOException {
        String encryptedValue = preferences(context).getString(key, "");
        if (encryptedValue.isEmpty()) {
            return "";
        }
        String[] parts = encryptedValue.split(":", 2);
        if (parts.length != 2) {
            throw new IOException("The saved server token is malformed.");
        }
        byte[] iv;
        byte[] ciphertext;
        try {
            iv = Base64.decode(parts[0], Base64.NO_WRAP);
            ciphertext = Base64.decode(parts[1], Base64.NO_WRAP);
        } catch (IllegalArgumentException exception) {
            throw new IOException("The saved server token is malformed.", exception);
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        );
        try {
            byte[] plaintext = cipher.doFinal(ciphertext);
            try {
                return new String(plaintext, java.nio.charset.StandardCharsets.UTF_8);
            } finally {
                Arrays.fill(plaintext, (byte) 0);
            }
        } finally {
            Arrays.fill(ciphertext, (byte) 0);
            Arrays.fill(iv, (byte) 0);
        }
    }

    public static void clearToken(Context context) {
        preferences(context).edit().remove(KEY_TOKEN).apply();
    }

    private static SecretKey getOrCreateKey()
            throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        }

        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
        );
        generator.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
