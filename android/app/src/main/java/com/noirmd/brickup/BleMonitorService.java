package com.noirmd.brickup;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class BleMonitorService extends Service {
    static final String ACTION_STATE = "com.noirmd.brickup.BLE_STATE";
    static final String EXTRA_DEVICE_ID = "device_id";
    static final String EXTRA_DEVICE_NAME = "device_name";
    static final String EXTRA_RSSI = "rssi";
    static final String EXTRA_OUTSIDE = "outside";
    static final String EXTRA_ERROR = "error";
    private static final String CHANNEL_ID = "brick_up_ble";
    private static final int NOTIFICATION_ID = 17;
    private static final String TAG = "BrickUpBle";
    private static final long SIGNAL_TIMEOUT_MS = 8_000;
    private static final long DEVICE_EXPIRY_MS = 30_000;
    private static final long CONFIRM_MS = 2_000;
    private static final double HYSTERESIS_METERS = 0.3;
    private static final double PATH_LOSS_EXPONENT = 2.0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Integer> samples = new ArrayDeque<>();
    private final Map<String, DeviceInfo> devices = new HashMap<>();
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private String selectedId = "";
    private long selectedAt;
    private long lastSeen;
    private boolean outside = true;
    private Boolean outsideCandidate;
    private long candidateSince;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!BrickPrefs.sessionActive(BleMonitorService.this)
                    && BrickPrefs.sessionEnd(BleMonitorService.this) != 0
                    && BrickPrefs.sessionEnd(BleMonitorService.this) <= System.currentTimeMillis()) {
                BrickPrefs.stopSession(BleMonitorService.this);
            }
            updateOutside(SystemClock.elapsedRealtime());
            broadcastState(null, null, null);
            handler.postDelayed(this, 500);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startInForeground();
        startScanning();
        handler.post(ticker);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (scanner == null) {
            startScanning();
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopScanning();
        super.onDestroy();
    }

    private void startInForeground() {
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Brick Up is monitoring your Brick")
                .setContentText("Bluetooth proximity monitoring is active.")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Brick Up monitoring",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }

    private void startScanning() {
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            scanner = adapter == null || !adapter.isEnabled() ? null : adapter.getBluetoothLeScanner();
            if (scanner == null) {
                failClosed("Bluetooth is unavailable or turned off.");
                return;
            }
            selectedId = BrickPrefs.beaconId(this);
            selectedAt = SystemClock.elapsedRealtime();
            lastSeen = 0;
            samples.clear();
            outside = selectedId.isEmpty();
            BrickPrefs.setOutside(this, outside);
            scanCallback = new ScanCallback() {
                @Override
                public void onScanResult(int callbackType, ScanResult result) {
                    recordResult(result);
                }

                @Override
                public void onBatchScanResults(java.util.List<ScanResult> results) {
                    for (ScanResult result : results) {
                        recordResult(result);
                    }
                }

                @Override
                public void onScanFailed(int errorCode) {
                    failClosed("Bluetooth scan failed (code " + errorCode + ").");
                }
            };
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
            scanner.startScan(null, settings, scanCallback);
            broadcastState(null, null, null);
        } catch (SecurityException | IllegalStateException exception) {
            failClosed("Bluetooth scan could not start: " + exception.getMessage());
        }
    }

    private void stopScanning() {
        if (scanner == null || scanCallback == null) {
            return;
        }
        try {
            scanner.stopScan(scanCallback);
        } catch (SecurityException | IllegalStateException exception) {
            Log.e(TAG, "Failed to stop Bluetooth scan", exception);
        }
        scanner = null;
        scanCallback = null;
    }

    private void recordResult(ScanResult result) {
        long now = SystemClock.elapsedRealtime();
        devices.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > DEVICE_EXPIRY_MS);
        String id = result.getDevice().getAddress();
        String name = result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
        if (name == null || name.trim().isEmpty()) {
            name = "Unnamed beacon";
        }
        devices.put(id, new DeviceInfo(name, result.getRssi(), now));
        String configuredId = BrickPrefs.beaconId(this);
        if (!configuredId.equals(selectedId)) {
            selectedId = configuredId;
            selectedAt = now;
            lastSeen = 0;
            samples.clear();
            outside = selectedId.isEmpty();
            outsideCandidate = null;
            BrickPrefs.setOutside(this, outside);
        }
        if (id.equals(selectedId)) {
            if (samples.size() == 5) {
                samples.removeFirst();
            }
            samples.addLast(result.getRssi());
            lastSeen = now;
            updateOutside(now);
        }
        broadcastState(id, name, result.getRssi());
    }

    private void updateOutside(long now) {
        String configuredId = BrickPrefs.beaconId(this);
        if (!configuredId.equals(selectedId)) {
            selectedId = configuredId;
            selectedAt = now;
            lastSeen = 0;
            samples.clear();
            outside = selectedId.isEmpty();
            outsideCandidate = null;
            BrickPrefs.setOutside(this, outside);
        }
        if (selectedId.isEmpty()) {
            setOutside(true);
            return;
        }
        boolean signalLost = lastSeen > 0
                ? now - lastSeen > SIGNAL_TIMEOUT_MS
                : now - selectedAt > SIGNAL_TIMEOUT_MS;
        boolean candidate;
        if (signalLost) {
            candidate = true;
        } else if (samples.isEmpty()) {
            return;
        } else {
            double distance = estimateDistance(averageRssi());
            int radius = BrickPrefs.radius(this);
            candidate = outside
                    ? distance > radius - HYSTERESIS_METERS
                    : distance >= radius + HYSTERESIS_METERS;
        }
        if (candidate == outside) {
            outsideCandidate = null;
        } else if (outsideCandidate == null || outsideCandidate != candidate) {
            outsideCandidate = candidate;
            candidateSince = now;
        } else if (now - candidateSince >= CONFIRM_MS) {
            setOutside(candidate);
            outsideCandidate = null;
        }
    }

    private int averageRssi() {
        int total = 0;
        for (int sample : samples) {
            total += sample;
        }
        return Math.round((float) total / samples.size());
    }

    private double estimateDistance(int rssi) {
        return Math.pow(
                10,
                (BrickPrefs.referenceRssi(this) - rssi) / (10 * PATH_LOSS_EXPONENT)
        );
    }

    private void setOutside(boolean value) {
        outside = value;
        BrickPrefs.setOutside(this, value);
    }

    private void failClosed(String message) {
        Log.e(TAG, message);
        setOutside(true);
        broadcastState(null, null, null, message);
    }

    private void broadcastState(String id, String name, Integer rssi) {
        broadcastState(id, name, rssi, null);
    }

    private void broadcastState(String id, String name, Integer rssi, String error) {
        Intent intent = new Intent(ACTION_STATE).setPackage(getPackageName());
        if (id != null) {
            intent.putExtra(EXTRA_DEVICE_ID, id);
            intent.putExtra(EXTRA_DEVICE_NAME, name);
            intent.putExtra(EXTRA_RSSI, rssi);
        }
        intent.putExtra(EXTRA_OUTSIDE, outside);
        if (error != null) {
            intent.putExtra(EXTRA_ERROR, error);
        }
        sendBroadcast(intent);
    }

    private static final class DeviceInfo {
        final String name;
        final int rssi;
        final long lastSeen;

        DeviceInfo(String name, int rssi, long lastSeen) {
            this.name = name;
            this.rssi = rssi;
            this.lastSeen = lastSeen;
        }
    }
}
