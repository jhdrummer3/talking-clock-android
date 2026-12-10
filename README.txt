Talking Clock for Android
=========================

TalkingClock.apk is the Talking Clock from Sona, for Android phones
such as Google Pixel and Samsung Galaxy. It needs Android 8 or newer.
It is made for TalkBack: every line and button is labeled, and the
screen is divided by headings.

Putting it on your phone
1. Copy TalkingClock.apk to the phone: by USB cable or Google Drive.
   Don't email it: Gmail blocks APK files. Or plug the phone in with
   USB debugging on and run: adb install -r TalkingClock.apk
2. On the phone, open the file (for example from the Files app).
3. Android asks to allow installing apps from that app. Choose
   Settings, turn on "Allow from this source", then go back.
4. Choose Install. Google Play Protect may warn that it doesn't know
   this app. Choose "More details", then "Install anyway".
5. Open Talking Clock and allow notifications when asked.
6. If the screen shows a "Phone settings to check" heading, double tap
   each button under it. They make sure alarms ring on time and open
   over the lock screen. On Samsung Galaxy phones, the battery one
   matters most.

What it does (the same as the Talking Clock on Sona)
- Chimes every hour, half hour or quarter hour, as the spoken time, a
  chime, or the chime then the time. Quiet hours keep it silent at
  night. Chimes start off: turn them on in Clock settings.
- Seven sound packs, each with a chime and an alarm sound (see Sound
  packs below).
- Alarms with a name, repeating once, every day, on weekdays, on
  weekends, or one day of the week.
- Timers, for example 20 minutes, or 1.5.
- When an alarm or timer rings, the phone says what it is and the
  time, then the alarm sound plays and the phone vibrates. The ring
  screen opens over the lock screen, with Stop first and Snooze 10
  minutes second. With a keyboard, S stops it and Z snoozes it. It
  stops by itself after 10 minutes.
- Time said in 12-hour or 24-hour time.

How to use it
- The main screen has Clock settings, then Alarms and timers, then
  the Add an alarm, Start a timer and Say the time buttons.
- Double tap a setting to change it.
- Double tap an alarm to change it, switch it on or off, or delete
  it. TalkBack's actions menu on an alarm also has Switch it on or off
  and Delete it.
- Times can be typed as 7:30 am, 7:30 pm, 19:30, 7 am or 730.

Say the time anywhere (like Control+Alt+K on Sona)
- Quick Settings: swipe down from the top with two fingers, and double
  tap Say the time. Use the "Add the Say the time tile" button in the
  app to put it there.
- Or touch and hold the Talking Clock icon and choose Say the time.
  That can also be dragged to the home screen.

Sound packs (new in 1.1)
Choose one in Clock settings, under "Sound pack". It sets the chime
and the alarm sound together. "Chime sound" and "Alarm sound" can also
be chosen one at a time, from any pack: the pack then says "your own
mix". "Play a chime now" and "Play the alarm sound for 5 seconds" try
them out.
- Standard: the Westminster chime (like Big Ben) and the phone's own
  alarm sound. This is how Talking Clock 1.0 sounded, and it stays
  the choice until you change it.
- Grandfather clock: a pendulum clock strikes, and an old wind-up
  alarm clock rings.
- Church bells: a church bell strikes, and church bells ring.
- Cuckoo clock: the cuckoo calls, and a cuckoo clock calls for the
  alarm.
- Farmyard: a cow bell clanks, and a rooster crows.
- Digital: a digital watch beeps, and a digital watch alarm beeps.
- Calm: a singing bowl rings once, and a blackbird sings.
On the hour, the chimes strike the hour: three times at three o'clock,
twelve at noon. At the quarter and half hours they strike once. The
Westminster chime plays its tune, then strikes the hour. The singing
bowl rings once, at any time.

Custom sounds (new in 1.2)
- Choose "Add a custom chime from your phone" in Clock settings to pick
  any audio file from your phone and set it as your chime.
- You can also push custom chime_<id>.wav, alarm_<id>.ogg and
  <id>.json files from Sona (sona-clock-android-push) into
  /sdcard/Android/data/io.github.jhdrummer3.talkingclock/files/sounds/.
- Use "Remove a custom sound" in Clock settings to delete any added
  custom sound.

Sound
- Alarms and timers use the phone's alarm volume. The sound is the
  one in your sound pack. If it can't be played, the phone's own alarm
  sound plays instead.
- Chimes and the spoken time use the accessibility volume (TalkBack's
  volume, when TalkBack is on).
- The voice is the phone's text-to-speech voice.

Building it
  nix-shell sdk.nix --run ./build.sh
makes build/TalkingClock.apk. It is signed with release.keystore,
which is kept private and never published: phones only accept updates
signed with the same key.

Where the sounds come from
All are free for anyone to use (CC0, public domain). They were trimmed,
faded and evened out in loudness for the app.
- From BigSoundBank (bigsoundbank.com), by Joseph Sardin, CC0:
  1 pendulum chime (3360), Mechanical alarm clock ring 1 (2657),
  Church bell (0135), 4 church bells (0829), Song of rooster (0283),
  Cock song 1 (0440), Digital watch beep 1 (2254), Digital watch alarm
  (2256), Tibetan bowl struck (1110), Common blackbird 3 and 13 (3476,
  3486).
- From Freesound (freesound.org), CC0: "Cuckoo Clock.wav" by
  DiArchangeli (sound 128177), and "Cow Bells 01.wav" by LilMati
  (sound 481151).

Copyright (C) 2026 Josh. GPL-3.0-or-later (see LICENSE). The sounds
are CC0, as above.
