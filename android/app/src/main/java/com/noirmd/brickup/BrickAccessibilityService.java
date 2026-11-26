package com.noirmd.brickup;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Set;

public class BrickAccessibilityService extends AccessibilityService {
    private static final String TAG = "BrickUpAccess";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private View overlay;
    private String activePackage;

    private final Runnable statePoll = new Runnable() {
        @Override
        public void run() {
            updateOverlay();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = getSystemService(WindowManager.class);
        handler.post(statePoll);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence packageName = event.getPackageName();
        if (packageName == null) {
            activePackage = null;
        } else if (!getPackageName().contentEquals(packageName)) {
            activePackage = packageName.toString();
        }
        updateOverlay();
    }

    @Override
    public void onInterrupt() {
        removeOverlay();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        super.onDestroy();
    }

    private void updateOverlay() {
        Set<String> blocked = BrickPrefs.blockedPackages(this);
        boolean shouldBlock = activePackage != null
                && !activePackage.equals(getPackageName())
                && blocked.contains(activePackage)
                && BrickPrefs.isBlocking(this);
        if (shouldBlock) {
            if (overlay == null) {
                showOverlay();
            }
        } else {
            removeOverlay();
        }
    }

    private void showOverlay() {
        if (windowManager == null) {
            windowManager = getSystemService(WindowManager.class);
        }
        if (windowManager == null) {
            Log.e(TAG, "Accessibility overlay window service is unavailable");
            return;
        }

        LinearLayout scrim = new LinearLayout(this);
        scrim.setOrientation(LinearLayout.VERTICAL);
        scrim.setGravity(Gravity.CENTER);
        scrim.setPadding(dp(32), dp(40), dp(32), dp(40));
        scrim.setBackgroundColor(Color.rgb(11, 16, 32));

        TextView moon = new TextView(this);
        moon.setText("☾");
        moon.setTextColor(Color.rgb(172, 151, 255));
        moon.setTextSize(52);
        moon.setGravity(Gravity.CENTER);
        scrim.addView(moon, matchWidthWrapHeight());

        TextView heading = new TextView(this);
        heading.setText(R.string.overlay_heading);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(24);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, dp(18), 0, dp(12));
        scrim.addView(heading, matchWidthWrapHeight());

        TextView message = new TextView(this);
        message.setText(R.string.overlay_message);
        message.setTextColor(Color.rgb(196, 202, 220));
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, 0, 0, dp(28));
        scrim.addView(message, matchWidthWrapHeight());

        Button homeButton = new Button(this);
        homeButton.setText(R.string.overlay_home);
        homeButton.setOnClickListener(view -> {
            activePackage = null;
            removeOverlay();
            performGlobalAction(GLOBAL_ACTION_HOME);
        });
        scrim.addView(homeButton, matchWidthWrapHeight());

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER;
        try {
            windowManager.addView(scrim, params);
            overlay = scrim;
        } catch (WindowManager.BadTokenException | SecurityException exception) {
            Log.e(TAG, "Could not display Brick Mode overlay", exception);
        }
    }

    private void removeOverlay() {
        if (overlay == null || windowManager == null) {
            return;
        }
        try {
            windowManager.removeView(overlay);
        } catch (IllegalArgumentException exception) {
            Log.w(TAG, "Brick Mode overlay was already removed", exception);
        }
        overlay = null;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWidthWrapHeight() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }
}
