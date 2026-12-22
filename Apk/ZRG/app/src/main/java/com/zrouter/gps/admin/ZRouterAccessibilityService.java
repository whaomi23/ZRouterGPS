package com.zrouter.gps.admin;

import android.accessibilityservice.AccessibilityService;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public class ZRouterAccessibilityService extends AccessibilityService {
    private static final long TOAST_INTERVAL_MS = 10_000L;
    private long lastToastAt;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null
                || !getPackageName().contentEquals(event.getPackageName())) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastToastAt < TOAST_INTERVAL_MS) {
            return;
        }
        lastToastAt = now;
        Toast.makeText(this, "ZRouter GPS activo", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onInterrupt() {
    }
}
