# IRIS 2.3: update guide

**What's new in 2.3**
- 🎛️ **BOOT menu.** Press BOOT once and a menu appears: **Focus timer**, **Clock**, **Relax mode**, and **My GIF / My photo** (if you've added one). Flick IRIS right or left to move, press BOOT once to choose, press BOOT twice quickly to go back or close.
- ⏱️ **Focus timer.** Choose 15, 30, 60 or 120 minutes. Long sessions take a 5-minute break after every 60 minutes. Your phone tells you when a break starts, when it ends and when you're done.
- 🕰️ **6 new clock styles** (choose in the app): LED Segments, Binary, Rings, Oscilloscope, Retro Pixel, My GIF. You can also browse them on IRIS through the menu.
- 🛠️ **Relax mode.** A mini IRIS soldering, probing signals on a scope, routing a PCB, building a humanoid, running a pick-and-place arm and flashing firmware. Plus your two robots: the **humanoid warming up** (marching, waving, flexing), the **service robot saying hi** (glides in, waves, shows a heart) and the **robot line-up**, where IRIS scans and boots them both and they high-five. The scene changes every 20 seconds, or you can flick to the next one.
- 🎞️ **My GIF.** It sits next to My photo in Settings. Pick a GIF and the app shows you a round preview using IRIS's own colours before anything is sent.
- 👀 **4 new eye styles, 32 new expressions:**
  - **Retro Pixel:** 8-bit pixel eyes.
  - **Maker Lab:** Debugging, Compiling, Short Circuit, Scope Eyes and more.
  - **Kawaii:** UwU, Sparkly, Pleading, >_< and more.
  - **Synthwave:** sunset eyes, neon grid, cassette, equalizer and more.
- 📞 **Incoming calls.** IRIS shows "Incoming call" with the caller's name and app. This works for phone, WhatsApp and similar calls. It clears when you answer, reject or miss the call, or when you shake IRIS.
- 🎧 **Music.** While anything is playing on your phone (Spotify, YouTube Music...), every expression wears headphones that match your eye style, and IRIS bobs along. The song name and progress bar are never shown. Optional **Dance to the beat** makes it nod in time with the song.
- 📍 **Delhi greeting.** When IRIS's location is Delhi (or New Delhi), the greeting shows the usual "Namaste", then **BHENCHOD** on its own line. IRIS now also greets you again whenever its location changes.

**Time:** about 30 minutes. Do the parts in order.

---

## Part A: Put the new files in your project folder (5 min)

1. **Only if you use cloud updates:** open `cute-eyes\firmware\ESP32S3_Cute_Eyes\Config.h` in Notepad. Copy the line that starts with `#define OTA_MANIFEST_URL` into a new Notepad window and keep it open.
2. Right-click `CuteEyes_Project.zip`, then choose **Extract All** → **Extract**.
   ⚠️ Windows makes a folder *inside* a folder. Keep opening folders until you see **`firmware`, `android_app` and `.github`** together.
3. Open **GitHub Desktop**, then choose **Repository → Show in Explorer**. Your `cute-eyes` folder opens.
4. **Delete** the `firmware` and `android_app` folders inside `cute-eyes`. This matters: 2.3 adds new files, and leftovers from older versions break the build.
5. Go to the inner folder from step 2. Press **Ctrl + A**, then **Ctrl + C**. Go to `cute-eyes` and press **Ctrl + V**. Choose **Replace** if asked.
6. **Only if you did step 1:** open the new `Config.h`, replace its `OTA_MANIFEST_URL` line with the one you copied, and save.

---

## Part B: Flash the firmware over USB (10 min)

1. Connect IRIS to the PC with a USB-C cable.
2. Double-click `cute-eyes\firmware\ESP32S3_Cute_Eyes\ESP32S3_Cute_Eyes.ino`. Arduino IDE opens with **19 tabs** (new ones: Gif, Menu, Music, Relax, RelaxBots, ThemesNew).
3. Check **Tools**. These are the same settings as before:

   | Setting | Value |
   |---|---|
   | Board | ESP32S3 Dev Module |
   | USB CDC On Boot | **Disabled** |
   | Flash Size | 16MB (128Mb) |
   | Partition Scheme | **16M Flash (3MB APP/9.9MB FATFS)** |
   | PSRAM | QSPI PSRAM |
   | Port | the COM port that appears when you plug IRIS in |

4. Click **Upload** (→) and wait for "Done uploading". IRIS restarts and shows the greeting, then the eyes.

> I compiled this exact firmware with the real ESP32 core (3.3.11) before sending it. It uses 49% of the app space, so it fits.
>
> **Wireless instead?** If IRIS already runs 2.2, use **Sketch → Export Compiled Binary**. Copy `ESP32S3_Cute_Eyes.ino.bin` to the phone, then go to **Developer → 📦 Firmware → Choose .bin file**.

---

## Part C: Update the app (10 min)

1. In **GitHub Desktop**, type `IRIS 2.3` in **Summary**, click **Commit to main**, then click **Push origin**.
2. In your browser, open your repo → **Actions → Build Android app**. Wait for the ✅ green tick (about 5–8 minutes).
   ❌ Red cross? Click it → **build** → open the red step, and send me the last 30–40 lines. I couldn't build the app here (Google's servers are blocked from my workspace), so this is its first real compile.
