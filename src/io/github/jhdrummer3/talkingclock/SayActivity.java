// Talking Clock for Android: the Say the time shortcut. Says the time and
// date, then closes. Touch and hold the Talking Clock icon to find it, or
// drag it to the home screen.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.app.Activity;
import android.media.AudioAttributes;
import android.os.Bundle;

public class SayActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Speaker.say(this, Clock.nowSentence(this), AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, null);
        finish();
    }
}
