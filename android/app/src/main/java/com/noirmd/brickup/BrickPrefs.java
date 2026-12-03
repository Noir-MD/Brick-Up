package com.noirmd.brickup;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class BrickPrefs {
    private static final String FILE = "brick_up";
    private static final String BLOCKED_PACKAGES = "blocked_packages";
    private static final String BEACON_ID = "beacon_id";
    private static final String OUTSIDE = "outside";
    private static final String SESSION_END = "session_end";

    private BrickPrefs() {}

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static Set<String> blockedPackages(Context context) {
        return new HashSet<>(get(context).getStringSet(BLOCKED_PACKAGES, new HashSet<>()));
    }

    static void setBlockedPackages(Context context, Set<String> packages) {
        get(context).edit().putStringSet(BLOCKED_PACKAGES, new HashSet<>(packages)).apply();
    }

    static String beaconId(Context context) {
        return get(context).getString(BEACON_ID, "");
    }

    static void setBeaconId(Context context, String id) {
        get(context).edit().putString(BEACON_ID, id).putBoolean(OUTSIDE, true).apply();
    }

    static int radius(Context context) {
        return get(context).getInt("radius", 3);
    }

    static void setRadius(Context context, int radius) {
        get(context).edit().putInt("radius", radius).apply();
    }

    static int referenceRssi(Context context) {
        return get(context).getInt("reference_rssi", -59);
    }

    static void setReferenceRssi(Context context, int rssi) {
        get(context).edit().putInt("reference_rssi", rssi).apply();
    }

    static boolean outside(Context context) {
        return get(context).getBoolean(OUTSIDE, true);
    }

    static void setOutside(Context context, boolean outside) {
        get(context).edit().putBoolean(OUTSIDE, outside).apply();
    }

    static boolean sessionActive(Context context) {
        SharedPreferences prefs = get(context);
        return prefs.getBoolean("session_active", false)
                && prefs.getLong(SESSION_END, 0) > System.currentTimeMillis();
    }

    static long sessionEnd(Context context) {
        return get(context).getLong(SESSION_END, 0);
    }

    static void startSession(Context context, long endAtMillis) {
        get(context).edit()
                .putBoolean("session_active", true)
                .putLong(SESSION_END, endAtMillis)
                .putBoolean(OUTSIDE, true)
                .apply();
    }

    static void stopSession(Context context) {
        get(context).edit()
                .putBoolean("session_active", false)
                .putLong(SESSION_END, 0)
                .putBoolean(OUTSIDE, true)
                .apply();
    }

    static boolean isBlocking(Context context) {
        return sessionActive(context) && !outside(context);
    }

    static int bedtimeMinutes(Context context) {
        return get(context).getInt("bedtime_minutes", 22 * 60 + 30);
    }

    static int wakeMinutes(Context context) {
        return get(context).getInt("wake_minutes", 6 * 60);
    }

    static void setSchedule(Context context, int bedtime, int wake) {
        get(context).edit()
                .putInt("bedtime_minutes", bedtime)
                .putInt("wake_minutes", wake)
                .apply();
    }
}
