// Talking Clock for Android: woken by Android when an alarm, timer or
// chime is due, after the phone starts up, and when the time or time zone
// is changed.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ClockReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        Clock.process(c, i.getLongExtra("at", 0), Clock.CHIME.equals(a));
    }
}
