// Talking Clock for Android: the Say the time tile in Quick Settings.
// Swipe down from the top of the screen with two fingers and double tap
// it: the phone says the time and date, like Control+Alt+K on Sona.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.media.AudioAttributes;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class SayTile extends TileService {
    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.say_time));
        t.updateTile();
    }

    @Override
    public void onClick() {
        Speaker.say(this, Clock.nowSentence(this), AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, null);
    }
}
