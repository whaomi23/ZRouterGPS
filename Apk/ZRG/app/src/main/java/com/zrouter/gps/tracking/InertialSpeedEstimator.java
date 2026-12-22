package com.zrouter.gps.tracking;

public final class InertialSpeedEstimator {
    private static final float COMPONENT_DEADBAND = 0.15f;
    private static final float STATIONARY_ACCELERATION = 0.35f;
    private static final long STATIONARY_RESET_NANOS = 1_200_000_000L;
    private static final float MAX_SAMPLE_SECONDS = 0.25f;

    private float velocityX;
    private float velocityY;
    private float velocityZ;
    private long lastTimestampNanos;
    private long stationarySinceNanos;

    public float update(
            float accelerationX,
            float accelerationY,
            float accelerationZ,
            long timestampNanos
    ) {
        if (lastTimestampNanos == 0) {
            lastTimestampNanos = timestampNanos;
            return getSpeedKmh();
        }

        float deltaSeconds = (timestampNanos - lastTimestampNanos) / 1_000_000_000f;
        lastTimestampNanos = timestampNanos;
        if (deltaSeconds <= 0 || deltaSeconds > MAX_SAMPLE_SECONDS) {
            return getSpeedKmh();
        }

        float magnitude = (float) Math.sqrt(
                accelerationX * accelerationX
                        + accelerationY * accelerationY
                        + accelerationZ * accelerationZ
        );
        if (magnitude < STATIONARY_ACCELERATION) {
            if (stationarySinceNanos == 0) {
                stationarySinceNanos = timestampNanos;
            } else if (timestampNanos - stationarySinceNanos >= STATIONARY_RESET_NANOS) {
                resetVelocity();
            }
        } else {
            stationarySinceNanos = 0;
        }

        velocityX += applyDeadband(accelerationX) * deltaSeconds;
        velocityY += applyDeadband(accelerationY) * deltaSeconds;
        velocityZ += applyDeadband(accelerationZ) * deltaSeconds;
        return getSpeedKmh();
    }

    public float getSpeedKmh() {
        float speedMetersPerSecond = (float) Math.sqrt(
                velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ
        );
        return speedMetersPerSecond * 3.6f;
    }

    public void reset() {
        resetVelocity();
        lastTimestampNanos = 0;
        stationarySinceNanos = 0;
    }

    private void resetVelocity() {
        velocityX = 0;
        velocityY = 0;
        velocityZ = 0;
    }

    private float applyDeadband(float acceleration) {
        return Math.abs(acceleration) < COMPONENT_DEADBAND ? 0 : acceleration;
    }
}