3. On the phone, open `https://github.com/YOUR_USERNAME/cute-eyes/releases` and download **IRIS.apk**.
4. Install it the same way as last time: turn Play Protect off, install and choose **Update**, then turn Play Protect back on.
5. Open IRIS. **Settings → Software** should show firmware **v2.3.0**.

---

## Part D: Try the new things

### 🎛️ The menu
1. Press **BOOT** once. If the screen was off, this press only wakes it, so press again.
2. **Flick** IRIS: a quick tilt-and-back to the right moves right, to the left moves left. A small sharp flick works better than a slow tilt.
3. **Press BOOT once** to open the highlighted item.
4. **Press BOOT twice quickly** to go back one step. Doing it again on the main menu closes it. The menu also closes by itself after 30 seconds with nothing pressed.

**Moving the wrong way, or not moving at all?** It depends on how the board sits in your enclosure. In the app, go to **Settings → IRIS's menu → Flick direction** and try *Reversed*, then *Other axis*, then *Other axis, reversed*. You can watch **Developer → Sensors → Menu tilt** while flicking. The number should jump clearly positive one way and negative the other.

Shake-to-change is paused while the menu is open, so flicking doesn't also change the expression.

### ⏱️ Focus timer
Menu → **Focus timer** → flick to choose 15 / 30 / 60 / 120 → press.
- **Press once:** pause or resume.
- **Press twice:** stop.
- **120 minutes** runs as 60 minutes, a 5-minute break, then 60 minutes. The phone gives you a notification at the break, when you go back to focus, and at the end.

### 🕰️ Clocks
- **App:** Settings → Clock style has the 6 new styles. **My GIF** needs a GIF on IRIS first.
- **On IRIS:** Menu → **Clock** → flick through the styles. Press to keep the one you're looking at as the idle clock.

### 🎞️ My GIF
Settings → **My photo** card → **Choose GIF**.
1. The app converts it on your phone and shows a **round preview**. This is exactly what IRIS will show, including the reduced colours.
2. Tap **Send to IRIS**. Small GIFs take around 10–30 seconds; big ones a minute or more. Keep the phone near IRIS.
3. Use it as the **My GIF** clock style, as the always-on display (**Show → My GIF**), or open it from the menu.

Long GIFs are trimmed: IRIS keeps up to 150 frames, about 10 seconds. The middle of the GIF is used, like the photo.

### 📞 Calls
Calls show up automatically, as long as **notification access** is on (the same switch as normal notifications). The call screen goes away when the call is answered, rejected or missed, after 60 seconds, or when you shake IRIS.

### 🎧 Music
Play anything on the phone and IRIS wears headphones. Each eye style has its own pair: pixel cans for Retro, orange ear defenders for Maker, cat ears for Kawaii, neon for Synthwave, and so on. Without the beat option IRIS grooves at a steady pace.

**Dance to the beat** is under Settings → **Music**. Android only allows apps to hear the music's rhythm if they have the **microphone** permission, so the app asks for it. Nothing is recorded or sent anywhere; the app only measures how loud the bass is. Some phones block this anyway. On those IRIS keeps the steady groove.

### 📍 Delhi
In Settings → **Location**, type `New Delhi` and tap **Save location**. Within a few seconds IRIS shows the greeting with the extra line. With location on automatic, it appears whenever IRIS is detected in Delhi.

### 👀 New eye styles
Go to the **Eyes** tab, where four new styles sit under the old ones. Each style's expressions show up in the list as usual.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| Upload fails: "Failed to connect to ESP32" | Hold **BOOT**, tap **RESET**, release BOOT, then click Upload again. |
| Arduino says the sketch is too big | The Partition Scheme isn't "16M Flash (3MB APP/9.9MB FATFS)". Fix it in Tools and upload again. |
| BOOT does nothing | The first press only wakes a dark screen. Press again. |
| Flicks move the wrong way or don't register | Try the four **Flick direction** options, and flick sharply rather than tilting slowly. |
| "Update IRIS to 2.3 to use GIFs" | The firmware is still 2.2. Do Part B. |
| "Couldn't read that GIF" | The file may be very large or not really a GIF. Try a shorter or smaller one. |
| No headphones while music plays | Notification access must be on for IRIS (app Settings → **Allow notification access**). Close and reopen the music app once. |
| IRIS doesn't nod in time | The phone blocks the audio rhythm. Nothing to fix; the steady groove is the fallback. |
| No call screen | Notification access must be on. Some dialers don't mark their notifications as calls; tell me which phone and dialer you use. |
| App build fails ("Redeclaration" / "Unresolved") | Old files were left over. Redo Part A (delete both folders first), then commit and push again. Otherwise send me the log. |
