package com.zrouter.gps.tracking;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class InertialSpeedEstimatorTest {
    @Test
    public void accelerationUpdatesEstimatedSpeed() {
        InertialSpeedEstimator estimator = new InertialSpeedEstimator();
        long timestampNanos = 1_000_000_000L;

        estimator.update(1f, 0f, 0f, timestampNanos);
        for (int sample = 0; sample < 10; sample++) {
            timestampNanos += 100_000_000L;
            estimator.update(1f, 0f, 0f, timestampNanos);
        }

        assertTrue(estimator.getSpeedKmh() >= 3f);
    }

    @Test
    public void prolongedStillnessResetsAccumulatedDrift() {
        InertialSpeedEstimator estimator = new InertialSpeedEstimator();
        long timestampNanos = 1_000_000_000L;
        estimator.update(1f, 0f, 0f, timestampNanos);
        for (int sample = 0; sample < 10; sample++) {
            timestampNanos += 100_000_000L;
            estimator.update(1f, 0f, 0f, timestampNanos);
        }
        assertTrue(estimator.getSpeedKmh() > 0);

        for (int sample = 0; sample < 15; sample++) {
            timestampNanos += 100_000_000L;
            estimator.update(0f, 0f, 0f, timestampNanos);
        }

        assertEquals(0f, estimator.getSpeedKmh(), 0.001f);
    }
}
