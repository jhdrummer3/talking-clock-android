// Talking Clock for Android: the settings, alarms and timers, the words
// the time is said in, and when the next alarm, timer or chime is due.
// It works like the Talking Clock in Sona (sona-tools/sona-clock).
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.text.format.DateFormat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.zone.ZoneOffsetTransition;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Clock {
    static final String[] DAYS = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};
    static final String[][] REPEATS = {
        {"once", "Once"}, {"daily", "Every day"}, {"weekdays", "Weekdays"}, {"weekends", "Weekends"},
        {"monday", "Every Monday"}, {"tuesday", "Every Tuesday"}, {"wednesday", "Every Wednesday"},
        {"thursday", "Every Thursday"}, {"friday", "Every Friday"}, {"saturday", "Every Saturday"},
        {"sunday", "Every Sunday"}};
    static final String[][] CHIMES = {
        {"off", "Off"}, {"hour", "Every hour"}, {"half", "Every half hour"}, {"quarter", "Every quarter hour"}};
    static final String[][] STYLES = {
        {"speak", "Say the time"}, {"chime", "Chime"}, {"both", "Chime, then say the time"}};

    /** Sound packs: a chime and an alarm sound that go together. A pack's
     *  chime and alarm sound have the pack's own name, except Standard's:
     *  the Westminster chime and the phone's own alarm sound. */
    static final String[][] PACKS = {
        {"standard", "Standard"}, {"grandfather", "Grandfather clock"}, {"church", "Church bells"},
        {"cuckoo", "Cuckoo clock"}, {"farmyard", "Farmyard"}, {"digital", "Digital"}, {"calm", "Calm"}};
    static final String[][] CHIME_SOUNDS = {
        {"westminster", "Westminster chime"}, {"grandfather", "Grandfather clock"},
        {"church", "Church bell"}, {"cuckoo", "Cuckoo clock"}, {"farmyard", "Cow bell"},
        {"digital", "Digital watch beep"}, {"calm", "Singing bowl"}};
    static final String[][] ALARM_SOUNDS = {
        {"phone", "The phone's alarm sound"}, {"grandfather", "Wind-up alarm clock"},
        {"church", "Church bells ringing"}, {"cuckoo", "Cuckoo clock"}, {"farmyard", "Rooster"},
        {"digital", "Digital watch alarm"}, {"calm", "Blackbird singing"}};

    /** An alarm that fell due while the phone was off still rings, if that
     *  was no longer ago than this. A little over an hour, so that on the
     *  night the clocks go forward (1:59 is followed by 3:00) an alarm set
     *  between 2:00 and 2:59 rings at 3:00 and is not skipped. */
    static final int CATCH_UP_MINUTES = 65;

    static final String TICK = "io.github.jhdrummer3.talkingclock.TICK";
    static final String CHIME = "io.github.jhdrummer3.talkingclock.CHIME";

    private Clock() { }

    // ---------- lists of choices ----------

    static String name(String[][] list, String key) {
        for (String[] p : list) if (p[0].equals(key)) return p[1];
        return list[0][1];
    }

    static String[] labels(String[][] list) {
        String[] out = new String[list.length];
        for (int i = 0; i < list.length; i++) out[i] = list[i][1];
        return out;
    }

    // ---------- sound packs ----------

    static String packChime(String pack) {
        return "standard".equals(pack) ? "westminster" : pack;
    }

    static String packAlarm(String pack) {
        return "standard".equals(pack) ? "phone" : pack;
    }

    /** The pack whose chime and alarm sound are both chosen, or null when
     *  they come from different packs. */
    static String packOf(JSONObject d) {
        for (String[] p : PACKS) {
            if (packChime(p[0]).equals(d.optString("chime_sound"))
                && packAlarm(p[0]).equals(d.optString("alarm_sound"))) return p[0];
        }
        return null;
    }

    /** The one strike (or ring) of a chime sound, or 0 for Westminster,
     *  which is made on the phone. */
    static int chimeRes(String sound) {
        switch (sound) {
            case "grandfather": return R.raw.chime_grandfather;
            case "church": return R.raw.chime_church;
            case "cuckoo": return R.raw.chime_cuckoo;
            case "farmyard": return R.raw.chime_farmyard;
            case "digital": return R.raw.chime_digital;
            case "calm": return R.raw.chime_calm;
            default: return 0;
        }
    }

    /** The alarm sounds to try, in order: the chosen one, then the
     *  phone's own (when a sound from this app can't be played). */
    static Uri[] alarmUris(Context c, String sound) {
        int res;
        switch (sound) {
            case "grandfather": res = R.raw.alarm_grandfather; break;
            case "church": res = R.raw.alarm_church; break;
            case "cuckoo": res = R.raw.alarm_cuckoo; break;
            case "farmyard": res = R.raw.alarm_farmyard; break;
            case "digital": res = R.raw.alarm_digital; break;
            case "calm": res = R.raw.alarm_calm; break;
            default: res = 0;
        }
        return new Uri[]{
            res == 0 ? null : Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + c.getPackageName() + "/" + res),
            RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)};
    }

    // ---------- settings, alarms and timers ----------

    /** Kept in storage that can be read before the phone is first
     *  unlocked, so alarms ring after a restart too. */
    private static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("clock", Context.MODE_PRIVATE);
    }

    static synchronized JSONObject load(Context c) {
        JSONObject d;
        try {
            d = new JSONObject(prefs(c).getString("clock", "{}"));
        } catch (JSONException e) {
            d = new JSONObject();
        }
        def(d, "chime", "off");
        def(d, "style", "speak");
        def(d, "chime_sound", "westminster");
        def(d, "alarm_sound", "phone");
        known(d, "chime_sound", CHIME_SOUNDS);
        known(d, "alarm_sound", ALARM_SOUNDS);
        def(d, "hour24", DateFormat.is24HourFormat(c));
        def(d, "quiet", true);
        def(d, "quiet_from", "22:00");
        def(d, "quiet_to", "07:00");
        def(d, "alarms", new JSONArray());
        def(d, "timers", new JSONArray());
        return d;
    }

    static synchronized void save(Context c, JSONObject d) {
        prefs(c).edit().putString("clock", d.toString()).commit();
    }

    static synchronized boolean firstRun(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("welcomed", false)) return false;
        p.edit().putBoolean("welcomed", true).commit();
        return true;
    }

    private static void def(JSONObject d, String k, Object v) {
        if (!d.has(k)) put(d, k, v);
    }

    /** A choice this version doesn't know goes back to the first one. */
    private static void known(JSONObject d, String k, String[][] list) {
        String v = d.optString(k);
        for (String[] p : list) if (p[0].equals(v)) return;
        put(d, k, list[0][0]);
    }

    static void put(JSONObject o, String k, Object v) {
        try {
            o.put(k, v);
        } catch (JSONException ignored) { }
    }

    static List<JSONObject> list(JSONArray a) {
        List<JSONObject> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) out.add(a.optJSONObject(i));
        return out;
    }

    static int newId(JSONArray a) {
        int max = 0;
        for (JSONObject o : list(a)) max = Math.max(max, o.optInt("id"));
        return max + 1;
    }

    static JSONObject find(JSONArray a, int id) {
        for (JSONObject o : list(a)) if (o.optInt("id") == id) return o;
        return null;
    }

    static void remove(JSONArray a, int id) {
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optInt("id") == id) a.remove(i);
        }
    }

    static String label(JSONObject item, String otherwise) {
        String l = item.optString("label").trim();
        return l.isEmpty() ? otherwise : l;
    }

    // ---------- saying the time ----------

    static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    static String timeWords(int hour, int minute, boolean hour24) {
        if (hour24) return hour + ":" + two(minute);
        int h = hour % 12 == 0 ? 12 : hour % 12;
        String ampm = hour < 12 ? "AM" : "PM";
        return minute == 0 ? h + " o'clock " + ampm : h + ":" + two(minute) + " " + ampm;
    }

    static int[] hm(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])};
        } catch (Exception e) {
            return new int[]{7, 0};
        }
    }

    static String hhmmWords(String hhmm, boolean hour24) {
        int[] t = hm(hhmm);
        return timeWords(t[0], t[1], hour24);
    }

    /** A time to type over when changing it: 7:00 AM, not 7 o'clock AM. */
    static String hhmmEditable(String hhmm, boolean hour24) {
        int[] t = hm(hhmm);
        if (hour24) return t[0] + ":" + two(t[1]);
        return (t[0] % 12 == 0 ? 12 : t[0] % 12) + ":" + two(t[1]) + (t[0] < 12 ? " AM" : " PM");
    }

    static String nowSentence(Context c) {
        LocalDateTime n = LocalDateTime.now();
        Locale l = Locale.getDefault();
        return "It's " + timeWords(n.getHour(), n.getMinute(), load(c).optBoolean("hour24")) + ", "
            + n.getDayOfWeek().getDisplayName(TextStyle.FULL, l) + ", "
            + n.getMonth().getDisplayName(TextStyle.FULL, l) + " " + n.getDayOfMonth() + ".";
    }

    /** '7:30', '7:30 pm', '19:30', '7 am', '730' -> '19:30', or null. */
    static String parseTime(String text) {
        String t = text.trim().toLowerCase(Locale.US).replace(".", "").replace(" ", "");
        char suffix = 0;
        for (String s : new String[]{"am", "pm", "a", "p"}) {
            if (t.endsWith(s)) {
                suffix = s.charAt(0);
                t = t.substring(0, t.length() - s.length());
                break;
            }
        }
        String hs, ms;
        int colon = t.indexOf(':');
        if (colon >= 0) {
            hs = t.substring(0, colon);
            ms = t.substring(colon + 1);
        } else if ((t.length() == 3 || t.length() == 4) && t.matches("[0-9]+")) {
            hs = t.substring(0, t.length() - 2);
            ms = t.substring(t.length() - 2);
        } else {
            hs = t;
            ms = "0";
        }
        int h, m;
        try {
            h = Integer.parseInt(hs);
            m = Integer.parseInt(ms);
        } catch (NumberFormatException e) {
            return null;
        }
        if (suffix != 0) {
            if (h < 1 || h > 12) return null;
            h = h % 12 + (suffix == 'p' ? 12 : 0);
        }
        if (h < 0 || h >= 24 || m < 0 || m >= 60) return null;
        return two(h) + ":" + two(m);
    }

    // ---------- when things are due ----------

    static boolean inQuietHours(JSONObject d, LocalTime t) {
        if (!d.optBoolean("quiet")) return false;
        String start = d.optString("quiet_from"), end = d.optString("quiet_to");
        String now = two(t.getHour()) + ":" + two(t.getMinute());
        if (start.compareTo(end) <= 0) return start.compareTo(now) <= 0 && now.compareTo(end) < 0;
        return now.compareTo(start) >= 0 || now.compareTo(end) < 0;
    }

    static boolean chimeDue(String mode, int minute) {
        return (minute == 0 && (mode.equals("hour") || mode.equals("half") || mode.equals("quarter")))
            || (minute == 30 && (mode.equals("half") || mode.equals("quarter")))
            || ((minute == 15 || minute == 45) && mode.equals("quarter"));
    }

    static boolean repeatsOn(String rep, DayOfWeek day) {
        int d = day.getValue() - 1;   // 0 is Monday
        return rep.equals("once") || rep.equals("daily") || (rep.equals("weekdays") && d < 5)
            || (rep.equals("weekends") && d >= 5) || rep.equals(DAYS[d]);
    }

    static boolean alarmDue(JSONObject alarm, LocalDateTime t) {
        if (!alarm.optBoolean("on", true)) return false;
        if (!alarm.optString("time").equals(two(t.getHour()) + ":" + two(t.getMinute()))) return false;
        return repeatsOn(alarm.optString("repeat", "once"), t.getDayOfWeek());
    }

    static LocalDateTime local(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    /** The moment a wall-clock time happens. A time skipped when the clocks
     *  go forward happens at the moment they jump. */
    static long moment(LocalDateTime t) {
        ZoneId z = ZoneId.systemDefault();
        ZoneOffsetTransition tr = z.getRules().getTransition(t);
        if (tr != null && tr.isGap()) return tr.toEpochSecond() * 1000;
        return t.atZone(z).toInstant().toEpochMilli();
    }

    /** The alarms to ring now. Wall-clock minutes are checked back to an
     *  hour or so ago, or to when the alarm was set. Each alarm is marked
     *  with the day and time it rang for ("rang"), so the same alarm never
     *  rings twice for one time: not on the night the clocks go back, when
     *  1:00 to 1:59 comes round twice, and not when the clock is corrected. */
    static List<JSONObject> dueAlarms(JSONObject d, LocalDateTime now) {
        List<JSONObject> out = new ArrayList<>();
        LocalDateTime nowMin = now.truncatedTo(ChronoUnit.MINUTES);
        for (JSONObject alarm : list(d.optJSONArray("alarms"))) {
            LocalDateTime from = nowMin.minusMinutes(CATCH_UP_MINUTES);
            long since = alarm.optLong("since", 0);
            if (since > 0) {
                LocalDateTime s = local(since).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
                if (s.isAfter(from)) from = s;
            }
            for (LocalDateTime t = from; !t.isAfter(nowMin); t = t.plusMinutes(1)) {
                String mark = t.toLocalDate() + " " + alarm.optString("time");
                if (alarmDue(alarm, t) && !mark.equals(alarm.optString("rang"))) {
                    put(alarm, "rang", mark);
                    if (alarm.optString("repeat", "once").equals("once")) put(alarm, "on", false);
                    out.add(alarm);
                    break;
                }
            }
        }
        return out;
    }

    /** When the next alarm, snoozed alarm or timer is due, or MAX_VALUE. */
    static long nextRing(JSONObject d, long nowMs) {
        long best = Long.MAX_VALUE;
        LocalDateTime nowMin = local(nowMs).truncatedTo(ChronoUnit.MINUTES);
        for (JSONObject alarm : list(d.optJSONArray("alarms"))) {
            long snooze = alarm.optLong("snooze_until", 0);
            if (snooze > 0) best = Math.min(best, snooze);
            if (!alarm.optBoolean("on", true)) continue;
            int[] hm = hm(alarm.optString("time"));
            String rep = alarm.optString("repeat", "once");
            for (int i = 0; i <= 8; i++) {
                LocalDate day = nowMin.toLocalDate().plusDays(i);
                LocalDateTime t = day.atTime(hm[0], hm[1]);
                if (!t.isAfter(nowMin) || !repeatsOn(rep, day.getDayOfWeek())) continue;
                if ((day + " " + alarm.optString("time")).equals(alarm.optString("rang"))) continue;
                best = Math.min(best, moment(t));
                break;
            }
        }
        for (JSONObject timer : list(d.optJSONArray("timers"))) best = Math.min(best, timer.optLong("end"));
        return best;
    }

    /** When the next chime is due, outside quiet hours, or MAX_VALUE. */
    static long nextChime(JSONObject d, long nowMs) {
        String mode = d.optString("chime", "off");
        if (mode.equals("off")) return Long.MAX_VALUE;
        LocalDateTime t = local(nowMs).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
        t = t.plusMinutes((15 - t.getMinute() % 15) % 15);
        for (int i = 0; i < 24 * 4 + 2; i++, t = t.plusMinutes(15)) {
            if (chimeDue(mode, t.getMinute()) && !inQuietHours(d, t.toLocalTime())) return moment(t);
        }
        return Long.MAX_VALUE;
    }

    // ---------- the phone's alarm service ----------

    static boolean canBeExact(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    private static PendingIntent wake(Context c, int code, String action, long at) {
        Intent i = new Intent(c, ClockReceiver.class).setAction(action).putExtra("at", at);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Ask Android to wake Talking Clock for the next alarm or timer, and
     *  for the next chime. */
    static void schedule(Context c) {
        JSONObject d = load(c);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        boolean exact = canBeExact(c);
        long now = System.currentTimeMillis();

        long ring = nextRing(d, now);
        PendingIntent tick = wake(c, 1, TICK, ring);
        if (ring == Long.MAX_VALUE) {
            am.cancel(tick);
        } else if (exact) {
            PendingIntent show = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(ring, show), tick);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ring, tick);
        }

        long chime = nextChime(d, now);
        PendingIntent ch = wake(c, 2, CHIME, chime);
        if (chime == Long.MAX_VALUE) am.cancel(ch);
        else if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, chime, ch);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, chime, ch);
    }

    /** Ring whatever is due, chime if it's time to, and plan the next ones.
     *  at is when Android was asked to wake us (0 if not known). */
    static void process(Context c, long at, boolean chime) {
        long nowMs = Math.max(System.currentTimeMillis(), at);
        LocalDateTime now = local(nowMs);
        LocalDateTime nowMin = now.truncatedTo(ChronoUnit.MINUTES);
        JSONObject d = load(c);
        List<String[]> rings = new ArrayList<>();
        boolean changed = false;
        for (JSONObject alarm : dueAlarms(d, now)) {
            rings.add(new String[]{"alarm", String.valueOf(alarm.optInt("id")), label(alarm, "Alarm")});
            changed = true;
        }
        for (JSONObject alarm : list(d.optJSONArray("alarms"))) {
            long snooze = alarm.optLong("snooze_until", 0);
            if (snooze > 0 && nowMs >= snooze - 1000) {
                put(alarm, "snooze_until", 0);
                rings.add(new String[]{"alarm", String.valueOf(alarm.optInt("id")), label(alarm, "Alarm")});
                changed = true;
            }
        }
        JSONArray keep = new JSONArray();
        for (JSONObject timer : list(d.optJSONArray("timers"))) {
            if (nowMs >= timer.optLong("end") - 1000) {
                rings.add(new String[]{"timer", String.valueOf(timer.optInt("id")), label(timer, "Timer")});
                changed = true;
            } else {
                keep.put(timer);
            }
        }
        put(d, "timers", keep);
        if (!rings.isEmpty()) put(d, "rang_minute", nowMin.toString());
        if (changed) save(c, d);
        for (String[] r : rings) ClockService.ring(c, r);
        // A chime that is late (the phone was busy or asleep) is left out.
        // When an alarm or timer rings in the same minute, it says the time
        // itself, so the chime is left out then too.
        if (chime && at > 0 && System.currentTimeMillis() - at < 120000
            && chimeDue(d.optString("chime"), nowMin.getMinute())
            && !inQuietHours(d, nowMin.toLocalTime())
            && !nowMin.toString().equals(d.optString("rang_minute"))) {
            ClockService.chime(c, nowMin.getHour(), nowMin.getMinute());
        }
        schedule(c);
    }

    // ---------- notifications ----------

    static final String RINGING = "ringing", CHIMING = "chimes", MISSED = "missed";

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ring = new NotificationChannel(RINGING, "Alarms and timers ringing",
            NotificationManager.IMPORTANCE_HIGH);
        ring.setSound(null, null);
        ring.enableVibration(false);
        ring.setBypassDnd(true);
        ring.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ring);
        NotificationChannel chime = new NotificationChannel(CHIMING, "Chimes", NotificationManager.IMPORTANCE_LOW);
        chime.setSound(null, null);
        nm.createNotificationChannel(chime);
        NotificationChannel missed = new NotificationChannel(MISSED, "Alarms that couldn't ring",
            NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(missed);
    }

    static AudioAttributes attrs(int usage) {
        return new AudioAttributes.Builder().setUsage(usage)
            .setContentType(usage == AudioAttributes.USAGE_ALARM ? AudioAttributes.CONTENT_TYPE_SONIFICATION
                : AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }
}
