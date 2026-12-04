// Talking Clock for Android: the alarm or timer going off. It opens over
// the lock screen. Stop is first; Snooze rings again in 10 minutes. With
// a keyboard, S stops it and Z snoozes it, as on Sona.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class RingActivity extends Activity {
    private TextView what;
    private Button stop;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) (20 * dp), (int) (40 * dp), (int) (20 * dp), (int) (20 * dp));
        what = new TextView(this);
        what.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        what.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) what.setAccessibilityHeading(true);
        box.addView(what);
        TextView how = new TextView(this);
        how.setText("Double tap Stop to stop it, or Snooze to ring again in 10 minutes.");
        how.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        how.setPadding(0, (int) (12 * dp), 0, (int) (24 * dp));
        box.addView(how);
        stop = big("Stop", (int) (120 * dp), () -> send(ClockService.STOP));
        box.addView(stop, params(dp));
        box.addView(big("Snooze 10 minutes", (int) (90 * dp), () -> send(ClockService.SNOOZE)), params(dp));
        setContentView(box);
        ClockService.onChange = this::refresh;
        refresh();
        stop.post(() -> {
            stop.requestFocus();
            stop.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    private Button big(String text, int height, Runnable click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        b.setMinHeight(height);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private static LinearLayout.LayoutParams params(float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (12 * dp);
        return lp;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        refresh();
    }

    @Override
    protected void onDestroy() {
        if (ClockService.onChange != null && !isChangingConfigurations()) ClockService.onChange = null;
        super.onDestroy();
    }

    private void refresh() {
        ClockService s = ClockService.running;
        String[] r = s == null ? null : s.current;
        if (r == null) {
            finish();
            return;
        }
        boolean alarm = "alarm".equals(r[0]);
        setTitle(alarm ? "Alarm" : "Timer");
        String text = r[2] + ", " + r[3];
        if (!text.contentEquals(what.getText())) {
            what.setText(text);
            what.setContentDescription((alarm ? "Alarm: " : "Timer: ") + text);
        }
    }

    private void send(String action) {
        startService(new Intent(this, ClockService.class).setAction(action));
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_S) {
            send(ClockService.STOP);
            return true;
        }
        if (code == KeyEvent.KEYCODE_Z) {
            send(ClockService.SNOOZE);
            return true;
        }
        return super.onKeyDown(code, e);
    }
}
