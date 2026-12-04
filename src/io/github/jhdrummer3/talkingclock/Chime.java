// Talking Clock for Android: the Westminster chime (like Big Ben), made
// on the phone from plucked bell notes, the same tune and timing as the
// chime in Sona's Talking Clock.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

final class Chime {
    static final int RATE = 22050;

    // The Westminster Quarters: four four-note phrases, from E major's bells.
    private static final double GS4 = 415.305, FS4 = 369.994, E4 = 329.628, B3 = 246.942, E3 = 164.814;
    private static final double[][] PHRASES = {
        {GS4, FS4, E4, B3}, {E4, GS4, FS4, B3}, {E4, FS4, GS4, E4}, {GS4, E4, FS4, B3}, {B3, FS4, GS4, E4}};

    private static volatile AudioTrack playing;
    private static volatile boolean stopped;

    private Chime() { }

    static int[] quarters(int minute) {
        switch (minute) {
            case 15: return new int[]{0};
            case 30: return new int[]{1, 2};
            case 45: return new int[]{3, 4, 0};
            case 0: return new int[]{1, 2, 3, 4};
            default: return new int[]{0};
        }
    }

    /** The chime for this quarter, and on the hour the hour's strikes. */
    static short[] make(int minute, int hour) {
        int strikes = minute == 0 ? (hour % 12 == 0 ? 12 : hour % 12) : 0;
        int[] qs = quarters(minute);
        double total = qs.length * (0.7 * 3 + 1.4) + strikes * 1.8;
        float[] out = new float[(int) (total * RATE) + 1];
        Random r = new Random(7);
        int pos = 0;
        for (int q : qs) {
            for (int j = 0; j < 4; j++) pos += bell(out, pos, PHRASES[q][j], j == 3 ? 1.4 : 0.7, r);
        }
        for (int i = 0; i < strikes; i++) pos += bell(out, pos, E3, 1.8, r);
        short[] pcm = new short[pos];
        for (int i = 0; i < pos; i++) pcm[i] = (short) Math.max(-32767, Math.min(32767, out[i] * 32767));
        return pcm;
    }

    /** One plucked bell note: fades out over the last nine tenths. */
    private static int bell(float[] out, int start, double freq, double secs, Random r) {
        int n = Math.min((int) (secs * RATE), out.length - start);
        int period = Math.max(2, (int) Math.round(RATE / freq));
        float[] buf = new float[period];
        for (int i = 0; i < period; i++) buf[i] = r.nextFloat() * 2 - 1;
        for (int i = 1; i < period; i++) buf[i] = (buf[i] + buf[i - 1]) / 2;   // a softer strike
        int fade = n / 10, k = 0;
        for (int i = 0; i < n; i++) {
            float v = buf[k];
            int next = (k + 1) % period;
            buf[k] = 0.9985f * 0.5f * (buf[k] + buf[next]);
            k = next;
            double g = i < fade ? 1 : 1 - (i - fade) / (double) (n - fade);
            out[start + i] += (float) (v * g * 0.5);
        }
        return n;
    }

    /** Play the chime and wait for it to finish (or be stopped). */
    static void play(int minute, int hour, int usage) {
        short[] pcm = make(minute, hour);
        AudioTrack t;
        try {
            t = new AudioTrack.Builder()
                .setAudioAttributes(Clock.attrs(usage))
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.length * 2)
                .build();
            t.write(pcm, 0, pcm.length);
        } catch (Exception e) {
            return;
        }
        stopped = false;
        playing = t;
        try {
            t.play();
            long until = System.currentTimeMillis() + pcm.length * 1000L / RATE + 2000;
            while (!stopped && System.currentTimeMillis() < until && t.getPlaybackHeadPosition() < pcm.length) {
                Thread.sleep(100);
            }
            t.stop();
        } catch (Exception ignored) {
        } finally {
            playing = null;
            t.release();
        }
    }

    static void stop() {
        stopped = true;
    }
}
