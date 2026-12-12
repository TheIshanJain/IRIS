# IRIS 2.2: update guide

**What's new in 2.2**
- 🔋 **No more deep sleep.** IRIS stays an active assistant: it's always connected and notifications always arrive.
- 🪫 **Battery saver below 20%.** IRIS warns you on the phone and on its screen. It then dims the screen, turns the screen off after 30 seconds, switches Wi-Fi off and pauses the always-on display. It switches back by itself once IRIS is charging.
- 📶 **Wi-Fi on/off switch** (Wi-Fi tab, and Settings → Power & battery). With Wi-Fi off, your phone sends IRIS the time and weather over Bluetooth, which saves battery.
- 💡 **Stricter screen wake.** After the screen timeout, the screen only comes back for a shake, a notification, a control used in the app, the BOOT button or a battery alert. Wi-Fi reconnecting, the phone reconnecting and update checks no longer wake it.
- 🐞 **Fixes:**
  - Hard shakes now count properly.
  - A firmware or photo upload that gets cut off no longer leaves IRIS stuck on the progress ring.
  - The Words clock dots now add up (10:13 reads "TEN PAST TEN" plus 3 dots).
  - Uploads from the app are about 3–4× faster.
  - If cloud updates aren't set up, IRIS no longer shows an "Error" face after every start.

**Time:** about 30 minutes. Do the parts in order.

---

## Part A: Put the new files in your project folder (5 min)

1. **Before anything else, if you use cloud updates:** open `cute-eyes\firmware\ESP32S3_Cute_Eyes\Config.h` in Notepad. Copy the line that starts with `#define OTA_MANIFEST_URL` into a new Notepad window and keep it open. If you don't use cloud updates, skip this step.
2. Right-click `CuteEyes_Project.zip` → **Extract All** → **Extract**.
   ⚠️ Windows makes a folder *inside* a folder. Open the extracted folder until you see **`firmware`, `android_app` and `.github`** together. That inner folder is the one you copy from in step 5.
3. Open **GitHub Desktop**, then **Repository → Show in Explorer**. Your `cute-eyes` folder opens.
4. **Delete** the folders `firmware` and `android_app` in `cute-eyes`. They're replaced completely, so no old files are left behind.
5. Go to the inner folder from step 2 (the one showing `firmware`, `android_app`, `.github`). Press **Ctrl + A**, then **Ctrl + C**. Go to `cute-eyes` and press **Ctrl + V**. Choose **Replace** if asked.
6. **Only if you did step 1:** open the new `Config.h`, replace its `OTA_MANIFEST_URL` line with the one you copied, and save.

---

## Part B: Flash the firmware over USB (10 min)

This time we use the USB cable. It works whatever version IRIS has now (2.0 or 2.1) and it's the most reliable way.

1. Connect IRIS to the PC with a USB-C cable.
2. Double-click `cute-eyes\firmware\ESP32S3_Cute_Eyes\ESP32S3_Cute_Eyes.ino`. Arduino IDE opens with **13 tabs**.
3. Check **Tools**:

   | Setting | Value |
   |---|---|
   | Board | ESP32S3 Dev Module |
   | USB CDC On Boot | **Disabled** |
   | Flash Size | 16MB (128Mb) |
   | Partition Scheme | **16M Flash (3MB APP/9.9MB FATFS)** |
   | PSRAM | QSPI PSRAM |
   | Port | the COM port that appears when you plug IRIS in |

4. Click **Upload** (→). Wait for "Done uploading". IRIS restarts.
   - **Coming from 2.0:** the first start takes 10–30 seconds longer, while IRIS prepares its photo storage once. The screen may be dark or show coloured noise during this. **Don't unplug it.**
5. You'll see the greeting, then the eyes.

> **Wireless instead?** If IRIS already runs 2.1 and the app connects, you can use **Sketch → Export Compiled Binary**. Copy `ESP32S3_Cute_Eyes.ino.bin` (not `merged`, `bootloader` or `partitions`) to the phone, then use **Developer (admin / cuteeyes) → 📦 Firmware → Choose .bin file**.
> - It takes about 5–10 minutes with the old app.
> - Keep the phone's screen on, and keep the phone next to IRIS.
> - If it stops half-way, unplug IRIS for a moment before trying again.

---

## Part C: Update the app (10 min)

1. In **GitHub Desktop**, type `IRIS 2.2` in **Summary**, click **Commit to main**, then **Push origin**.
2. In your browser, open your repo → **Actions → Build Android app**. Wait for the ✅ green tick (about 5–8 minutes).
   ❌ Red cross? Click it → **build** → open the red step, and send me the last 30–40 lines.
3. On the phone, open `https://github.com/YOUR_USERNAME/cute-eyes/releases` and download **IRIS.apk**.
4. **Turn Play Protect off for a minute:**
   1. Play Store → profile picture → **Play Protect** → **⚙️**.
   2. Turn off **Scan apps with Play Protect**.
   3. Install **IRIS.apk** and choose **Update**.
   4. Turn **Scan apps with Play Protect** back on.
5. Open IRIS. It reconnects by itself, with no code needed. **Settings → Software** should show firmware **v2.2.0**.

---

## Part D: Try the new things

### 📶 Wi-Fi off
1. Open the **Wi-Fi** tab and switch **IRIS Wi-Fi** off. The big icon changes to 📴 and says "IRIS's Wi-Fi is off".
2. Within a minute, the **Home** tab still shows the time and weather. Your phone looked them up and sent them to IRIS.
3. Switch it on again whenever you like. IRIS reconnects to your saved network.

While Wi-Fi is off:
- Cloud updates and Wi-Fi scanning don't work.
- Saved networks stay saved.
- The weather refreshes every 15 minutes while the phone is connected.

### 🪫 Battery saver
- Look at **Settings → Power & battery**. It explains what happens below 20%.
- When it triggers, you get a phone notification "IRIS battery low" and IRIS shows its Low Battery face. The Home battery chip then says "· saver".
- Plug IRIS in. About half a minute after it starts charging, the saver switches off by itself.
- The battery reading needs a battery connected. On USB power alone, the saver never turns on.

### 💡 Screen wake
1. Leave IRIS alone until the screen goes off (your **Screen off after** setting).
2. It comes back for a **shake**, a **notification**, anything you **tap in the app** (like Next), the **BOOT button**, or a **battery alert**.
3. It should *not* come back when Wi-Fi reconnects or the phone reconnects.

### 👋 Shake
- Shake IRIS 2–3 times quickly. If it doesn't react, open **Developer → 📳 Sensors & battery**:
  - **|a|** should be about 1.00 g while it lies still.
  - **Jolts counted** should go up with each shake movement.
- You can also change **Settings → Shake → Sensitivity**.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| Upload fails: "Failed to connect to ESP32" | Hold **BOOT**, tap **RESET**, release BOOT, then click Upload again. |
| Arduino says the sketch is too big | The Partition Scheme isn't "16M Flash (3MB APP/9.9MB FATFS)". Fix it in Tools and upload again. |
| Photo: "IRIS can't take a photo right now" | Same partition setting. A **USB** upload with the right setting fixes it; a Bluetooth upload can't change it. |
| Time or weather missing with Wi-Fi off | The phone needs internet, and IRIS must be connected to the app. Wait a minute, or switch tabs and back. |
| No "battery low" notification on the phone | Allow notifications for IRIS (Android settings → Apps → IRIS → Notifications). |
| App build fails ("Redeclaration") | Old files were left over. Redo Part A (delete both folders first), then commit and push again. |
