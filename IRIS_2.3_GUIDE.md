# IRIS 2.3: update guide

**What's new in 2.3**
- 🎛️ **BOOT menu.** Press BOOT once and a menu appears: **Focus timer**, **Clock**, **Relax mode**, and **My GIF / My photo** (if you've added one). Flick IRIS right or left to move, press BOOT once to choose, press BOOT twice quickly to go back or close.
- ⏱️ **Focus timer.** Choose 15, 30, 60 or 120 minutes. Long sessions take a 5-minute break after every 60 minutes. Your phone tells you when a break starts, when it ends and when you're done.
- 🕰️ **6 new clock styles** (choose in the app): LED Segments, Binary, Rings, Oscilloscope, Retro Pixel, My GIF. You can also browse them on IRIS through the menu.
- 🛠️ **Relax mode.** A mini IRIS soldering, probing signals on a scope, routing a PCB, building a humanoid, running a pick-and-place arm and flashing firmware. Plus your two robots: the **humanoid warming up** (marching, waving, flexing), the **service robot saying hi** (glides in, waves, shows a heart) and the **robot line-up**, where IRIS scans and boots them both and they high-five. The scene changes every 20 seconds, or you can flick to the next one.
- 🎞️ **My GIF.** In **Settings → Personalize → Photo & GIF**. Pick a GIF **or a video** (the app turns the first 8 seconds into an animation), and you see a round preview in IRIS's own colours before anything is sent.
- 👀 **4 new eye styles, 32 new expressions:**
  - **Retro Pixel:** 8-bit pixel eyes.
  - **Maker Lab:** Debugging, Compiling, Short Circuit, Scope Eyes and more.
  - **Kawaii:** UwU, Sparkly, Pleading, >_< and more.
  - **Synthwave:** sunset eyes, neon grid, cassette, equalizer and more.
- 📞 **Incoming calls.** IRIS shows "Incoming call" with the caller's name and app. This works for phone, WhatsApp and similar calls. It clears when you answer, reject or miss the call, or when you shake IRIS.
- 🎧 **Music.** While anything is playing on your phone (Spotify, YouTube Music...), every expression wears headphones that match your eye style, and IRIS bobs along. The song name and progress bar are never shown. Optional **Dance to the beat** makes it nod in time with the song.
- 📍 **Delhi greeting.** When IRIS's location is Delhi (or New Delhi), the greeting shows the usual "Namaste", then **BHENCHOD** on its own line. IRIS now also greets you again whenever its location changes.
- ⏻ **Power with the BOOT button.** Hold BOOT about 2 seconds for **Restart / Power off / Factory reset**. When IRIS is off, hold BOOT again to switch it on. The same three are in the app.
- 🔋 **Battery ring.** A glowing ring round the edge of the screen shows the battery. The longer the ring, the fuller the battery; it goes teal → green → yellow → orange → red as it empties. It pulses when low, a light runs round it while charging, and it breathes gently when full.
- 🖨️ **Bambu monitor.** Up to 10 Bambu Lab printers on IRIS: the printer's name in big letters, the job's picture, a progress ring, time left with the finish time, and the printer's state. Flick to change printer, press for details. IRIS pops up when a print is done or fails, and your phone gets a notification.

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
2. Double-click `cute-eyes\firmware\ESP32S3_Cute_Eyes\ESP32S3_Cute_Eyes.ino`. Arduino IDE opens with **22 tabs** (new ones: Bambu, BatteryRing, Gif, Menu, Music, Power, Relax, RelaxBots, ThemesNew).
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
> **Wireless instead?** If IRIS already runs 2.2, use **Sketch → Export Compiled Binary**. Copy `ESP32S3_Cute_Eyes.ino.bin` to the phone, then go to **Settings → About → developer** (the faint word at the very bottom) **→ 📦 Firmware → Choose .bin file**.

---

## Part C: Update the app (10 min)

1. In **GitHub Desktop**, type `IRIS 2.3` in **Summary**, click **Commit to main**, then click **Push origin**.
2. In your browser, open your repo → **Actions → Build Android app**. Wait for the ✅ green tick (about 5–8 minutes).
   ❌ Red cross? Click it → **build** → open the red step, and send me the last 30–40 lines. I couldn't build the app here (Google's servers are blocked from my workspace), so this is its first real compile.
3. On the phone, open `https://github.com/YOUR_USERNAME/cute-eyes/releases` and download **IRIS.apk**.
4. Install it the same way as last time: turn Play Protect off, install and choose **Update**, then turn Play Protect back on.
5. Open IRIS. **Settings → About** should show firmware **v2.3.0**.

---

## Part D: Try the new things

### 🎛️ The menu
1. Press **BOOT** once. If the screen was off, this press only wakes it, so press again.
2. **Flick** IRIS: a quick tilt-and-back to the right moves right, to the left moves left. A small sharp flick works better than a slow tilt.
3. **Press BOOT once** to open the highlighted item.
4. **Press BOOT twice quickly** to go back one step. Doing it again on the main menu closes it. The menu also closes by itself after 30 seconds with nothing pressed.

