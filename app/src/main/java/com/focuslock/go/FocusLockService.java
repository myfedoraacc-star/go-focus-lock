package com.focuslock.go;

import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The accessibility service that powers the lock.
 *
 * Press the accessibility button -> full-screen black overlay -> 3, 2, 1 -> "GO!" for N minutes.
 * While active the overlay sits above every app, the home screen, recents and the notification
 * shade; touches, Back and Recents keys are swallowed. The end time is saved, so killing the app
 * or rebooting the phone resumes the lock with the remaining time.
 */
public class FocusLockService extends AccessibilityService {

    static final String PREFS = "focus_lock";
    static final String KEY_END_AT = "end_at";      // wall-clock ms when the session ends
    static final String KEY_MINUTES = "minutes";    // chosen session length
    static final int DEFAULT_MINUTES = 5;
    static final int MAX_MINUTES = 60;              // safety cap

    private static FocusLockService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private FrameLayout overlay;
    private TextView bigText;
    private TextView timerText;
    private boolean active;
    private long goEndElapsed;
    private AccessibilityButtonController.AccessibilityButtonCallback buttonCallback;

    static FocusLockService get() {
        return instance;
    }

    static boolean isSessionActive() {
        return instance != null && instance.active;
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        buttonCallback = new AccessibilityButtonController.AccessibilityButtonCallback() {
            @Override
            public void onClicked(AccessibilityButtonController controller) {
                startSession();
            }
        };
        getAccessibilityButtonController().registerAccessibilityButtonCallback(buttonCallback, handler);

        // Resume a session that was interrupted (app killed, phone rebooted).
        long endAt = prefs().getLong(KEY_END_AT, 0);
        long remaining = endAt - System.currentTimeMillis();
        if (remaining > 1000 && remaining <= (MAX_MINUTES + 1) * 60_000L) {
            active = true;
            showOverlay();
            beginGo(remaining);
        } else {
            prefs().edit().remove(KEY_END_AT).apply();
        }
    }

    @Override
    public void onDestroy() {
        if (buttonCallback != null) {
            try {
                getAccessibilityButtonController().unregisterAccessibilityButtonCallback(buttonCallback);
            } catch (Exception ignored) { }
        }
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() { }

    // ---------------------------------------------------------------- session

    /** Called by the accessibility button (or "Start now" in the app). */
    void startSession() {
        if (active) return; // already locked: button presses are ignored
        active = true;
        int minutes = Math.max(1, Math.min(MAX_MINUTES, prefs().getInt(KEY_MINUTES, DEFAULT_MINUTES)));
        long goMillis = minutes * 60_000L;
        // Save the end time immediately so even a kill during the countdown can't skip the lock.
        prefs().edit().putLong(KEY_END_AT, System.currentTimeMillis() + 3000 + goMillis).apply();

        showOverlay();
        timerText.setText("");
        showBig("3");
        handler.postDelayed(() -> showBig("2"), 1000);
        handler.postDelayed(() -> showBig("1"), 2000);
        handler.postDelayed(() -> beginGo(goMillis), 3000);
    }

    private void beginGo(long millis) {
        goEndElapsed = SystemClock.elapsedRealtime() + millis;
        showBig("GO!");
        vibrate(180);
        tick.run();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long left = goEndElapsed - SystemClock.elapsedRealtime();
            if (left <= 0) {
                endSession();
                return;
            }
            long secs = (left + 999) / 1000;
            timerText.setText(String.format("%d:%02d", secs / 60, secs % 60));
            ensureOverlayAttached();
            handler.postDelayed(this, 250);
        }
    };

    private void endSession() {
        handler.removeCallbacksAndMessages(null);
        prefs().edit().remove(KEY_END_AT).apply();
        vibrate(60);
        handler.postDelayed(() -> vibrate(60), 150);
        if (overlay != null) {
            timerText.setText("");
            overlay.animate().alpha(0f).setDuration(600).withEndAction(() -> {
                removeOverlay();
                active = false;
            }).start();
        } else {
            active = false;
        }
    }

    // ---------------------------------------------------------------- overlay UI

    private void showOverlay() {
        if (overlay != null) return;

        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.BLACK);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setOnTouchListener((v, e) -> true); // swallow every touch

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);

        bigText = new TextView(this);
        bigText.setTextColor(Color.WHITE);
        bigText.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        bigText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 120);
        bigText.setGravity(Gravity.CENTER);
        bigText.setIncludeFontPadding(false);

        timerText = new TextView(this);
        timerText.setTextColor(0xFF6E6E6E);
        timerText.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        timerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        timerText.setLetterSpacing(0.15f);
        timerText.setGravity(Gravity.CENTER);
        timerText.setPadding(0, dp(18), 0, 0);

        column.addView(bigText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        column.addView(timerText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        overlay.addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        attach();
    }

    private WindowManager.LayoutParams overlayParams() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            lp.setFitInsetsTypes(0); // cover status bar + navigation bar too
        }
        return lp;
    }

    private void attach() {
        try {
            windowManager.addView(overlay, overlayParams());
        } catch (Exception ignored) { }
    }

    private void ensureOverlayAttached() {
        if (overlay != null && !overlay.isAttachedToWindow()) attach();
    }

    private void removeOverlay() {
        if (overlay != null) {
            try {
                windowManager.removeViewImmediate(overlay);
            } catch (Exception ignored) { }
            overlay = null;
        }
    }

    private void showBig(String s) {
        if (bigText == null) return;
        bigText.setText(s);
        bigText.setScaleX(1.35f);
        bigText.setScaleY(1.35f);
        bigText.setAlpha(0f);
        bigText.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320).start();
        if (!"GO!".equals(s)) vibrate(25);
    }

    // ---------------------------------------------------------------- blocking

    /** Swallow Back / Recents / Menu / Search / Assistant while locked. Volume keys still work. */
    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (!active) return false;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
                return false;
            default:
                return true;
        }
    }

    /** If the notification shade / quick settings gets pulled down, close it again. */
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!active || event == null) return;
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence pkg = event.getPackageName();
            if (pkg != null && "com.android.systemui".contentEquals(pkg) && Build.VERSION.SDK_INT >= 31) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            }
            ensureOverlayAttached();
        }
    }

    // ---------------------------------------------------------------- helpers

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void vibrate(long ms) {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) { }
    }
}
