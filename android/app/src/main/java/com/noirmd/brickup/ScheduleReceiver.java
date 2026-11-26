package com.noirmd.brickup;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.util.Calendar;

public class ScheduleReceiver extends BroadcastReceiver {
    static final String ACTION_START = "com.noirmd.brickup.SESSION_START";
    static final String ACTION_END = "com.noirmd.brickup.SESSION_END";
    private static final String TAG = "BrickUpSchedule";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            long endAt = nextWakeTime(context, System.currentTimeMillis());
            startSession(context, endAt);
            scheduleEnd(context, endAt);
            scheduleNextStart(context);
        } else if (ACTION_END.equals(action)) {
            stopSession(context);
            scheduleNextStart(context);
        }
    }

    static void startSession(Context context, long endAtMillis) {
        BrickPrefs.startSession(context, endAtMillis);
        Intent service = new Intent(context, BleMonitorService.class);
        try {
            context.startForegroundService(service);
        } catch (SecurityException exception) {
            Log.e(TAG, "Cannot start BLE monitoring service", exception);
        }
    }

    static void stopSession(Context context) {
        BrickPrefs.stopSession(context);
        context.stopService(new Intent(context, BleMonitorService.class));
    }

    static void scheduleNextStart(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            Log.e(TAG, "Alarm service is unavailable");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            Log.w(TAG, "Exact alarms are not allowed; schedule is not armed");
            return;
        }
        Calendar next = Calendar.getInstance();
        int minutes = BrickPrefs.bedtimeMinutes(context);
        next.set(Calendar.HOUR_OF_DAY, minutes / 60);
        next.set(Calendar.MINUTE, minutes % 60);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) {
            next.add(Calendar.DAY_OF_YEAR, 1);
        }
        alarms.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next.getTimeInMillis(),
                pendingIntent(context, ACTION_START, 1)
        );
    }

    private static void scheduleEnd(Context context, long endAtMillis) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            Log.e(TAG, "Alarm service is unavailable");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            Log.w(TAG, "Exact alarms are not allowed; session end is not armed");
            return;
        }
        alarms.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                endAtMillis,
                pendingIntent(context, ACTION_END, 2)
        );
    }

    private static long nextWakeTime(Context context, long startAtMillis) {
        int minutes = BrickPrefs.wakeMinutes(context);
        Calendar wake = Calendar.getInstance();
        wake.setTimeInMillis(startAtMillis);
        wake.set(Calendar.HOUR_OF_DAY, minutes / 60);
        wake.set(Calendar.MINUTE, minutes % 60);
        wake.set(Calendar.SECOND, 0);
        wake.set(Calendar.MILLISECOND, 0);
        if (wake.getTimeInMillis() <= startAtMillis) {
            wake.add(Calendar.DAY_OF_YEAR, 1);
        }
        return wake.getTimeInMillis();
    }

    private static PendingIntent pendingIntent(Context context, String action, int requestCode) {
        Intent intent = new Intent(context, ScheduleReceiver.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, requestCode, intent, flags);
    }
}