**Moving the wrong way, or not moving at all?** It depends on how the board sits in your enclosure. In the app, go to **Settings → Motion & menu → Flick direction** and try *Reversed*, then *Other axis*, then *Other axis, reversed*. You can watch **Developer → Sensors → Menu tilt** while flicking (see *The app's new layout* below for how to open the developer area). The number should jump clearly positive one way and negative the other.

Shake-to-change is paused while the menu is open, so flicking doesn't also change the expression.

### ⏱️ Focus timer
Menu → **Focus timer** → flick to choose 15 / 30 / 60 / 120 → press.
- **Press once:** pause or resume.
- **Press twice:** stop.
- **120 minutes** runs as 60 minutes, a 5-minute break, then 60 minutes. The phone gives you a notification at the break, when you go back to focus, and at the end.

### 🕰️ Clocks
- **App:** Settings → Personalize → Clock styles has the 6 new styles. **My GIF** needs a GIF on IRIS first.
- **On IRIS:** Menu → **Clock** → flick through the styles. Press to keep the one you're looking at as the idle clock.

### 🎞️ My GIF
**Settings → Personalize → Photo & GIF → GIF or video**.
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
In **Settings → Personalize → Greeting & location**, type `New Delhi` and tap **Save location**. Within a few seconds IRIS shows the greeting with the extra line. With location on automatic, it appears whenever IRIS is detected in Delhi.

### 👀 New eye styles
Go to the **Eyes** tab, where four new styles sit under the old ones. Each style's expressions show up in the list as usual.

---

### ⏻ Switching IRIS off and on
- **Hold BOOT for about 2 seconds** to open the power menu. Flick to choose **Restart**, **Power off** or **Factory reset**, then press once. Press twice to cancel.
- **Factory reset** asks you to press once more first. It erases settings, saved Wi-Fi, location, pairing, photo and GIF; the firmware stays. Afterwards, pair it again with the code on its screen.
- **To switch IRIS on:** hold BOOT for about 2 seconds. A quick tap does nothing, so a bump in your bag won't wake it.
- **"Off" is a very deep sleep, not a cut-off.** The board has no way to disconnect its own battery, so a tiny current still flows: expect weeks on standby, not months. For a true zero-drain off you'd need a small hardware switch or soft-latch circuit.
- The same three buttons are in the app: **Settings → Screen & battery**.
- ⚠️ Holding BOOT **while plugging in USB or pressing RESET** still puts the chip into upload mode, as always. Normal use (waking it, Restart) never does.

### 🔋 Battery ring
Choose **Always**, **When the screen wakes** or **Off** in **Settings → Screen & battery → Battery ring**. It hides itself on call, notification, pairing and upload screens. A few screens moved their own rings slightly inwards to make room: the Classic clock's seconds ring, the Rings clock and the focus timer.

### 🖨️ Bambu monitor
1. On each printer, note down:
   - its **IP address** and **access code** (printer screen: **Settings → WLAN**),
   - its **serial number** (printer screen: **Settings → Device**).
2. In the app, go to **Settings → Bambu monitor → Add a printer**. Give it the name you want to see on IRIS, then fill in the IP, serial number and access code. You can add up to 10.
3. Within a few seconds each printer's line shows what it's doing. **Offline** tells you why: wrong IP, wrong access code, or the phone isn't on the same Wi-Fi.
4. On IRIS, go to **BOOT menu → Bambu monitor**:
   - **flick** to change printer,
   - **press once** for details (layer, nozzle and bed temperature, speed),
   - **press twice** to leave.
5. When a print finishes or fails, IRIS pops up even outside the menu, and the phone shows a notification. Shake or press to close the pop-up.

Good to know:
- **Read-only.** The app only ever *reads* the printer's status; it can't start, stop or change anything. On current Bambu firmware that works without changing any printer settings.
- **The job's picture** is taken from the print file on the printer. Newer Bambu firmware may only allow that with **LAN Only mode + Developer Mode** switched on (printer: **Settings → WLAN**). Without it you'll see an animated printer in place of the picture; everything else still works.
- **Same Wi-Fi.** The phone must be on the printers' Wi-Fi and within Bluetooth range of IRIS. Away from home, the printers show as Offline.
- The icon on the Bambu monitor is IRIS's own little printer drawing, not Bambu Lab's logo.

## The app's new layout

The app now has three tabs: **Home**, **Eyes** and **Settings**. Settings is a short list; each item opens its own page:

| Section | What's inside |
|---|---|
| **Personalize** | App theme · Greeting & location · Photo & GIF (or a video) · Eye expressions · Clock styles · Always-on |
| **Wi-Fi** | IRIS's networks, with a picture of the connection, plus the IRIS Wi-Fi on/off switch |
| **Notifications & calls** | What pops up on IRIS, test notification, test call |
| **Bambu monitor** | Your printers |
| **Screen & battery** | Brightness, sleep timers, battery ring, battery saver, Restart / Power off / Reset |
| **Motion & menu** | Shake settings, flick direction |
| **Music** | Headphones and "Dance to the beat" |
| **Learn to use IRIS** | A guided tour around a 3D IRIS that you can spin with your finger |
| **About** | Versions, updates, permissions, Disconnect / Forget, and the developer area |

### ⬆️ Updates (Settings → About)
- **Check for updates** looks at your GitHub repo's Releases:
  - the **app**: from the *Build Android app* workflow;
  - **IRIS's firmware**: from the *Publish firmware update* workflow (bump `FW_VERSION` in Config.h, then run that workflow).
- **Update IRIS** downloads the firmware on the phone, checks it isn't damaged and sends it over Bluetooth, so IRIS doesn't need Wi-Fi.
- **Update the app** downloads the new APK and opens Android's installer. Android always asks you to confirm; the first time it also asks you to allow IRIS to install apps.
- **Update automatically** (on by default): every 6 hours the app checks. New IRIS firmware is sent by itself when IRIS is connected and has at least 40% battery or is charging. A new app version gives you a notification; installing it takes one tap.
- Your GitHub repository must be **public** for this to work; a private repo shows "not published yet, or the repo is private".

### 🛡️ Permissions (Settings → About → Permissions)
Everything the app can ask for, each with what it's for and an **Allow** button: Bluetooth, notifications, notification access, running in the background, and (optional) microphone and installing updates.

### 🔒 The developer area
It's the faint word **developer** at the very bottom of **Settings → About**. To get in you need:
1. **Your phone's screen lock** (fingerprint, face or PIN), every visit.
2. **IRIS's developer login** (checked by IRIS; change it in Config.h, `DEV_USER` / `DEV_PASS`).

It protects itself:
- **Wrong logins:** after 3 wrong tries it locks for 1 minute, after 5 for 5 minutes, after 7 for 30 minutes.
- **Auto-lock:** it locks after a few idle minutes (you choose), when you leave it, or when the app goes to the background.
- **Privacy:** screenshots and screen recording are blocked inside.
- **Record:** every unlock, lock and risky action is listed under **Security**.

Inside:
- **Overview:** a self-test (green / yellow / red) and live graphs: memory, chip temperature, battery voltage, Wi-Fi signal, motion.
- **Device**, **Sensors**, **Expressions**, **Firmware** and **Logs** (logs can now be shared).
- **Link:** Bluetooth statistics, a live traffic monitor of every message to and from IRIS, and a command console for sending any JSON command.
- **Report:** one text with everything useful for troubleshooting, ready to share. It leaves out passwords and access codes.
- **Security:** the auto-lock time and the activity record.

## Troubleshooting

| Problem | Fix |
|---|---|
| Upload fails: "Failed to connect to ESP32" | Hold **BOOT**, tap **RESET**, release BOOT, then click Upload again. |
| Arduino says the sketch is too big | The Partition Scheme isn't "16M Flash (3MB APP/9.9MB FATFS)". Fix it in Tools and upload again. |
| BOOT does nothing | The first press only wakes a dark screen. Press again. |
| Flicks move the wrong way or don't register | Try the four **Flick direction** options, and flick sharply rather than tilting slowly. |
| "Update IRIS to 2.3 to use GIFs" | The firmware is still 2.2. Do Part B. |
| "Couldn't read that GIF" | The file may be very large or not really a GIF. Try a shorter or smaller one. |
| No headphones while music plays | Notification access must be on for IRIS (**Settings → About → Permissions**). Close and reopen the music app once. |
| IRIS doesn't nod in time | The phone blocks the audio rhythm. Nothing to fix; the steady groove is the fallback. |
| No call screen | Notification access must be on. Some dialers don't mark their notifications as calls; tell me which phone and dialer you use. |
| A printer stays "Offline" | Check its IP (Settings → WLAN on the printer); it can change after a router restart, so give the printer a fixed IP in your router. Make sure the phone is on the same Wi-Fi. |
| "the printer refused the access code" | The code changes when you switch LAN Only mode on or off. Copy it again from the printer's screen. |
| No job picture, only the little printer | Switch on LAN Only + Developer Mode on the printer, or just live without the picture. |
| Holding BOOT doesn't switch IRIS on | The battery may be flat: plug in USB, wait a minute, then hold BOOT again. Or press RESET. |
| "Check for updates" says not published / private | Make the GitHub repo public, run **Build Android app** once (it now also publishes `app-version.json`), and **Publish firmware update** for IRIS. |
| App build fails ("Redeclaration" / "Unresolved") | Old files were left over. Redo Part A (delete both folders first), then commit and push again. Otherwise send me the log. |
