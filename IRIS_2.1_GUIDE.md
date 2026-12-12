# IRIS 2.1: wireless update guide (no USB cable needed)

**What's new in 2.1**
- 👋 **Shake fixed:** new sensor setup, faster reading, and the gyroscope also counts. There's a live shake test in Developer → Sensors.
- ✨ **Boot greeting is message-only:** no eyes, just your greeting fading in.
- 🌙 **Always-on display (AOD):** one expression, auto-change, clock, or your photo. Comes with a battery warning.
- 🕰️ **5 new clock styles:** Analog, Orbit, Words, Eye Clock and My photo (plus Classic).
- 🖼️ **My photo:** put your own picture on IRIS.
- 😴 **Deep sleep:** after a few hours with no activity, IRIS sleeps; you can wake it from the app.
- 👋 **Greeting moved to Settings.**

**Order matters:**
- **Part A** updates **IRIS** over Bluetooth, using the app you already have.
- **Part B** updates the **app**.

**Time:** about 25 minutes.

---

## Part A: Update IRIS wirelessly (15 min)

### A1. Put the new files in your project folder
1. Unzip `CuteEyes_Project.zip`.
2. Open **GitHub Desktop**, then **Repository → Show in Explorer**. Your `cute-eyes` folder opens.
3. **Delete** the folders `firmware` and `android_app` in `cute-eyes`. They're replaced completely; this stops old files hanging around.
4. Open the unzipped `CuteEyes_Project` folder, press **Ctrl + A**, then **Ctrl + C**. Go to `cute-eyes` and press **Ctrl + V**. Choose **Replace** if asked.
5. **Only if you use cloud updates:** open `cute-eyes\firmware\ESP32S3_Cute_Eyes\Config.h` in Notepad, put your GitHub link back in `OTA_MANIFEST_URL`, and save.

### A2. Make the firmware file in Arduino IDE
1. Open `cute-eyes\firmware\ESP32S3_Cute_Eyes\ESP32S3_Cute_Eyes.ino` (double-click it).
   It should show **13 tabs**, including the new `Photo.h`.
2. Check **Tools** (the same as always):

   | Setting | Value |
   |---|---|
   | Board | ESP32S3 Dev Module |
   | Partition Scheme | **16M Flash (3MB APP/9.9MB FATFS)** |
   | PSRAM | QSPI PSRAM |
   | Flash Size | 16MB |

   ⚠️ The partition scheme must be exactly this. The photo feature stores your picture in the "FATFS" part.
3. Click **Sketch → Export Compiled Binary**. Wait for "Done compiling".
4. Click **Sketch → Show Sketch Folder**. A folder opens. Go into `build`, then the folder inside it (named like `esp32.esp32.esp32s3`).
5. Find the file **`ESP32S3_Cute_Eyes.ino.bin`**. ⚠️ Use **this one**, not `...merged.bin`, `...bootloader.bin` or `...partitions.bin`.

### A3. Copy the file to your phone
Pick **one** way:
- **USB cable (easiest):** connect the phone to the PC. On the phone, choose **File transfer** in the USB notification. On the PC, open the phone in File Explorer, then **Internal storage → Download**, and copy `ESP32S3_Cute_Eyes.ino.bin` there.
- **Google Drive:** upload the file from the PC at drive.google.com, then on the phone open Drive, tap **⋮** next to the file, and choose **Download**.

### A4. Send it to IRIS from the app
1. Put the phone **next to IRIS** (within 1 metre) and keep the IRIS app open on screen.
2. In the app, open **🛠️ Developer** and log in with **admin / cuteeyes**.
3. In the dropdown at the top, choose **📦 Firmware**.
4. Tap **📦 Choose .bin file**, go to **Downloads**, and pick `ESP32S3_Cute_Eyes.ino.bin`.
5. The upload starts by itself. You'll see a progress bar in the app, and a progress ring on IRIS.
   It takes **about 1–3 minutes**. **Don't close the app or move the phone away.**
6. When it's done, the app says **"Installed! Restarting..."**. IRIS restarts.
   - **The first start of 2.1 can take 10–20 seconds longer than usual.** IRIS prepares its photo storage once. That's normal.
   - Then you'll see the new **message-only greeting**. 🎉
7. The app reconnects by itself. Check **Developer → 📋 Device details**: the firmware should be **v2.1.0**.

**If something goes wrong:**
- If the upload stops or fails, IRIS keeps running the old version. Just try A4 again.
- "That isn't an ESP32 firmware file": you picked the wrong `.bin` (see A2 step 5).

