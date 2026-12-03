package com.noirmd.brickup;

import android.Manifest;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class MainActivity extends Activity {
    private static final int REQUEST_PERMISSIONS = 41;
    private static final int MIN_RADIUS = 2;
    private final Map<String, String> visibleDevices = new HashMap<>();
    private final TextView[] navButtons = new TextView[3];
    private ScrollView homeView;
    private ScrollView scheduleView;
    private ScrollView blocksView;
    private LinearLayout deviceList;
    private LinearLayout appList;
    private TextView statusText;
    private TextView sessionButtonText;
    private TextView scheduleText;
    private TextView scheduleDetailText;
    private TextView selectedBeaconText;
    private TextView accessibilityText;
    private TextView radiusText;
    private TextView sessionCountdown;
    private TextView statusPill;
    private int latestSelectedRssi;
    private boolean hasSelectedRssi;
    private boolean receiverRegistered;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            if (BrickPrefs.sessionActive(MainActivity.this)) {
                ticker.postDelayed(this, 1000);
            }
        }
    };

    private final BroadcastReceiver bleReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String id = intent.getStringExtra(BleMonitorService.EXTRA_DEVICE_ID);
            if (id != null) {
                String name = intent.getStringExtra(BleMonitorService.EXTRA_DEVICE_NAME);
                int rssi = intent.getIntExtra(BleMonitorService.EXTRA_RSSI, -100);
                visibleDevices.put(id, name + "  ·  " + rssi + " dBm");
                renderDevices();
                if (id.equals(BrickPrefs.beaconId(MainActivity.this))) {
                    latestSelectedRssi = rssi;
                    hasSelectedRssi = true;
                }
            }
            String error = intent.getStringExtra(BleMonitorService.EXTRA_ERROR);
            if (error != null) {
                Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
            }
            refreshStatus();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
        refreshStatus();
        refreshAppChoices();
    }

    @Override
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(BleMonitorService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(bleReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(bleReceiver, filter);
        }
        receiverRegistered = true;
        refreshStatus();
        ticker.removeCallbacks(tickRunnable);
        if (BrickPrefs.sessionActive(this)) {
            ticker.postDelayed(tickRunnable, 1000);
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ((android.app.AlarmManager) getSystemService(ALARM_SERVICE)).canScheduleExactAlarms()) {
            ScheduleReceiver.scheduleNextStart(this);
        }
    }

    @Override
    protected void onPause() {
        ticker.removeCallbacks(tickRunnable);
        if (receiverRegistered) {
            unregisterReceiver(bleReceiver);
            receiverRegistered = false;
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS && hasBluetoothPermission()) {
            startBleService();
        } else if (requestCode == REQUEST_PERMISSIONS) {
            Toast.makeText(this, "Bluetooth permission is needed to scan for a Brick.", Toast.LENGTH_LONG).show();
        }
    }

    private void buildScreen() {
        getWindow().setStatusBarColor(Color.rgb(11, 16, 32));
        getWindow().setNavigationBarColor(Color.rgb(18, 26, 42));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(11, 16, 32));

        LinearLayout header = row();
        header.setPadding(dp(20), dp(24), dp(20), dp(8));
        TextView mark = text("B", 15, Color.rgb(21, 21, 35), true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(roundBackground(Color.rgb(255, 112, 121), 10));
        header.addView(mark, new LinearLayout.LayoutParams(dp(36), dp(36)));
        addGap(header, 12);
        LinearLayout brandColumn = new LinearLayout(this);
        brandColumn.setOrientation(LinearLayout.VERTICAL);
        brandColumn.addView(text("Brick Up", 14, Color.WHITE, true), matchWidth());
        brandColumn.addView(text("Waktunya istirahat", 11, Color.rgb(159, 169, 193), false), matchWidth());
        header.addView(brandColumn, weighted());
        statusPill = text("Siap", 12, Color.rgb(159, 169, 193), true);
        statusPill.setGravity(Gravity.CENTER);
        statusPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable pillBackground = roundBackground(Color.rgb(21, 30, 48), 999);
        pillBackground.setStroke(dp(1), Color.rgb(32, 42, 60));
        statusPill.setBackground(pillBackground);
        header.addView(statusPill, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        root.addView(header, matchWidth());

        LinearLayout home = new LinearLayout(this);
        LinearLayout schedule = new LinearLayout(this);
        LinearLayout blocks = new LinearLayout(this);
        homeView = pane(home);
        scheduleView = pane(schedule);
        blocksView = pane(blocks);
        root.addView(homeView, paneParams());
        root.addView(scheduleView, paneParams());
        root.addView(blocksView, paneParams());

        TextView heading = text("Waktunya beristirahat", 29, Color.WHITE, true);
        heading.setPadding(0, dp(8), 0, dp(8));
        home.addView(heading);
        TextView intro = text("Jauhkan distraksi. Beri pikiranmu ruang untuk pulih.", 15, Color.rgb(196, 202, 220), false);
        home.addView(intro);

        home.addView(sectionTitle("Status Brick Mode"));
        LinearLayout statusColumn = new LinearLayout(this);
        statusColumn.setOrientation(LinearLayout.VERTICAL);
        statusText = text("", 16, Color.WHITE, false);
        statusColumn.addView(statusText, matchWidth());
        sessionCountdown = text("", 13, Color.rgb(159, 169, 193), false);
        sessionCountdown.setPadding(0, dp(4), 0, 0);
        sessionCountdown.setVisibility(View.GONE);
        statusColumn.addView(sessionCountdown, matchWidth());
        addCard(home, statusColumn);
        Button sessionButton = button("");
        sessionButtonText = sessionButton;
        sessionButton.setOnClickListener(view -> toggleSession());
        home.addView(sessionButton, matchWidth());

        home.addView(sectionTitle("Jadwal istirahat malam ini"));
        scheduleText = text("", 20, Color.rgb(255, 112, 121), true);
        LinearLayout scheduleRow = row();
        scheduleRow.addView(icon(R.drawable.ic_moon, Color.rgb(255, 112, 121)), iconParams());
        addGap(scheduleRow, 10);
        scheduleRow.addView(scheduleText, weighted());
        LinearLayout scheduleColumn = new LinearLayout(this);
        scheduleColumn.setOrientation(LinearLayout.VERTICAL);
        scheduleColumn.addView(scheduleRow, matchWidth());
        TextView scheduleEdit = text("Atur jadwal", 13, Color.rgb(255, 112, 121), true);
        scheduleEdit.setPadding(0, dp(12), 0, 0);
        scheduleEdit.setOnClickListener(view -> setView(1));
        scheduleColumn.addView(scheduleEdit, matchWidth());
        addCard(home, scheduleColumn);

        home.addView(sectionTitle("Batu fisik"));
        selectedBeaconText = text("", 14, Color.WHITE, false);
        LinearLayout beaconRow = row();
        beaconRow.addView(icon(R.drawable.ic_bluetooth, Color.rgb(159, 169, 193)), iconParams());
        addGap(beaconRow, 10);
        beaconRow.addView(selectedBeaconText, weighted());
        addCard(home, beaconRow);
        Button scanButton = quietButton("Pindai beacon BLE");
        scanButton.setOnClickListener(view -> requestBlePermissions());
        home.addView(scanButton, matchWidth());
        deviceList = new LinearLayout(this);
        deviceList.setOrientation(LinearLayout.VERTICAL);
        home.addView(deviceList, matchWidth());
        radiusText = text("", 14, Color.rgb(196, 202, 220), true);
        radiusText.setPadding(0, dp(12), 0, dp(4));
        home.addView(radiusText);
        SeekBar radiusBar = new SeekBar(this);
        radiusBar.setMax(3);
        radiusBar.setProgress(BrickPrefs.radius(this) - MIN_RADIUS);
        radiusBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 112, 121)));
        radiusBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(61, 74, 96)));
        radiusBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 112, 121)));
        radiusBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int radius = MIN_RADIUS + progress;
                BrickPrefs.setRadius(MainActivity.this, radius);
                radiusText.setText(getResources().getQuantityString(R.plurals.radius_display, radius, radius));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        home.addView(radiusBar, matchWidth());
        Button calibrate = quietButton("Kalibrasi di batas radius");
        calibrate.setOnClickListener(view -> calibrateBeacon());
        home.addView(calibrate, matchWidth());

        schedule.addView(sectionTitle("Jadwal harian"));
        scheduleDetailText = text("", 15, Color.WHITE, true);
        addCard(schedule, scheduleDetailText);
        LinearLayout timeButtons = row();
        Button bedtime = quietButton("Atur waktu tidur");
        Button wake = quietButton("Atur waktu bangun");
        bedtime.setOnClickListener(view -> chooseTime(true));
        wake.setOnClickListener(view -> chooseTime(false));
        timeButtons.addView(bedtime, weighted());
        addGap(timeButtons, 8);
        timeButtons.addView(wake, weighted());
        schedule.addView(timeButtons, matchWidth());
        Button saveSchedule = button("Aktifkan jadwal harian");
        saveSchedule.setOnClickListener(view -> activateSchedule());
        LinearLayout.LayoutParams saveParams = matchWidth();
        saveParams.setMargins(0, dp(8), 0, 0);
        schedule.addView(saveSchedule, saveParams);
        TextView caveat = text(
                "Perlu Bluetooth, notifikasi, jadwal alarm tepat, dan izin Accessibility. Android dapat membatasi layanan latar belakang; aplikasi ini bukan penguncian anti-tamper.",
                12,
                Color.rgb(159, 169, 193),
                false
        );
        caveat.setPadding(0, dp(24), 0, 0);
        schedule.addView(caveat);

        blocks.addView(sectionTitle("Aplikasi yang dibatasi"));
        TextView appHelp = text("Pilih aplikasi. Saat sesi aktif dan beacon berada di dalam radius, aplikasi ini akan tertutup oleh layar Brick Up.", 14, Color.rgb(196, 202, 220), false);
        blocks.addView(appHelp);
        Button accessibilityButton = quietButton("Aktifkan izin Accessibility");
        accessibilityButton.setOnClickListener(view -> openAccessibilitySettings());
        LinearLayout.LayoutParams accessParams = matchWidth();
        accessParams.setMargins(0, dp(12), 0, 0);
        blocks.addView(accessibilityButton, accessParams);
        accessibilityText = text("", 13, Color.rgb(196, 202, 220), false);
        accessibilityText.setPadding(0, dp(8), 0, dp(8));
        blocks.addView(accessibilityText);
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        blocks.addView(appList, matchWidth());

        View hairline = new View(this);
        hairline.setBackgroundColor(Color.rgb(32, 44, 66));
        root.addView(hairline, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        root.addView(buildNavBar(), matchWidth());

        setContentView(root);
        applySystemBarInsets(root);
        setView(0);
        refreshScheduleText();
        renderDevices();
    }

    private void applySystemBarInsets(View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            view.setPadding(0, top, 0, bottom);
            return insets;
        });
    }

    private ScrollView pane(LinearLayout content) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(24));
        scroll.addView(content);
        return scroll;
    }

    private LinearLayout.LayoutParams paneParams() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
    }

    private LinearLayout buildNavBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.rgb(18, 26, 42));
        String[] labels = {"Beranda", "Jadwal", "Blokir"};
        int[] icons = {R.drawable.ic_home, R.drawable.ic_calendar, R.drawable.ic_shield};
        for (int i = 0; i < labels.length; i++) {
            TextView item = text(labels[i], 13, Color.rgb(159, 169, 193), true);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(8), dp(12), dp(8), dp(12));
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(icons[i], 0, 0, 0);
            item.setCompoundDrawablePadding(dp(8));
            final int index = i;
            item.setOnClickListener(view -> setView(index));
            navButtons[i] = item;
            LinearLayout.LayoutParams params = weighted();
            params.setMargins(dp(4), dp(6), dp(4), dp(6));
            bar.addView(item, params);
        }
        return bar;
    }

    private void setView(int index) {
        homeView.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        scheduleView.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        blocksView.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navButtons.length; i++) {
            boolean selected = i == index;
            navButtons[i].setTextColor(selected ? Color.rgb(255, 112, 121) : Color.rgb(159, 169, 193));
            navButtons[i].setBackground(selected ? roundBackground(Color.argb(31, 255, 112, 121), 10) : null);
            Drawable icon = navButtons[i].getCompoundDrawablesRelative()[0];
            if (icon != null) {
                icon.setTint(selected ? Color.rgb(255, 112, 121) : Color.rgb(159, 169, 193));
            }
        }
        refreshStatus();
    }

    private void toggleSession() {
        if (BrickPrefs.sessionActive(this)) {
            ScheduleReceiver.stopSession(this);
            ticker.removeCallbacks(tickRunnable);
            refreshStatus();
            return;
        }
        long durationMinutes = (BrickPrefs.wakeMinutes(this) - BrickPrefs.bedtimeMinutes(this) + 24 * 60) % (24 * 60);
        if (durationMinutes == 0) {
            durationMinutes = 7 * 60 + 30;
        }
        long endAt = System.currentTimeMillis() + durationMinutes * 60_000L;
        ScheduleReceiver.startSession(this, endAt);
        ticker.removeCallbacks(tickRunnable);
        ticker.postDelayed(tickRunnable, 1000);
        if (hasBluetoothPermission()) {
            startBleService();
        } else {
            requestBlePermissions();
        }
        refreshStatus();
    }

    private void chooseTime(boolean bedtime) {
        int minutes = bedtime ? BrickPrefs.bedtimeMinutes(this) : BrickPrefs.wakeMinutes(this);
        TimePickerDialog dialog = new TimePickerDialog(
                this,
                (picker, hour, minute) -> {
                    int selectedMinutes = hour * 60 + minute;
                    int bed = bedtime ? selectedMinutes : BrickPrefs.bedtimeMinutes(this);
                    int wake = bedtime ? BrickPrefs.wakeMinutes(this) : selectedMinutes;
                    BrickPrefs.setSchedule(this, bed, wake);
                    refreshScheduleText();
                    Toast.makeText(this, R.string.schedule_changed, Toast.LENGTH_SHORT).show();
                },
                minutes / 60,
                minutes % 60,
                true
        );
        dialog.show();
    }

    private void activateSchedule() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.app.AlarmManager alarms = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            if (alarms != null && !alarms.canScheduleExactAlarms()) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                Toast.makeText(this, "Izinkan alarm tepat, lalu tekan Aktifkan jadwal harian lagi.", Toast.LENGTH_LONG).show();
                return;
            }
        }
        ScheduleReceiver.scheduleNextStart(this);
        Toast.makeText(this, R.string.schedule_activated, Toast.LENGTH_SHORT).show();
    }

    private void requestBlePermissions() {
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addIfMissing(missing, Manifest.permission.BLUETOOTH_SCAN);
            addIfMissing(missing, Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            addIfMissing(missing, Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addIfMissing(missing, Manifest.permission.POST_NOTIFICATIONS);
        }
        if (missing.isEmpty()) {
            startBleService();
        } else {
            requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
        }
    }

    private void addIfMissing(List<String> missing, String permission) {
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            missing.add(permission);
        }
    }

    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void startBleService() {
        if (!hasBluetoothPermission()) {
            return;
        }
        android.bluetooth.BluetoothManager manager =
                (android.bluetooth.BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            Toast.makeText(this, "Aktifkan Bluetooth untuk memindai beacon.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent service = new Intent(this, BleMonitorService.class);
        startForegroundService(service);
    }

    private void calibrateBeacon() {
        if (!hasSelectedRssi) {
            Toast.makeText(this, "Pilih beacon dan tunggu pembacaan RSSI terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        int radius = BrickPrefs.radius(this);
        int reference = (int) Math.round(latestSelectedRssi + 20 * Math.log10(radius));
        if (reference < -100 || reference > -20) {
            Toast.makeText(this, "Kalibrasi tidak valid. Coba lagi pada batas radius yang dipilih.", Toast.LENGTH_LONG).show();
            return;
        }
        BrickPrefs.setReferenceRssi(this, reference);
        Toast.makeText(
                this,
                getResources().getQuantityString(R.plurals.calibration_done, radius, radius),
                Toast.LENGTH_SHORT
        ).show();
    }

    private void openAccessibilitySettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void refreshStatus() {
        if (statusText == null) {
            return;
        }
        boolean active = BrickPrefs.sessionActive(this);
        boolean outside = BrickPrefs.outside(this);
        if (!active) {
            statusText.setText(R.string.session_idle);
        } else if (outside) {
            statusText.setText(R.string.session_outside);
        } else {
            statusText.setText(R.string.session_near);
        }
        sessionButtonText.setText(active ? R.string.session_stop : R.string.session_start);
        statusPill.setText(active ? "Aktif" : "Siap");
        statusPill.setTextColor(active ? Color.rgb(255, 112, 121) : Color.rgb(159, 169, 193));
        if (active) {
            long remaining = Math.max(0, BrickPrefs.sessionEnd(this) - System.currentTimeMillis()) / 1000;
            sessionCountdown.setText(String.format(
                    java.util.Locale.ROOT,
                    "Sisa waktu %02d:%02d:%02d",
                    remaining / 3600,
                    (remaining / 60) % 60,
                    remaining % 60
            ));
            sessionCountdown.setVisibility(View.VISIBLE);
        } else {
            sessionCountdown.setVisibility(View.GONE);
        }
        refreshScheduleText();
        selectedBeaconText.setText(BrickPrefs.beaconId(this).isEmpty()
                ? getString(R.string.beacon_not_selected)
                : getString(R.string.beacon_selected, BrickPrefs.beaconId(this)));
        accessibilityText.setText(isAccessibilityEnabled()
                ? R.string.accessibility_on
                : R.string.accessibility_off);
        radiusText.setText(getResources().getQuantityString(
                R.plurals.radius_display,
                BrickPrefs.radius(this),
                BrickPrefs.radius(this)
        ));
    }

    private boolean isAccessibilityEnabled() {
        String services = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return services != null
                && services.toLowerCase(java.util.Locale.ROOT)
                .contains(getPackageName().toLowerCase(java.util.Locale.ROOT));
    }

    private void refreshScheduleText() {
        if (scheduleText == null || scheduleDetailText == null) {
            return;
        }
        String display = getString(
                R.string.schedule_display,
                formatTime(BrickPrefs.bedtimeMinutes(this)),
                formatTime(BrickPrefs.wakeMinutes(this))
        );
        scheduleText.setText(display);
        scheduleDetailText.setText(display);
    }

    private String formatTime(int minutes) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private void refreshAppChoices() {
        if (appList == null) {
            return;
        }
        appList.removeAllViews();
        Intent launchIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> activities = getPackageManager().queryIntentActivities(launchIntent, 0);
        Map<String, String> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo resolveInfo : activities) {
            String packageName = resolveInfo.activityInfo.packageName;
            if (packageName.equals(getPackageName())) {
                continue;
            }
            try {
                ApplicationInfo info = getPackageManager().getApplicationInfo(packageName, 0);
                if ((info.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                    apps.put(packageName, resolveInfo.loadLabel(getPackageManager()).toString());
                }
            } catch (PackageManager.NameNotFoundException exception) {
                android.util.Log.w("BrickUp", "Installed app disappeared while listing choices", exception);
            }
        }
        Set<String> selected = BrickPrefs.blockedPackages(this);
        for (Map.Entry<String, String> app : apps.entrySet()) {
            CheckBox checkBox = new CheckBox(this);
            checkBox.setText(app.getValue());
            checkBox.setTextColor(Color.WHITE);
            checkBox.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 112, 121)));
            checkBox.setChecked(selected.contains(app.getKey()));
            checkBox.setOnCheckedChangeListener((button, checked) -> {
                Set<String> updated = BrickPrefs.blockedPackages(this);
                if (checked) {
                    updated.add(app.getKey());
                } else {
                    updated.remove(app.getKey());
                }
                BrickPrefs.setBlockedPackages(this, updated);
            });
            appList.addView(checkBox, matchWidth());
        }
        if (apps.isEmpty()) {
            appList.addView(text("Tidak ditemukan aplikasi yang dapat dipilih.", 14, Color.WHITE, false));
        }
    }

    private void renderDevices() {
        if (deviceList == null) {
            return;
        }
        deviceList.removeAllViews();
        if (visibleDevices.isEmpty()) {
            deviceList.addView(text("Beacon yang ditemukan akan muncul di sini.", 13, Color.rgb(196, 202, 220), false));
            return;
        }
        String selected = BrickPrefs.beaconId(this);
        for (Map.Entry<String, String> device : visibleDevices.entrySet()) {
            Button select = quietButton(device.getValue() + (device.getKey().equals(selected) ? "  ✓" : ""));
            select.setOnClickListener(view -> {
                BrickPrefs.setBeaconId(this, device.getKey());
                selectedBeaconText.setText(getString(R.string.beacon_selected, device.getKey()));
                hasSelectedRssi = false;
                renderDevices();
                startBleService();
            });
            LinearLayout.LayoutParams deviceParams = matchWidth();
            deviceParams.setMargins(0, dp(4), 0, 0);
            deviceList.addView(select, deviceParams);
        }
    }

    private void addCard(LinearLayout parent, View child) {
        LinearLayout card = new LinearLayout(this);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable background = roundBackground(Color.rgb(21, 30, 48), 16);
        background.setStroke(dp(1), Color.rgb(32, 42, 60));
        card.setBackground(background);
        card.addView(child, matchWidth());
        LinearLayout.LayoutParams params = matchWidth();
        params.setMargins(0, dp(8), 0, dp(12));
        parent.addView(card, params);
    }

    private ImageView icon(int resId, int tint) {
        ImageView view = new ImageView(this);
        view.setImageResource(resId);
        view.setColorFilter(tint);
        return view;
    }

    private LinearLayout.LayoutParams iconParams() {
        return new LinearLayout.LayoutParams(dp(18), dp(18));
    }

    private TextView sectionTitle(String value) {
        TextView title = text(value, 13, Color.rgb(159, 169, 193), false);
        title.setPadding(0, dp(20), 0, dp(4));
        return title;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextColor(Color.rgb(32, 20, 29));
        button.setAllCaps(false);
        button.setBackground(roundBackground(Color.rgb(255, 112, 121), 12));
        button.setPadding(dp(10), dp(6), dp(10), dp(6));
        return button;
    }

    private Button quietButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextColor(Color.rgb(242, 244, 249));
        button.setAllCaps(false);
        button.setBackground(roundBackground(Color.rgb(32, 44, 66), 12));
        button.setPadding(dp(10), dp(6), dp(10), dp(6));
        return button;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void addGap(LinearLayout row, int widthDp) {
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(widthDp), 1));
    }

    private LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
    }

    private GradientDrawable roundBackground(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
