// Talking Clock for Android: speaking with the phone's text-to-speech
// voice (Settings, Accessibility, Text-to-speech output).
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Speaker {
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static TextToSpeech tts;
    private static int state;   // 0 starting, 1 ready, -1 failed
    private static final List<Runnable> waiting = new ArrayList<>();
    private static final Map<String, Runnable> after = new HashMap<>();
    private static int count;

    private Speaker() { }

    /** Say text out loud. usage is an AudioAttributes usage: alarms speak
     *  at the alarm volume. done runs when it's finished (or failed). */
    static void say(Context c, String text, int usage, Runnable done) {
        Context app = c.getApplicationContext();
        H.post(() -> sayNow(app, text, usage, done));
    }

    static void stop() {
        H.post(() -> {
            if (tts != null && state == 1) tts.stop();
        });
    }

    private static void sayNow(Context c, String text, int usage, Runnable done) {
        if (tts == null || state == -1) {
            state = 0;
            tts = new TextToSpeech(c, status -> H.post(() -> {
                state = status == TextToSpeech.SUCCESS ? 1 : -1;
                if (state == 1) tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { finished(id); }
                    @Override public void onError(String id) { finished(id); }
                    @Override public void onStop(String id, boolean interrupted) { finished(id); }
                });
                List<Runnable> w = new ArrayList<>(waiting);
                waiting.clear();
                for (Runnable r : w) r.run();
            }));
        }
        Runnable go = () -> {
            if (state != 1) {
                if (done != null) done.run();
                return;
            }
            tts.setAudioAttributes(Clock.attrs(usage));
            String id = "say" + (++count);
            if (done != null) {
                after.put(id, done);
                H.postDelayed(() -> finished(id), 30000);   // in case the voice never says it's done
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id);
        };
        if (state == 0) waiting.add(go);
        else go.run();
    }

    private static void finished(String id) {
        H.post(() -> {
            Runnable r = after.remove(id);
            if (r != null) r.run();
        });
    }
}
