package com.zrouter.gps.tracking;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RouteMonitorTest {
    @Test
    public void distanceToSegmentFindsPointOnRoute() {
        double distance = RouteMonitor.distanceToSegmentMeters(
                20.0, -99.5,
                20.0, -100.0,
                20.0, -99.0
        );

        assertTrue(distance < 2d);
    }

    @Test
    public void etaRequiresUsableSpeedAndRoundsUp() {
        assertEquals(30L, RouteMonitor.estimateEtaMinutes(30_000d, 60f));
        assertEquals(-1L, RouteMonitor.estimateEtaMinutes(30_000d, 0f));
    }
}
