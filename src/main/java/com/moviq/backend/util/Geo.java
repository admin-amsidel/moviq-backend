/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.util;

import com.moviq.backend.entity.TransportClass;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/** Distances and travel times for the approximate travel plan. */
public final class Geo {

    private static final double EARTH_KM = 6371.0;

    private Geo() {
    }

    /** Great-circle distance in km; 0 when a point is unknown. */
    public static double km(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) {
            return 0;
        }
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Route distance: the straight line made longer by the usual detour of the transport class. */
    public static double routeKm(TransportClass c, Double lat1, Double lng1, Double lat2, Double lng2) {
        return km(lat1, lng1, lat2, lng2) * c.routeFactor();
    }

    /** Time on the move for a distance at a speed; air legs add half an hour for taxi, climb and approach. */
    public static Duration travel(TransportClass c, double km, int speedKmh) {
        if (km <= 0) {
            return Duration.ZERO;
        }
        long minutes = Math.round(km / Math.max(1, speedKmh) * 60) + (c == TransportClass.AIR ? 30 : 0);
        return Duration.ofMinutes(minutes);
    }

    public static BigDecimal round1(double km) {
        return BigDecimal.valueOf(km).setScale(1, RoundingMode.HALF_UP);
    }
}
