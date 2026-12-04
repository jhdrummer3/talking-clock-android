// Talking Clock for Android: plays the chimes, and rings alarms and
// timers. While one rings, it says what it is and the time, then the
// alarm sound plays (and the phone vibrates) until you stop or snooze it,
// or for ten minutes. The ring screen opens over the lock screen.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class ClockService extends Service {
    static final String RING = "ring", CHIME = "chime", STOP = "stop", SNOOZE = "snooze";
    static final long SNOOZE_MS = 10 * 60 * 1000, GIVE_UP_MS = 10 * 60 * 1000;

    /** The service while it runs, for the ring screen. */
    static volatile ClockService running;
    /** Told when what's ringing changes: the ring screen. */
    static Runnable onChange;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<String[]> queue = new ArrayList<>();
    /** What's ringing now: kind (alarm or timer), id, label, time it rang. */
    String[] current;
    private boolean chiming;
    private MediaPlayer player;
    private ToneGenerator tones;
    private PowerManager.WakeLock wake;
    private final Runnable giveUp = () -> stopRing(false);
    private final Runnable beep = new Runnable() {
        @Override public void run() {
            if (tones == null) return;
            tones.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200);
            h.postDelayed(this, 2000);
        }
    };

    // ---------- starting it ----------

    static void ring(Context c, String[] r) {
        start(c, new Intent(c, ClockService.class).setAction(RING).putExtra("ring", r), r);
    }

    static void chime(Context c, int hour, int minute) {
        start(c, new Intent(c, ClockService.class).setAction(CHIME).putExtra("hour", hour).putExtra("minute", minute), null);
    }

    private static void start(Context c, Intent i, String[] r) {
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            // Android didn't let it start (for example just after the phone
            // started up): at least say so in a notification.
            if (r != null) missed(c, r);
        }
    }

    private static void missed(Context c, String[] r) {
        Clock.channels(c);
        Notification n = new Notification.Builder(c, Clock.MISSED)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(r[2])
            .setContentText(("alarm".equals(r[0]) ? "Alarm" : "Timer") + " at "
                + Clock.timeWords(LocalTime.now().getHour(), LocalTime.now().getMinute(),
                    Clock.load(c).optBoolean("hour24")))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(PendingIntent.getActivity(c, 5, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true).build();
        c.getSystemService(NotificationManager.class).notify(10 + Math.abs(r[2].hashCode() % 1000), n);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
        Clock.channels(this);
    }

    @Override
    public void onDestroy() {
        stopSound();
        Chime.stop();
        if (wake != null && wake.isHeld()) wake.release();
        if (running == this) running = null;
        changed();
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (RING.equals(a)) {
            String[] r = intent.getStringArrayExtra("ring");
            if (r != null) queue.add(r);
            if (current == null) next();
            else foreground(ringing(current));
        } else if (CHIME.equals(a)) {
            if (current != null) {
                foreground(ringing(current));   // ringing already: no chime
            } else {
                foreground(chimeNote());
                if (!chiming) doChime(intent.getIntExtra("hour", 0), intent.getIntExtra("minute", 0));
            }
        } else if (STOP.equals(a)) {
            stopRing(false);
        } else if (SNOOZE.equals(a)) {
            stopRing(true);
        } else {
            finishIfIdle();
        }
        return START_NOT_STICKY;
    }

    private void foreground(Notification n) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(1, n);
        } catch (Exception e) {
            getSystemService(NotificationManager.class).notify(1, n);
        }
    }

    // ---------- chimes ----------

    private Notification chimeNote() {
        return new Notification.Builder(this, Clock.CHIMING)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Talking Clock")
            .setContentText("Chiming")
            .build();
    }

    private void doChime(int hour, int minute) {
        chiming = true;
        JSONObject d = Clock.load(this);
        String style = d.optString("style", "speak");
        boolean h24 = d.optBoolean("hour24");
        new Thread(() -> {
            if (style.equals("chime") || style.equals("both")) {
                Chime.play(minute, hour, AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY);
            }
            h.post(() -> {
                if (current == null && (style.equals("speak") || style.equals("both"))) {
                    Speaker.say(this, "It's " + Clock.timeWords(hour, minute, h24) + ".",
                        AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, this::chimeDone);
                } else {
                    chimeDone();
                }
            });
        }).start();
    }

    private void chimeDone() {
        chiming = false;
        finishIfIdle();
    }

    // ---------- ringing ----------

    private Notification ringing(String[] r) {
        PendingIntent screen = PendingIntent.getActivity(this, 4,
            new Intent(this, RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 6, new Intent(this, ClockService.class).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE);
        PendingIntent snooze = PendingIntent.getService(this, 7, new Intent(this, ClockService.class).setAction(SNOOZE),
            PendingIntent.FLAG_IMMUTABLE);
        Icon icon = Icon.createWithResource(this, R.drawable.ic_notify);
        return new Notification.Builder(this, Clock.RINGING)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(r[2] + ", " + r[3])
            .setContentText("alarm".equals(r[0]) ? "Alarm" : "Timer")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(new Notification.Action.Builder(icon, "Stop", stop).build())
            .addAction(new Notification.Action.Builder(icon, "Snooze 10 minutes", snooze).build())
            .build();
    }

    private void next() {
        stopSound();
        h.removeCallbacks(giveUp);
        if (queue.isEmpty()) {
            current = null;
            changed();
            finishIfIdle();
            return;
        }
        String[] r = queue.remove(0);
        JSONObject d = Clock.load(this);
        LocalTime t = LocalTime.now();
        String time = Clock.timeWords(t.getHour(), t.getMinute(), d.optBoolean("hour24"));
        current = new String[]{r[0], r[1], r[2], time};
        Chime.stop();
        if (wake == null) {
            wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TalkingClock:ring");
        }
        if (!wake.isHeld()) wake.acquire(GIVE_UP_MS + 60000);
        foreground(ringing(current));
        changed();
        String[] mine = current;
        Speaker.say(this, r[2] + ". It's " + time + ".", AudioAttributes.USAGE_ALARM, () -> {
            if (current == mine) startSound();
        });
        h.postDelayed(giveUp, GIVE_UP_MS);
    }

    private void startSound() {
        vibrate(true);
        Uri[] tries = {
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)};
        for (Uri u : tries) {
            if (u == null) continue;
            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(Clock.attrs(AudioAttributes.USAGE_ALARM));
                mp.setDataSource(this, u);
                mp.setLooping(true);
                mp.prepare();
                mp.start();
                player = mp;
                return;
            } catch (Exception e) {
                mp.release();
            }
        }
        // No alarm sound could be found (before the phone is first
        // unlocked, for example): beep instead.
        try {
            tones = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            h.post(beep);
        } catch (Exception ignored) { }
    }

    private void stopSound() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (tones != null) {
            h.removeCallbacks(beep);
            tones.release();
            tones = null;
        }
        vibrate(false);
    }

    private void vibrate(boolean on) {
        Vibrator v = getSystemService(Vibrator.class);
        if (v == null || !v.hasVibrator()) return;
        if (!on) {
            v.cancel();
            return;
        }
        v.vibrate(VibrationEffect.createWaveform(new long[]{0, 800, 800}, 0),
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    }

    void stopRing(boolean snooze) {
        String[] r = current;
        if (r == null) {
            finishIfIdle();
            return;
        }
        stopSound();
        Speaker.stop();
        if (snooze) {
            JSONObject d = Clock.load(this);
            long until = System.currentTimeMillis() + SNOOZE_MS;
            JSONArray alarms = d.optJSONArray("alarms"), timers = d.optJSONArray("timers");
            JSONObject alarm = "alarm".equals(r[0]) ? Clock.find(alarms, Integer.parseInt(r[1])) : null;
            if (alarm != null) {
                Clock.put(alarm, "snooze_until", until);
            } else {
                JSONObject t = new JSONObject();
                Clock.put(t, "id", Clock.newId(timers));
                Clock.put(t, "end", until);
                Clock.put(t, "label", r[2]);
                timers.put(t);
            }
            Clock.save(this, d);
            Clock.schedule(this);
            Speaker.say(this, "Snoozed for 10 minutes.", AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, null);
        }
        current = null;
        next();
    }

    private void finishIfIdle() {
        if (current != null || !queue.isEmpty() || chiming) return;
        if (wake != null && wake.isHeld()) wake.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void changed() {
        Runnable r = onChange;
        if (r != null) h.post(r);
    }
}