---

## Part B: Update the app (10 min)

1. In **GitHub Desktop**, type `IRIS 2.1` in **Summary**, click **Commit to main**, then **Push origin**.
2. In your browser, go to your repo, then **Actions → Build Android app**, and wait for the ✅ green tick (about 5–8 minutes).
   ❌ Red cross? Click it, click **build**, open the red step, and send me the last 30–40 lines.
3. On the phone, open `https://github.com/YOUR_USERNAME/cute-eyes/releases` and download **IRIS.apk**.
4. **Turn Play Protect off for a minute**, like last time:
   1. Open **Play Store**, tap your profile picture, then **Play Protect**, then **⚙️**.
   2. Turn off **Scan apps with Play Protect**.
   3. Install **IRIS.apk**. Choose **Update**.
   4. Turn **Scan apps with Play Protect** back on.
5. Open IRIS. It reconnects by itself, with no code needed.

---

## Part C: Try the new features

### 👋 Shake
1. Shake IRIS 2–3 times quickly, as if shaking a little bell. The expression changes.
2. If it doesn't, open **Developer → 📳 Sensors & battery**:
   - **|a|** should be about **1.00 g** when IRIS lies still.
   - **Jolts counted** should go up with every shake movement.
   - **Data format** shows which format IRIS detected.
3. Too hard or too easy to trigger? Change **Settings → Shake → Sensitivity**.
4. If it still won't work, send me a screenshot of the Sensors panel while you shake.

### 🕰️ Clock styles: Settings → Display → Clock style
Tap a style. It appears when IRIS is left alone, after the **Clock appears after** time.
- **Analog:** a watch face with sweeping hands
- **Orbit:** hour planets plus a seconds comet
- **Words:** "IT'S QUARTER PAST TEN"
- **Eye Clock:** the left eye looks at the hour, the right eye at the minute
- **My photo:** your picture with a time badge

### 🖼️ My photo: Settings → Display → My photo
Tap **🖼️ Choose photo** and pick a picture. The centre of it is used. It takes about 10 seconds; IRIS shows "New photo" with a progress ring.
Then pick **My photo** as a clock style, or in the always-on display.

### 🌙 Always-on display: Settings → Display → Always-on display
- Turn it on, then choose what to **Show**: **One expression** (pick any), **Auto-change** (choose how often), **Clock**, or **My photo**.
- It appears after the **Clock appears after** time. **Dim while always-on** saves a little battery.
- ⚠️ **It uses much more battery.** The screen never switches off, and deep sleep is paused while it's on.

### 😴 Deep sleep: Settings → Power & sleep
- **Deep sleep after:** 1, 3 (default), 6 or 12 hours, or Never.
  These count as activity: notifications, shakes, app actions, and new Bluetooth or Wi-Fi connections. The app quietly checking status in the background does **not** count.
- **Test it now:** tap **😴 Sleep now**. IRIS shows "Going to sleep..." with the Sleepy face, then the screen goes dark.
- The app shows a **"😴 IRIS is asleep"** banner and a **☀️ Wake IRIS** button (also in **Settings → Power & sleep**).
- Tap **Wake IRIS**. Within about **20–30 seconds** IRIS wakes up, shows the greeting, and the app reconnects.
- You can also wake it with the **BOOT button**.

> **Why does waking take up to 30 seconds?** In deep sleep the ESP32's Bluetooth radio is completely off, so no phone can reach it. IRIS wakes for about 2.5 seconds every 20 seconds and listens for your phone. The app keeps trying until it catches one of those moments. This uses only a small fraction of the normal battery.

> **No notifications arrive while IRIS sleeps.** That's the point of saving power. Wake it, or set **Deep sleep after** to **Never**.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| Firmware upload fails at the start | Log in to Developer again (the login resets on reconnect), keep the phone close, and try again. |
| "Photo transfer failed" | Keep the phone close and try again. If it keeps failing, check the partition scheme (A2 step 2), then re-upload the firmware. |
| Photo looks sideways | Rotate it in your gallery app first, then choose it again. |
| IRIS doesn't wake from the app | Keep the phone within a few metres and tap Wake IRIS again, or press IRIS's BOOT button. |
| Screen backlight glows faintly while asleep | Tell me. The backlight pin is held off during sleep, but board revisions differ. |
| App build fails ("Redeclaration") | Old files were left over. Redo A1 (delete both folders first), then commit and push again. |
