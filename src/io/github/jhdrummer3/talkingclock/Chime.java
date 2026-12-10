// Talking Clock for Android: the chimes. The Westminster chime (like Big
// Ben) is made on the phone from plucked bell notes, the same tune and
// timing as the chime in Sona's Talking Clock. The other chimes come from
// a sound pack: on the hour they strike the hour (a cuckoo calls three
// times at three o'clock), and at the other times they strike once.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class Chime {
    static final int RATE = 22050;

    // The Westminster Quarters: four four-note phrases, from E major's bells.
    private static final double GS4 = 415.305, FS4 = 369.994, E4 = 329.628, B3 = 246.942, E3 = 164.814;
    private static final double[][] PHRASES = {
        {GS4, FS4, E4, B3}, {E4, GS4, FS4, B3}, {E4, FS4, GS4, E4}, {GS4, E4, FS4, B3}, {B3, FS4, GS4, E4}};

    private static volatile AudioTrack playing;
    private static volatile MediaPlayer playingMedia;
    private static volatile CountDownLatch mediaLatch;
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

    /** How far apart one chime sound's strikes are, in seconds. 0: it
     *  rings once, whatever the time (the singing bowl). */
    static double spacing(String sound) {
        switch (sound) {
            case "grandfather": return 1.8;
            case "church": return 2.0;
            case "cuckoo": return 1.0;
            case "farmyard": return 1.2;
            case "digital": return 0.7;
            default: return 0;
        }
    }

    /** A sound pack's chime: on the hour the hour's strikes, otherwise
     *  one. Null if its sound couldn't be read. */
    static short[] struck(Context c, String sound, int minute, int hour) {
        short[] one = wav(c, Clock.chimeRes(sound));
        if (one == null) return null;
        double gap = spacing(sound);
        int times = gap > 0 && minute == 0 ? (hour % 12 == 0 ? 12 : hour % 12) : 1;
        int step = (int) (gap * RATE);
        int[] mix = new int[step * (times - 1) + one.length];
        for (int t = 0; t < times; t++) {
            for (int i = 0; i < one.length; i++) mix[t * step + i] += one[i];
        }
        short[] pcm = new short[mix.length];
        for (int i = 0; i < mix.length; i++) pcm[i] = (short) Math.max(-32767, Math.min(32767, mix[i]));
        return pcm;
    }

    /** The sound in a WAV file from the app (16-bit, one channel, at RATE,
     *  the way the chime sounds were made), or null. */
    static short[] wav(Context c, int res) {
        if (res == 0) return null;
        try (InputStream in = c.getResources().openRawResource(res)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) all.write(buf, 0, n);
            ByteBuffer b = ByteBuffer.wrap(all.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
            int pos = 12;                                   // after "RIFF", its size, "WAVE"
            while (pos + 8 <= b.limit()) {
                int size = b.getInt(pos + 4);
                if (b.get(pos) == 'd' && b.get(pos + 1) == 'a' && b.get(pos + 2) == 't' && b.get(pos + 3) == 'a') {
                    int n = Math.min(size, b.limit() - pos - 8) / 2;
                    short[] pcm = new short[n];
                    for (int i = 0; i < n; i++) pcm[i] = b.getShort(pos + 8 + i * 2);
                    return pcm;
                }
                if (size < 0) return null;
                pos += 8 + size + (size & 1);
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** Play the chime in the chosen sound and wait for it to finish (or
     *  be stopped). */
    static void play(Context c, String sound, int minute, int hour, int usage) {
        if (!"westminster".equals(sound) && Clock.chimeRes(sound) == 0) {
            File custom = Clock.customChimeFile(c, sound);
            if (custom != null && custom.isFile()) {
                playFile(custom, usage);
                return;
            }
        }
        short[] pcm = "westminster".equals(sound) ? null : struck(c, sound, minute, hour);
        if (pcm == null) pcm = make(minute, hour);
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

    private static void playFile(File file, int usage) {
        MediaPlayer mp = new MediaPlayer();
        CountDownLatch done = new CountDownLatch(1);
        stopped = false;
        playingMedia = mp;
        mediaLatch = done;
        try {
            mp.setAudioAttributes(Clock.attrs(usage));
            mp.setDataSource(file.getAbsolutePath());
            mp.setOnCompletionListener(m -> done.countDown());
            mp.setOnErrorListener((m, what, extra) -> {
                done.countDown();
                return true;
            });
            mp.prepare();
            if (!stopped) {
                mp.start();
                done.await(60, TimeUnit.SECONDS);
            }
        } catch (Exception ignored) {
        } finally {
            playingMedia = null;
            mediaLatch = null;
            try {
                mp.stop();
            } catch (Exception ignored) { }
            try {
                mp.release();
            } catch (Exception ignored) { }
        }
    }

    static void stop() {
        stopped = true;
        CountDownLatch latch = mediaLatch;
        if (latch != null) latch.countDown();
        MediaPlayer mp = playingMedia;
        if (mp != null) {
            try {
                mp.stop();
            } catch (Exception ignored) { }
        }
    }
}
