package com.focuslock.go;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Setup screen: pick the session length, turn the service on, test it. */
public class MainActivity extends Activity {

    private static final int[] DURATIONS = {5, 10, 15, 25, 45};

    private TextView status;
    private LinearLayout durationRow;
    private Button startNow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(48), dp(24), dp(32));
        scroll.addView(root);

        TextView title = text("GO!", 64, Color.WHITE, true);
        root.addView(title);
        root.addView(text("Press the accessibility button → 3, 2, 1 → GO!\nEverything else is locked until the timer ends.",
                15, 0xFF9A9A9A, false));

        status = text("", 15, Color.WHITE, true);
        status.setPadding(0, dp(28), 0, dp(4));
        root.addView(status);

        root.addView(label("1 · LOCK LENGTH"));
        durationRow = new LinearLayout(this);
        durationRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(durationRow);
        buildDurationChips();

        root.addView(label("2 · TURN ON THE SERVICE"));
        root.addView(text(
                "Settings → Additional settings → Accessibility → Downloaded apps → GO! Focus Lock → turn it on.\n\n"
                        + "Then open its shortcut option and choose \"Accessibility button\" (floating button) — "
                        + "that's the button you press to start.\n\n"
                        + "If Android says the setting is restricted: open App info below → ⋮ (top right) → "
                        + "\"Allow restricted settings\", then try again.",
                14, 0xFFBDBDBD, false));
        root.addView(button("Open accessibility settings", v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        root.addView(button("Open App info", v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))));

        root.addView(label("3 · TRY IT"));
        startNow = button("Start a lock now", v -> {
            FocusLockService s = FocusLockService.get();
            if (s == null) {
                Toast.makeText(this, isServiceEnabled() ? "Service is stuck: turn it OFF and ON again in Accessibility settings" : "Turn on the service first (step 2)", Toast.LENGTH_LONG).show();
            } else {
                s.startSession();
            }
        });
        root.addView(startNow);

        root.addView(label("GOOD TO KNOW"));
        root.addView(text(
                "• Once GO! is on there's no way out until the timer ends — not Home, Back, Recents, the "
                        + "notification shade, or restarting the phone (the lock comes back with the time that was left).\n"
                        + "• Volume keys and the power button still work.\n"
                        + "• Emergency: press the power button 5 times quickly for Emergency SOS "
                        + "(turn it on in Settings → Safety & emergency).\n"
                        + "• Keep the app from being battery-restricted: App info → Battery saver → No restrictions.",
                13, 0xFF8A8A8A, false));

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = isServiceEnabled();
        boolean running = FocusLockService.get() != null;
        if (on && running) {
            status.setText("● Service is ON — ready");
            status.setTextColor(0xFF7CFC9A);
        } else if (on) {
            status.setText("◐ Service is stuck — in Accessibility settings turn GO! Focus Lock OFF, then ON again");
            status.setTextColor(0xFFFFD54F);
        } else {
            status.setText("○ Service is OFF — do step 2");
            status.setTextColor(0xFFFF8A80);
        }
        startNow.setAlpha(on && running ? 1f : 0.5f);
    }

    // ---------------------------------------------------------------- duration

    private void buildDurationChips() {
        durationRow.removeAllViews();
        SharedPreferences p = getSharedPreferences(FocusLockService.PREFS, MODE_PRIVATE);
        int chosen = p.getInt(FocusLockService.KEY_MINUTES, FocusLockService.DEFAULT_MINUTES);
        for (int m : DURATIONS) {
            TextView chip = text(m + "m", 15, m == chosen ? Color.BLACK : Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(12), 0, dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(22));
            bg.setColor(m == chosen ? Color.WHITE : Color.BLACK);
            bg.setStroke(dp(1), 0xFF444444);
            chip.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            chip.setOnClickListener(v -> {
                if (FocusLockService.isSessionActive()) return;
                p.edit().putInt(FocusLockService.KEY_MINUTES, m).apply();
                buildDurationChips();
            });
            durationRow.addView(chip, lp);
        }
    }

    // ---------------------------------------------------------------- helpers

    private boolean isServiceEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName me = new ComponentName(this, FocusLockService.class);
        for (String s : enabled.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (me.equals(c)) return true;
        }
        return false;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 12, 0xFF6E6E6E, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(0, dp(28), 0, dp(10));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.BLACK);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(Color.WHITE);
        b.setBackground(bg);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.setMargins(0, dp(12), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
