package com.zrouter.gps.admin;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

public final class MdmPolicyManager {
    private static final String TAG = "ZRouterMdmPolicy";

    private MdmPolicyManager() {
    }

    public static ComponentName adminComponent(Context context) {
        return new ComponentName(context, ZRouterDeviceAdminReceiver.class);
    }

    public static boolean isDeviceOwner(Context context) {
        DevicePolicyManager policyManager = policyManager(context);
        return policyManager != null
                && policyManager.isDeviceOwnerApp(context.getPackageName());
    }

    public static boolean applyDeviceOwnerPolicy(Context context) {
        DevicePolicyManager policyManager = policyManager(context);
        if (policyManager == null
                || !policyManager.isDeviceOwnerApp(context.getPackageName())) {
            return false;
        }

        ComponentName admin = adminComponent(context);
        if (!policyManager.isAdminActive(admin)) {
            Log.w(TAG, "Device Owner is active, but ZRouter Device Admin is not enabled.");
            return false;
        }

        try {
            policyManager.setUninstallBlocked(admin, context.getPackageName(), true);
            return policyManager.isUninstallBlocked(admin, context.getPackageName());
        } catch (SecurityException exception) {
            Log.e(TAG, "Android denied the Device Owner uninstall policy.", exception);
            return false;
        }
    }

    public static String getStatus(Context context) {
        DevicePolicyManager policyManager = policyManager(context);
        if (policyManager == null
                || !policyManager.isDeviceOwnerApp(context.getPackageName())) {
            return "Device Owner no activo";
        }
        if (!policyManager.isAdminActive(adminComponent(context))) {
            return "Device Owner activo · administrador no habilitado";
        }
        try {
            return policyManager.isUninstallBlocked(
                    adminComponent(context),
                    context.getPackageName()
            ) ? "Desinstalación bloqueada" : "Protección pendiente";
        } catch (SecurityException exception) {
            Log.e(TAG, "Could not read the uninstall policy.", exception);
            return "Estado no disponible";
        }
    }

    private static DevicePolicyManager policyManager(Context context) {
        Object service = context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return service instanceof DevicePolicyManager
                ? (DevicePolicyManager) service
                : null;
    }
}
