package com.zrouter.gps.admin;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class ZRouterDeviceAdminReceiver extends DeviceAdminReceiver {
    private static final String TAG = "ZRouterDeviceAdmin";

    @Override
    public void onEnabled(Context context, Intent intent) {
        super.onEnabled(context, intent);
        if (!MdmPolicyManager.applyDeviceOwnerPolicy(context)) {
            Log.w(TAG, "Device Owner policy was not applied.");
        }
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        super.onDisabled(context, intent);
        Log.i(TAG, "ZRouter device administration was disabled.");
    }
}
