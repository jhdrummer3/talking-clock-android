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
  Westminster chime (like Big Ben), or the chime then the time. Quiet
  hours keep it silent at night. Chimes start off: turn them on in
  Clock settings.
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

Sound
- Alarms and timers use the phone's alarm volume and alarm sound.
- Chimes and the spoken time use the accessibility volume (TalkBack's
  volume, when TalkBack is on).
- The voice is the phone's text-to-speech voice.

Building it
  nix-shell sdk.nix --run ./build.sh
makes build/TalkingClock.apk. It is signed with release.keystore,
which is kept private and never published: phones only accept updates
signed with the same key.

Copyright (C) 2026 Josh. GPL-3.0-or-later (see LICENSE).
