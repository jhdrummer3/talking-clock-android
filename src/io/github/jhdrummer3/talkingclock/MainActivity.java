// Talking Clock for Android: the main screen, laid out like the Talking
// Clock window on Sona: Clock settings, then Alarms and timers, then
// Add an alarm, Start a timer and Say the time.
//
// Copyright (C) 2026 Josh. GPL-3.0-or-later.

package io.github.jhdrummer3.talkingclock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    private static final int REQ_PICK_CHIME = 101;
    private LinearLayout body, problems, settingsBox, alarmsBox;
    private TextView status;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            h.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Clock.channels(this);
        setTitle("Talking Clock");
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        // What Talking Clock has just done. TalkBack reads it when it changes.
        status = new TextView(this);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        status.setPadding(dp(16), dp(8), dp(16), dp(8));
        outer.addView(status);
        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(body);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(i.left, 0, i.right, i.bottom);
            }
            return insets;
        });
        setContentView(outer);

        text(body, "Double tap a line to change it. Double tap an alarm to change it, switch it on or off, "
            + "or delete it; TalkBack's actions menu has Switch and Delete too.");
        problems = group();
        heading("Clock settings");
        settingsBox = group();
        heading("Alarms and timers");
        alarmsBox = group();
        button("Add an alarm", () -> editAlarm(null));
        button("Start a timer", this::addTimer);
        button("Say the time", () -> Speaker.say(this, Clock.nowSentence(this),
            AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, null));
        heading("Say the time anywhere");
        text(body, "Swipe down from the top of the screen with two fingers, and double tap the Say the time "
            + "tile. Or touch and hold the Talking Clock icon and choose Say the time.");
        if (Build.VERSION.SDK_INT >= 33) button("Add the Say the time tile to Quick Settings", this::addTile);

        if (Clock.firstRun(this) && Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Clock.syncExternalSounds(this);
        Clock.applyPendingImportSettings(this);
        Clock.process(this, 0, false);
        ClockService s = ClockService.running;
        if (s != null && s.current != null) {
            startActivity(new Intent(this, RingActivity.class));
        }
        showProblems();
        refresh();
        h.postDelayed(tick, 5000);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        stopPreview();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        showProblems();
    }

    // ---------- building the screen ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void heading(String text) {
        heading(body, text);
    }

    private void heading(LinearLayout into, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(16), 0, dp(6));
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        into.addView(t);
    }

    private TextView text(LinearLayout into, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setPadding(0, dp(6), 0, dp(6));
        t.setFocusable(true);
        into.addView(t);
        return t;
    }

    private Button button(String text, Runnable onClick) {
        return button(body, text, onClick);
    }

    private Button button(LinearLayout into, String text, Runnable onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setMinHeight(dp(56));
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        into.addView(b, lp);
        return b;
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        body.addView(g);
        return g;
    }

    private void say(String text) {
        if (text.equals(status.getText().toString())) text = text + " ";
        status.setText(text);
    }

    /** Put TalkBack on a line, such as an alarm just set. */
    private void focus(View v) {
        v.post(() -> {
            v.requestFocus();
            v.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
            v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    private View rowFor(LinearLayout g, String key) {
        for (int i = 0; i < g.getChildCount(); i++) if (key.equals(g.getChildAt(i).getTag())) return g.getChildAt(i);
        return null;
    }

    /** Fill a list of lines. When the same lines are there already, only
     *  their words change, so TalkBack stays where it is. */
    private void fill(LinearLayout g, List<String[]> rows, Consumer<String> pick) {
        boolean same = g.getChildCount() == rows.size();
        for (int i = 0; same && i < rows.size(); i++) same = String.valueOf(rows.get(i)[0]).equals(g.getChildAt(i).getTag());
        if (same) {
            for (int i = 0; i < rows.size(); i++) {
                TextView t = (TextView) g.getChildAt(i);
                if (!rows.get(i)[1].contentEquals(t.getText())) t.setText(rows.get(i)[1]);
            }
            return;
        }
        g.removeAllViews();
        for (String[] row : rows) {
            if (row[0] == null) {
                text(g, row[1]).setTag("null");
                continue;
            }
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            b.setTag(row[0]);
            b.setText(row[1]);
            b.setAllCaps(false);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            b.setMinHeight(dp(56));
            String key = row[0];
            b.setOnClickListener(v -> pick.accept(key));
            if (key.startsWith("alarm:") || key.startsWith("timer:")) actions(b, key);
            g.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    /** TalkBack actions on an alarm or timer: switch it on or off, delete it. */
    private void actions(Button b, String key) {
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (key.startsWith("alarm:")) {
                    JSONObject a = Clock.find(Clock.load(MainActivity.this).optJSONArray("alarms"), id(key));
                    boolean on = a != null && a.optBoolean("on", true);
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.action_switch,
                        on ? "Switch it off" : "Switch it on"));
                }
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.action_delete, "Delete it"));
            }

            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (action == R.id.action_switch) {
                    switchAlarm(id(key));
                    return true;
                }
                if (action == R.id.action_delete) {
                    delete(key);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
    }

    private static int id(String key) {
        return Integer.parseInt(key.substring(key.indexOf(':') + 1));
    }

    // ---------- what's on the screen ----------

    private List<String[]> settingRows(JSONObject d) {
        boolean h24 = d.optBoolean("hour24");
        String from = Clock.hhmmWords(d.optString("quiet_from"), h24), to = Clock.hhmmWords(d.optString("quiet_to"), h24);
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"chime", "Chimes: " + Clock.name(Clock.CHIMES, d.optString("chime"))});
        rows.add(new String[]{"style", "Chimes are: " + Clock.name(Clock.STYLES, d.optString("style"))});
        String pack = Clock.packOf(this, d);
        rows.add(new String[]{"pack", "Sound pack: " + (pack == null ? "your own mix" : Clock.name(Clock.packs(this), pack))});
        rows.add(new String[]{"chime_sound", "Chime sound: " + Clock.name(Clock.chimeSounds(this), d.optString("chime_sound"))});
        rows.add(new String[]{"alarm_sound", "Alarm sound: " + Clock.name(Clock.alarmSounds(this), d.optString("alarm_sound"))});
        rows.add(new String[]{"quiet", "Quiet hours: " + (d.optBoolean("quiet") ? "on, from " + from + " to " + to : "off")});
        rows.add(new String[]{"quiet_from", "Quiet hours start at " + from});
        rows.add(new String[]{"quiet_to", "Quiet hours end at " + to});
        rows.add(new String[]{"hour24", "Time is said in: " + (h24 ? "24-hour time" : "12-hour time")});
        rows.add(new String[]{"add_chime", "Add a custom chime from your phone"});
        if (Clock.customSounds(this).length > 0) {
            rows.add(new String[]{"remove_custom", "Remove a custom sound"});
        }
        rows.add(new String[]{"test", "Play a chime now, to try it"});
        rows.add(new String[]{"test_alarm", "Play the alarm sound for 5 seconds, to try it"});
        return rows;
    }

    private List<String[]> alarmRows(JSONObject d) {
        boolean h24 = d.optBoolean("hour24");
        List<JSONObject> alarms = Clock.list(d.optJSONArray("alarms"));
        Collections.sort(alarms, (a, b) -> a.optString("time").compareTo(b.optString("time")));
        List<String[]> rows = new ArrayList<>();
        for (JSONObject a : alarms) {
            rows.add(new String[]{"alarm:" + a.optInt("id"), Clock.label(a, "Alarm") + ", "
                + Clock.hhmmWords(a.optString("time"), h24) + ", "
                + Clock.name(Clock.REPEATS, a.optString("repeat", "once")).toLowerCase(Locale.US) + ", "
                + (a.optBoolean("on", true) ? "on" : "off")
                + (a.optLong("snooze_until", 0) > 0 ? ", snoozed" : "")});
        }
        for (JSONObject t : Clock.list(d.optJSONArray("timers"))) {
            long left = Math.max(0, (t.optLong("end") - System.currentTimeMillis()) / 1000);
            rows.add(new String[]{"timer:" + t.optInt("id"), Clock.label(t, "Timer") + ", timer, "
                + (left / 60) + " minutes " + (left % 60) + " seconds left"});
        }
        if (rows.isEmpty()) rows.add(new String[]{null, "No alarms or timers. Use Add an alarm or Start a timer."});
        return rows;
    }

    private void refresh() {
        JSONObject d = Clock.load(this);
        fill(settingsBox, settingRows(d), this::pickSetting);
        fill(alarmsBox, alarmRows(d), this::pickAlarm);
    }

    private String rowText(List<String[]> rows, String key) {
        for (String[] r : rows) if (key.equals(r[0])) return r[1];
        return "";
    }

    // ---------- phone settings alarms need ----------

    private void showProblems() {
        problems.removeAllViews();
        List<String[]> found = new ArrayList<>();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) found.add(new String[]{"notify",
            "Turn on notifications, so alarms can show over the lock screen"});
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) found.add(new String[]{"full",
            "Allow full screen alarms, so the alarm screen opens when it rings"});
        if (!Clock.canBeExact(this)) found.add(new String[]{"exact",
            "Allow alarms and reminders, so alarms and chimes are on time"});
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
            found.add(new String[]{"battery", "Let Talking Clock run in the background, so the phone doesn't stop it"});
        if (found.isEmpty()) return;
        heading(problems, "Phone settings to check");
        for (String[] f : found) button(problems, f[1], () -> fix(f[0]));
    }

    private void fix(String what) {
        Uri pkg = Uri.parse("package:" + getPackageName());
        Intent i;
        switch (what) {
            case "notify":
                if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                    return;
                }
                i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                break;
            case "full":
                i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg);
                break;
            case "exact":
                i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg);
                break;
            default:
                i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg);
        }
        try {
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
        }
    }

    private void addTile() {
        if (Build.VERSION.SDK_INT < 33) return;
        getSystemService(StatusBarManager.class).requestAddTileService(
            new ComponentName(this, SayTile.class), getString(R.string.say_time),
            Icon.createWithResource(this, R.drawable.ic_notify), getMainExecutor(), result -> {
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) say("The Say the time tile is in Quick Settings.");
                else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) say("The Say the time tile is already in Quick Settings.");
                else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED) say("The tile wasn't added.");
                else say("The phone couldn't add the tile. Add it by editing Quick Settings.");
            });
    }

    // ---------- boxes that ask ----------

    private void choose(String title, String[][] options, String current, Consumer<String> got) {
        int at = -1;                        // none ticked, if current isn't one of them
        for (int i = 0; i < options.length; i++) if (options[i][0].equals(current)) at = i;
        new AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(Clock.labels(options), at, (dlg, which) -> {
                dlg.dismiss();
                got.accept(options[which][0]);
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void choose(String title, String[] items, Consumer<Integer> got) {
        new AlertDialog.Builder(this).setTitle(title)
            .setItems(items, (dlg, which) -> got.accept(which))
            .setNegativeButton("Cancel", null).show();
    }

    /** A box with a labelled text field. got gets the text, or null if cancelled. */
    private void ask(String title, String label, String current, int type, Consumer<String> got) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        l.setLabelFor(e.getId());
        e.setText(current);
        e.setSelection(e.getText().length());
        e.setSingleLine(true);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setMinHeight(dp(56));
        e.setInputType(type);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        box.addView(l);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        boolean[] answered = {false};
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("OK", (d, w) -> {
                answered[0] = true;
                got.accept(e.getText().toString());
            })
            .setNegativeButton("Cancel", null)
            .setOnDismissListener(d -> {
                if (!answered[0]) got.accept(null);
            })
            .create();
        e.setOnEditorActionListener((v, actionId, ev) -> {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
        e.requestFocus();
    }

    private static final String TIME_LABEL = "Time, for example 7:30 am, or 19:30";

    private void askTime(String title, String current, String label, Consumer<String> got) {
        ask(title, label, current, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, text -> {
            if (text == null) return;
            String t = Clock.parseTime(text);
            if (t != null) got.accept(t);
            else askTime(title, text, "That isn't a time. Try for example 7:30 am. " + TIME_LABEL, got);
        });
    }

    // ---------- settings ----------

    private void pickSetting(String key) {
        JSONObject d = Clock.load(this);
        boolean h24 = d.optBoolean("hour24");
        switch (key) {
            case "chime":
                choose("Chimes", Clock.CHIMES, d.optString("chime"), v -> set(key, v));
                break;
            case "style":
                choose("Chimes are", Clock.STYLES, d.optString("style"), v -> set(key, v));
                break;
            case "pack":
                choose("Sound pack", Clock.packs(this), String.valueOf(Clock.packOf(this, d)), this::setPack);
                break;
            case "chime_sound":
                choose("Chime sound", Clock.chimeSounds(this), d.optString(key), v -> set(key, v));
                break;
            case "alarm_sound":
                choose("Alarm sound", Clock.alarmSounds(this), d.optString(key), v -> set(key, v));
                break;
            case "add_chime":
                pickCustomAudio();
                break;
            case "remove_custom":
                String[][] custom = Clock.customSounds(this);
                if (custom.length == 0) {
                    say("No custom sounds are installed.");
                } else {
                    choose("Remove a custom sound", custom, null, this::removeCustom);
                }
                break;
            case "test_alarm":
                previewAlarm();
                break;
            case "quiet":
            case "hour24":
                set(key, !d.optBoolean(key));
                break;
            case "quiet_from":
            case "quiet_to":
                askTime(key.equals("quiet_from") ? "Quiet hours start" : "Quiet hours end",
                    Clock.hhmmEditable(d.optString(key), h24), TIME_LABEL, v -> set(key, v));
                break;
            case "test":
                tryChime(d);
                break;
            default:
        }
    }

    private void set(String key, Object value) {
        // Read again before saving: while a box was open, a timer may have
        // ended or an alarm rung.
        JSONObject d = Clock.load(this);
        if (value.equals(d.opt(key))) return;
        Clock.put(d, key, value);
        Clock.save(this, d);
        Clock.schedule(this);
        refresh();
        say(rowText(settingRows(d), key));
    }

    /** Both sounds of a sound pack at once. */
    private void setPack(String pack) {
        JSONObject d = Clock.load(this);
        Clock.put(d, "chime_sound", Clock.packChime(pack));
        Clock.put(d, "alarm_sound", Clock.packAlarm(pack));
        Clock.save(this, d);
        refresh();
        say("Sound pack: " + Clock.name(Clock.packs(this), pack) + ". Chime: "
            + Clock.name(Clock.chimeSounds(this), d.optString("chime_sound")) + ". Alarm: "
            + Clock.name(Clock.alarmSounds(this), d.optString("alarm_sound")) + ".");
    }

    private void pickCustomAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        try {
            startActivityForResult(i, REQ_PICK_CHIME);
        } catch (Exception e) {
            say("No file picker was found on this phone.");
        }
    }

    private void removeCustom(String soundKey) {
        String label = Clock.name(Clock.customSounds(this), soundKey);
        if (Clock.deleteCustomSound(this, soundKey)) {
            JSONObject d = Clock.load(this);
            Clock.save(this, d);
            Clock.schedule(this);
            refresh();
            say("Removed " + label + ".");
        } else {
            say("Could not remove " + label + ".");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK_CHIME || res != RESULT_OK || data == null || data.getData() == null) return;
        String key = Clock.importCustomChime(this, data.getData());
        if (key == null) {
            say("Could not add that audio file.");
            return;
        }
        JSONObject d = Clock.load(this);
        Clock.put(d, "chime_sound", key);
        Clock.save(this, d);
        Clock.schedule(this);
        refresh();
        say("Added custom chime: " + Clock.name(Clock.chimeSounds(this), key) + ".");
    }

    // ---------- trying the alarm sound ----------

    private MediaPlayer preview;
    private final Runnable endPreview = this::stopPreview;

    /** The alarm sound for 5 seconds, at the alarm volume. */
    private void previewAlarm() {
        stopPreview();
        for (Uri u : Clock.alarmUris(this, Clock.load(this).optString("alarm_sound"))) {
            if (u == null) continue;
            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(Clock.attrs(AudioAttributes.USAGE_ALARM));
                if ("file".equals(u.getScheme())) mp.setDataSource(u.getPath());
                else mp.setDataSource(this, u);
                mp.setLooping(true);
                mp.prepare();
                mp.start();
                preview = mp;
                h.postDelayed(endPreview, 5000);
                return;
            } catch (Exception e) {
                mp.release();
            }
        }
        say("The alarm sound couldn't be played.");
    }

    private void stopPreview() {
        h.removeCallbacks(endPreview);
        if (preview == null) return;
        try {
            preview.stop();
        } catch (Exception ignored) { }
        preview.release();
        preview = null;
    }

    /** A short quarter-hour chime, and the real time. */
    private void tryChime(JSONObject d) {
        String style = d.optString("style");
        String sound = d.optString("chime_sound");
        java.time.LocalTime now = java.time.LocalTime.now();
        boolean h24 = d.optBoolean("hour24");
        new Thread(() -> {
            if (style.equals("chime") || style.equals("both")) {
                Chime.play(this, sound, 15, now.getHour(), AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY);
            }
            if (style.equals("speak") || style.equals("both")) {
                Speaker.say(this, "It's " + Clock.timeWords(now.getHour(), now.getMinute(), h24) + ".",
                    AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, null);
            }
        }).start();
    }

    // ---------- alarms and timers ----------

    private void pickAlarm(String key) {
        JSONObject d = Clock.load(this);
        if (key.startsWith("timer:")) {
            JSONObject t = Clock.find(d.optJSONArray("timers"), id(key));
            if (t == null) return;
            choose(Clock.label(t, "Timer"), new String[]{"Delete this timer"}, w -> delete(key));
            return;
        }
        JSONObject a = Clock.find(d.optJSONArray("alarms"), id(key));
        if (a == null) return;
        boolean on = a.optBoolean("on", true);
        choose(Clock.label(a, "Alarm"), new String[]{"Change it", on ? "Switch it off" : "Switch it on", "Delete it"}, w -> {
            if (w == 0) editAlarm(a);
            else if (w == 1) switchAlarm(a.optInt("id"));
            else delete(key);
        });
    }

    private void delete(String key) {
        JSONObject d = Clock.load(this);
        Clock.remove(d.optJSONArray(key.startsWith("alarm:") ? "alarms" : "timers"), id(key));
        Clock.save(this, d);
        Clock.schedule(this);
        refresh();
        say("Deleted.");
    }

    private void switchAlarm(int id) {
        JSONObject d = Clock.load(this);
        JSONObject a = Clock.find(d.optJSONArray("alarms"), id);
        if (a == null) return;
        boolean on = !a.optBoolean("on", true);
        Clock.put(a, "on", on);
        Clock.put(a, "snooze_until", 0);
        if (on) {
            Clock.put(a, "since", System.currentTimeMillis());
            a.remove("rang");
        }
        Clock.save(this, d);
        Clock.schedule(this);
        refresh();
        say(rowText(alarmRows(d), "alarm:" + id));
    }

    private void editAlarm(JSONObject old) {
        boolean isNew = old == null;
        boolean h24 = Clock.load(this).optBoolean("hour24");
        askTime("Alarm time", isNew ? "" : Clock.hhmmEditable(old.optString("time"), h24), TIME_LABEL, t ->
            ask("Alarm name", "Name (optional, for example Wake up)", isNew ? "" : old.optString("label"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, label -> {
                    if (label == null) return;
                    choose("Repeat", Clock.REPEATS, isNew ? "once" : old.optString("repeat", "once"), repeat -> {
                        JSONObject d = Clock.load(this);
                        JSONArray alarms = d.optJSONArray("alarms");
                        JSONObject a = isNew ? null : Clock.find(alarms, old.optInt("id"));
                        if (a == null) {
                            a = new JSONObject();
                            Clock.put(a, "id", Clock.newId(alarms));
                            alarms.put(a);
                        }
                        Clock.put(a, "time", t);
                        Clock.put(a, "label", label.trim());
                        Clock.put(a, "repeat", repeat);
                        Clock.put(a, "on", true);
                        Clock.put(a, "snooze_until", 0);
                        Clock.put(a, "since", System.currentTimeMillis());
                        a.remove("rang");
                        Clock.save(this, d);
                        Clock.schedule(this);
                        refresh();
                        say("Alarm set for " + Clock.hhmmWords(t, d.optBoolean("hour24")) + ", "
                            + Clock.name(Clock.REPEATS, repeat).toLowerCase(Locale.US) + ".");
                        View row = rowFor(alarmsBox, "alarm:" + a.optInt("id"));
                        if (row != null) focus(row);
                    });
                }));
    }

    private void addTimer() {
        ask("Timer", "Minutes, for example 20, or 1.5", "",
            InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, got -> {
                if (got == null) return;
                double minutes;
                try {
                    minutes = Double.parseDouble(got.trim().replace(',', '.'));
                } catch (NumberFormatException e) {
                    say("That isn't a number of minutes.");
                    return;
                }
                if (minutes <= 0) return;
                ask("Timer name", "Name (optional, for example Pizza)", "",
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, label -> {
                        JSONObject d = Clock.load(this);
                        JSONArray timers = d.optJSONArray("timers");
                        JSONObject t = new JSONObject();
                        Clock.put(t, "id", Clock.newId(timers));
                        Clock.put(t, "end", System.currentTimeMillis() + Math.round(minutes * 60000));
                        Clock.put(t, "label", label == null ? "" : label.trim());
                        timers.put(t);
                        Clock.save(this, d);
                        Clock.schedule(this);
                        refresh();
                        say("Timer set for " + got.trim() + (minutes == 1 ? " minute." : " minutes."));
                        View row = rowFor(alarmsBox, "timer:" + t.optInt("id"));
                        if (row != null) focus(row);
                    });
            });
    }
}
