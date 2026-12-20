/*
 * IRIS - Waveshare ESP32-S3-LCD-1.28 (non-touch, GC9A01 240x240 round)
 * Named after Iris, the rainbow messenger of the Greek gods.
 *
 * Everything is controlled from the IRIS Android app over Bluetooth:
 *   - Eye expressions in 4 selectable themes (one at a time); a 5th "status" theme
 *     shows device states: connecting, charging, battery full/low, errors, notifications
 *   - Phone notifications with the real app logo, sender and first line
 *   - Shake to change expression (QMI8658), clock face when idle, screen timeout
 *   - Wi-Fi (up to 5 networks), location, weather and 24 h clock (NTP).
 *     Wi-Fi can be switched off to save battery: the app then sends time + weather.
 *   - Battery saver below 20%: dimmer screen, short timeout, Wi-Fi and always-on off
 *   - 2.3: BOOT-button menu (focus timer, clock, relax mode, GIF), flick left/right to move,
 *     4 more eye themes, 5 more clock styles, your own GIF, headphones + vibing while music
 *     plays, incoming-call screen
 *   - Boot greeting in the local language + your name
 *   - Battery level on GPIO1
 *   - Cloud OTA (GitHub) + developer firmware upload over Bluetooth
 *
 * Libraries (Arduino Library Manager):
 *   - "GFX Library for Arduino" by moononournation
 *   - "ArduinoJson" by Benoit Blanchon (v7)
 *   - CloudOTA: copy firmware/libraries/CloudOTA into Documents/Arduino/libraries
 *
 * Tools menu:
 *   Board:            ESP32S3 Dev Module
 *   USB CDC On Boot:  Disabled
 *   Flash Size:       16MB (128Mb)
 *   Partition Scheme: 16M Flash (3MB APP/9.9MB FATFS)   <-- needed for OTA
 *   PSRAM:            QSPI PSRAM
 */

#include <Arduino_GFX_Library.h>
#include <ArduinoJson.h>
#include <WiFi.h>
#include <CloudOTA.h>
#include <Update.h>
#include <Preferences.h>
#include <esp_system.h>
#include <driver/gpio.h>
#include <sys/time.h>
#include <vector>
#include <algorithm>

#include "Config.h"

// ---------- Pins: ESP32-S3-LCD-1.28 (non-touch) ----------
#define LCD_DC    8
#define LCD_CS    9
#define LCD_SCK   10
#define LCD_MOSI  11
#define LCD_RST   12
#define LCD_BL    40
#define BOOT_BTN  0

// ---------- Display + off-screen canvas ----------
Arduino_DataBus *bus   = new Arduino_ESP32SPI(LCD_DC, LCD_CS, LCD_SCK, LCD_MOSI, GFX_NOT_DEFINED);
Arduino_GFX     *panel = new Arduino_GC9A01(bus, LCD_RST, 0, true);
Arduino_Canvas  *gfx   = new Arduino_Canvas(240, 240, panel);

#include "Eyes.h"          // expressions - unchanged
#include "Themes.h"        // expression themes (uses Eyes.h, adds 45 more)
#include "DebugLog.h"      // Log.printf(): Serial + app log
#include "WifiManager.h"
#include "BleSetup.h"
#include "Imu.h"
#include "Battery.h"
#include "Weather.h"       // location, weather, time zone, greetings

// ---------- Extra colours ----------
const uint16_t C_GREEN    = MK_RGB(60, 230, 120);
const uint16_t C_AMBER    = MK_RGB(255, 180, 40);
const uint16_t C_BLUE     = MK_RGB(60, 140, 255);
const uint16_t C_DIM      = MK_RGB(40, 44, 56);
const uint16_t C_TOAST_BG = MK_RGB(20, 40, 55);
const uint16_t C_TRACK    = MK_RGB(25, 30, 40);

WifiManager    wifi;
BleSetup       ble;
CloudOTA       ota;
Imu            imu;
Battery        batt;   // battery monitor (battery() is the status-face icon in Themes.h)
WeatherService weather;
String         deviceName;
bool           otaConfigured = false;   // a real OTA_MANIFEST_URL is set in Config.h

// =====================================================================
//                        SETTINGS (saved in flash)
// =====================================================================

struct Settings {
  int  brightness  = 200;    // 10..255
  bool labels      = true;   // expression name at the bottom
  bool autoCycle   = true;
  bool shake       = true;   // shake to change expression
  int  sens        = 5;      // 1 (hard shake) .. 10 (light shake)
  bool shakeRandom = false;  // false = next expression, true = random
  String name;               // user's name for the boot greeting
  int  screenTimeout = 300;  // seconds without activity -> screen off (0 = never)
  int  clockAfter    = 60;   // seconds without activity -> clock face (0 = never)
  int  eyeTheme      = THEME_DEFAULT;   // the one selected eye theme
  bool notifyOn      = true; // show phone notifications
  int  notifySecs    = 8;    // how long each notification stays on screen
  int  clockStyle    = 0;    // see ClockStyle in Faces.h (Classic ... My GIF)
  int  navDir        = 0;    // menu flick direction: 0 X, 1 X reversed, 2 Y, 3 Y reversed
  bool aodOn         = false;// always-on display
  int  aodMode       = 0;    // 0 one expression, 1 auto-change, 2 clock, 3 my photo, 4 my GIF
  String aodExpr     = "Happy";
  int  aodEvery      = 30;   // seconds between changes (auto-change mode)
  bool aodDim        = true; // dim the screen while showing the always-on display
  bool wifiOn        = true; // IRIS's own Wi-Fi (off = the phone sends time + weather)
  int  battRing      = 1;    // battery ring round the edge: 0 off, 1 always, 2 for a few seconds on wake
} settings;

void loadSettings() {
  Preferences p;
  p.begin("settings", true);
  settings.brightness    = p.getInt("bright", settings.brightness);
  settings.labels        = p.getBool("labels", settings.labels);
  settings.autoCycle     = p.getBool("auto", settings.autoCycle);
  settings.shake         = p.getBool("shake", settings.shake);
  settings.sens          = p.getInt("sens", settings.sens);
  settings.shakeRandom   = p.getBool("shakeRnd", settings.shakeRandom);
  settings.name          = p.getString("name", "");
  settings.screenTimeout = p.getInt("tout", settings.screenTimeout);
  settings.clockAfter    = p.getInt("clockAfter", settings.clockAfter);
  settings.notifyOn      = p.getBool("notifyOn", settings.notifyOn);
  settings.notifySecs    = p.getInt("notifySecs", settings.notifySecs);
  if (p.isKey("eyeTheme")) {
    settings.eyeTheme = p.getInt("eyeTheme", THEME_DEFAULT);
  } else if (p.isKey("themes")) {               // older firmware stored several themes: keep the first
    int m = p.getInt("themes", THEME_DEFAULT_MASK);
    for (int t = 0; t < TH_COUNT; t++)
      if ((m & (1 << t)) && THEME_SELECTABLE(t)) { settings.eyeTheme = t; break; }
  }
  if (!THEME_SELECTABLE(settings.eyeTheme)) settings.eyeTheme = THEME_DEFAULT;
  settings.clockStyle = constrain(p.getInt("clkStyle", settings.clockStyle), 0, NUM_CLOCK_STYLES - 1);
  settings.navDir     = constrain(p.getInt("navDir", settings.navDir), 0, 3);
  settings.aodOn      = p.getBool("aodOn", settings.aodOn);
  settings.aodMode    = constrain(p.getInt("aodMode", settings.aodMode), 0, 4);
  settings.aodExpr    = p.getString("aodExpr", settings.aodExpr);
  settings.aodEvery   = p.getInt("aodEvery", settings.aodEvery);
  settings.aodDim     = p.getBool("aodDim", settings.aodDim);
  settings.wifiOn     = p.getBool("wifiOn", settings.wifiOn);
  settings.battRing   = constrain(p.getInt("battRing", settings.battRing), 0, 2);
  p.end();
}

void saveSettings() {
  Preferences p;
  p.begin("settings", false);
  p.putInt("bright", settings.brightness);
  p.putBool("labels", settings.labels);
  p.putBool("auto", settings.autoCycle);
  p.putBool("shake", settings.shake);
  p.putInt("sens", settings.sens);
  p.putBool("shakeRnd", settings.shakeRandom);
  p.putString("name", settings.name);
  p.putInt("tout", settings.screenTimeout);
  p.putInt("clockAfter", settings.clockAfter);
  p.putInt("eyeTheme", settings.eyeTheme);
  p.putBool("notifyOn", settings.notifyOn);
  p.putInt("notifySecs", settings.notifySecs);
  p.putInt("clkStyle", settings.clockStyle);
  p.putInt("navDir", settings.navDir);
  p.putBool("aodOn", settings.aodOn);
  p.putInt("aodMode", settings.aodMode);
  p.putString("aodExpr", settings.aodExpr);
  p.putInt("aodEvery", settings.aodEvery);
  p.putBool("aodDim", settings.aodDim);
  p.putBool("wifiOn", settings.wifiOn);
  p.putInt("battRing", settings.battRing);
  p.end();
}

// =====================================================================
//                 ACTIVITY: clock face + screen timeout
// =====================================================================

uint32_t lastActivity = 0;
bool     screenOff    = false;
uint32_t screenOnAt   = 0;                    // when the screen last came on (battery ring fades in)

// ---------- battery saver (below SAVER_ON_PCT on battery, see Config.h) ----------
bool batterySaver = false;
bool wifiStarted  = false;                    // set once wifi.begin() has run

int effBrightness() {
  return batterySaver ? max(10, settings.brightness * SAVER_BRIGHTNESS_PCT / 100) : settings.brightness;
}
int effTimeout() {                            // seconds, 0 = never
  int t = settings.screenTimeout;
  if (batterySaver && (t == 0 || t > SAVER_TIMEOUT_S)) t = SAVER_TIMEOUT_S;
  return t;
}
bool aodActive()  { return settings.aodOn && !batterySaver; }
bool wifiWanted() { return settings.wifiOn && !batterySaver; }

bool aodDimmed = false;                       // backlight dimmed for the always-on display
int  aodDimLevel()    { return max(10, effBrightness() * 30 / 100); }
int  backlightLevel() { return aodDimmed ? aodDimLevel() : effBrightness(); }

// Only these turn the screen back on after the timeout: a shake, a notification,
// controls used in the app, the BOOT button and battery alerts.
// (Wi-Fi connecting, the phone reconnecting, update checks etc. never wake it.)
void markActivity() {
  lastActivity = millis();
  if (screenOff) {
    screenOff = false;
    screenOnAt = lastActivity;
    analogWrite(LCD_BL, backlightLevel());
    Log.println("[Screen] On");
  }
}

Face currentFace() {
  uint32_t idle = millis() - lastActivity;
  if (aodActive()) {                           // always-on display: never turns off
    uint32_t after = (uint32_t)(settings.clockAfter > 0 ? settings.clockAfter : 30) * 1000UL;
    return idle >= after ? Face::Aod : Face::Eyes;
  }
  int tout = effTimeout();
  if (tout > 0 && idle >= (uint32_t)tout * 1000UL) return Face::Off;
  // clock only once the time is known - without Wi-Fi the eyes just keep going
  if (settings.clockAfter > 0 && idle >= (uint32_t)settings.clockAfter * 1000UL && timeValid()) return Face::Clock;
  return Face::Eyes;
}

void applySettings() {
  if (!screenOff) analogWrite(LCD_BL, backlightLevel());
  if (wifiStarted) wifi.setEnabled(wifiWanted());
  autoCycle       = settings.autoCycle;     // Eyes.h global
  imu.enabled     = true;                   // always detect shakes (they also wake the screen);
                                            // settings.shake decides if they change the expression
  imu.sensitivity = settings.sens;
  imu.navDir      = settings.navDir;
  eyesEngine.setTheme(settings.eyeTheme);
}

// Latest Wi-Fi scan results
struct ScanEntry {
  String ssid;
  int    rssi;
  bool   secure;
};
std::vector<ScanEntry> scanCache;

// =====================================================================
//                         SCREEN OVERLAYS
// =====================================================================

String   toastText;
uint32_t toastUntil = 0;

void toast(const String &msg, uint32_t ms = 2500) {
  toastText  = msg;
  toastUntil = millis() + ms;
  Log.println("[info] " + msg);
}

void printCentered(const String &s, int y, uint8_t size, uint16_t col) {
  int16_t x1, y1;
  uint16_t w, h;
  gfx->setTextSize(size);
  gfx->getTextBounds(s.c_str(), 0, 0, &x1, &y1, &w, &h);
  gfx->setTextColor(col);
  gfx->setCursor(MID_X - w / 2, y);
  gfx->print(s);
}

void drawToast() {
  String t = toastText.length() > 24 ? toastText.substring(0, 23) + "." : toastText;
  gfx->fillRoundRect(36, 194, 168, 22, 11, C_TOAST_BG);
  printCentered(t, 201, 1, C_WHITE);
}

// Two little dots at the top: Wi-Fi (left) and Bluetooth (right)
void drawStatusDots() {
  uint16_t w = C_DIM;
  switch (wifi.link()) {
    case WifiManager::Link::Connected:  w = C_GREEN; break;
    case WifiManager::Link::Connecting: w = (millis() / 400) % 2 ? C_AMBER : C_DIM; break;
    default: break;
  }
  gfx->fillCircle(110, 20, 4, w);
  gfx->fillCircle(130, 20, 4, ble.isAuthed() ? C_BLUE : C_DIM);
}

void drawPinScreen() {
  gfx->fillScreen(C_BLACK);
  gfx->drawCircle(MID_X, 120, 112, C_HALO);
  gfx->drawCircle(MID_X, 120, 110, C_CYAN);
  printCentered("Pairing code", 62, 2, C_CYAN);
  printCentered(ble.pin(), 102, 4, C_WHITE);
  printCentered("Enter it in the app", 150, 1, C_LABEL);
  printCentered(deviceName, 170, 1, C_LABEL);
}

void drawOtaProgress(int pct) {
  markActivity();                             // make sure the screen is on
  gfx->fillScreen(C_BLACK);
  gfx->fillArc(MID_X, 120, 110, 98, 0, 360, C_TRACK);
  if (pct > 0) gfx->fillArc(MID_X, 120, 110, 98, 270, 270 + pct * 3.6f, C_CYAN);
  printCentered("Updating", 70, 2, C_CYAN);
  printCentered(String(pct) + "%", 106, 3, C_WHITE);
  printCentered("Don't unplug me", 150, 1, C_LABEL);
  gfx->flush();

  // tell the app every 10 %
  static int lastSent = -1;
  if (ble.isAuthed() && (pct / 10 != lastSent / 10 || pct == 100)) {
    lastSent = pct;
    JsonDocument d;
    d["type"] = "ota_progress";
    d["pct"]  = pct;
    ble.send(d);
  }
}

// ---------- status faces (Interaction & Status theme) ----------
const char *statusName = nullptr;
uint32_t    statusStart = 0, statusUntil = 0;

// wake = false: only shown if the screen is already on (it never turns the screen on)
void showStatus(const char *name, uint32_t ms, bool wake = true) {
  if (!wake && screenOff) return;
  statusName  = name;
  statusStart = millis();
  statusUntil = statusStart + ms;
  if (wake) markActivity();
}

bool statusActive() { return statusName && (int32_t)(millis() - statusUntil) < 0; }

// Draw one frame of a status face right now (for blocking moments like OTA checks)
void flashStatus(const char *name) {
  if (screenOff) return;
  eyesEngine.drawNamed(name, millis() % 2000);
  gfx->flush();
}

// =====================================================================
//         GREETING + WI-FI BANNER + CLOCK + NOTIFICATION FACES
// =====================================================================

#include "Photo.h"         // the user's own photo (clock style / always-on)
#include "Gif.h"           // the user's own animated GIF
#include "Faces.h"
#include "Relax.h"         // relax mode: IRIS doing electronics
#include "Music.h"         // headphones + vibing while music plays
#include "Bambu.h"         // Bambu monitor: the user's 3D printers (data from the phone)
#include "Power.h"         // hold BOOT: restart / power off / factory reset
#include "BatteryRing.h"   // battery level as a glowing ring round the edge
#include "Menu.h"          // BOOT-button menu: focus timer, clock, relax, Bambu, gallery
#include "Notify.h"

NotifyCenter notifications;

// Greeting
uint32_t greetStart = 0, greetUntil = 0;
bool     greetPending = false;           // waiting for the first location
uint32_t greetDeadline = 0;
String   greetWord, greetSub;

// ---------- incoming call ----------
String   callFrom, callApp;
uint32_t callStart = 0, callUntil = 0;

void drawCall(uint32_t now) {
  uint32_t t = now - callStart;
  for (int i = 0; i < 3; i++) {                       // ringing waves
    int r = 30 + (int)((t / 12 + i * 30) % 90);
    gfx->drawCircle(MID_X, 92, r, scaled(60, 230, 120, 1.0f - (r - 30) / 90.0f));
  }
  float wig = ((t / 90) % 6 < 3) ? sinf(t * 0.08f) * 0.35f : 0;   // the handset wiggles while it rings
  gfx->fillCircle(MID_X, 92, 30, C_GREEN);
  float a = -0.8f + wig;                              // a simple handset: two ends and a handle
  float ux = cosf(a), uy = sinf(a);
  thickLine(MID_X - ux * 14, 92 - uy * 14, MID_X + ux * 14, 92 + uy * 14, 8, C_WHITE);
  gfx->fillCircle(MID_X - ux * 16 + uy * 4, 92 - uy * 16 - ux * 4, 7, C_WHITE);
  gfx->fillCircle(MID_X + ux * 16 + uy * 4, 92 + uy * 16 - ux * 4, 7, C_WHITE);
  printCentered("Incoming call", 140, 2, C_GREEN);
  String who = callFrom.length() ? callFrom : String("Unknown");
  printCentered(who, 166, fitSize(who, 3, 190), C_WHITE);
  if (callApp.length()) printCentered(callApp, 198, 1, C_LABEL);
}

String currentGreetingWord() {
  WeatherData w = weather.snapshot();
  if (!w.haveLocation) return "Hello";
  String word = localGreeting(w.countryCode, w.region);
  String place = w.region + " " + w.city;
  place.toLowerCase();
  if (w.countryCode == "IN" && place.indexOf("delhi") >= 0) word += "\nBHENCHOD";   // Delhi special (own line)
  return word;
}

void startGreeting() {
  greetWord  = currentGreetingWord();
  greetSub   = timeOfDayLine();
  greetStart = millis();
  greetUntil = greetStart + 4000;
  markActivity();
  Log.printf("[Greet] %s %s\n", greetWord.c_str(), settings.name.c_str());
}

// Wi-Fi connected banner, then a happy expression from the selected theme
uint32_t bannerStart = 0, bannerUntil = 0;
bool     pendingCheer = false;
String   bannerSsid, bannerIp;

void startWifiBanner() {
  if (screenOff) return;                      // Wi-Fi connecting never wakes the screen
  uint32_t now = millis();
  bannerStart  = (int32_t)(greetUntil - now) > 0 ? greetUntil : now;   // after the greeting
  bannerUntil  = bannerStart + 2800;
  bannerSsid   = WiFi.SSID();
  bannerIp     = WiFi.localIP().toString();
  pendingCheer = true;
}

void cheerUp() {
  eyesEngine.set(eyesEngine.pleasant());
}

// Internet time (NTP). Started only once Wi-Fi is up: starting it while the network
// stack doesn't exist yet (IRIS booted with Wi-Fi off) can crash the ESP32 core.
void startTimeSync() {
  static bool started = false;
  if (started) return;
  started = true;
  configTzTime(tzFromOffset(weather.snapshot().utcOffset).c_str(),
               "pool.ntp.org", "time.google.com", "time.cloudflare.com");
  Log.println("[Time] Internet time sync started");
}

void applyTimezone(long offset) {
  String tz = tzFromOffset(offset);
  setenv("TZ", tz.c_str(), 1);
  tzset();
  Log.printf("[Time] Time zone %s\n", tz.c_str());
}

// =====================================================================
//                FIRMWARE UPLOAD OVER BLUETOOTH (developer)
// =====================================================================

volatile bool   fwActive = false;
volatile bool   fwFailed = false;
volatile size_t fwGot = 0;
size_t          fwSize = 0;
uint32_t        rebootAt = 0;

// Runs in the Bluetooth task for every chunk the app writes
void onFirmwareChunk(const uint8_t *data, size_t len) {
  if (photo.active()) {                       // the user's photo
    photo.chunk(data, len);
    return;
  }
  if (anim.active()) {                        // the user's GIF
    anim.chunk(data, len);
    return;
  }
  if (bambu.imgActive()) {                    // a 3D print's preview picture
    bambu.imgChunk(data, len);
    return;
  }
  if (!fwActive || fwFailed) return;
  if (Update.write((uint8_t *)data, len) != len) {
    fwFailed = true;
    return;
  }
  fwGot += len;
}

void scheduleReboot(uint32_t ms) {
  rebootAt = millis() + ms;
  showStatus("Goodbye", ms + 500, false);
}

// =====================================================================
//                       MESSAGES TO THE APP
// =====================================================================

const char *wifiStateName() {
  switch (wifi.link()) {
    case WifiManager::Link::Connected:  return "connected";
    case WifiManager::Link::Connecting: return "connecting";
    case WifiManager::Link::NoNetworks: return "no_networks";
    case WifiManager::Link::Off:        return "off";
    default:                            return "disconnected";
  }
}

const char *screenName() {
  if (screenOff) return "off";
  Face f = currentFace();
  return f == Face::Clock ? "clock" : f == Face::Aod ? "aod" : "eyes";
}

void sendStatus() {
  if (!ble.isAuthed()) return;
  bool up = wifi.link() == WifiManager::Link::Connected;
  JsonDocument d;
  d["type"]      = "status";
  d["name"]      = deviceName;
  d["fw"]        = FW_VERSION;
  d["wifi"]      = wifiStateName();
  d["ssid"]      = wifi.currentSsid();
  d["ip"]        = up ? WiFi.localIP().toString() : "";
  d["rssi"]      = up ? WiFi.RSSI() : 0;
  d["saved"]     = wifi.count();
  d["ota"]       = CloudOTA::stateName(ota.state());
  d["latest"]    = ota.latestVersion();
  d["bat"]       = batt.percent();
  d["batV"]      = batt.volts();
  d["batState"]  = batt.stateName();
  d["expr"]      = eyesEngine.name(eyesEngine.current);
  d["exprTheme"] = eyesEngine.theme(eyesEngine.current);
  d["screen"]    = screenName();
  d["saver"]     = batterySaver;
  d["wifiOn"]    = settings.wifiOn;
  ble.send(d);
}

void sendList() {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"] = "list";
  JsonArray a = d["networks"].to<JsonArray>();
  for (int i = 0; i < wifi.count(); i++) a.add(wifi.net(i).ssid);
  ble.send(d);
}

void sendSettings() {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"]          = "settings";
  d["brightness"]    = settings.brightness;
  d["labels"]        = settings.labels;
  d["auto"]          = autoCycle;
  d["shake"]         = settings.shake;
  d["sens"]          = settings.sens;
  d["shakeRandom"]   = settings.shakeRandom;
  d["name"]          = settings.name;
  d["screenTimeout"] = settings.screenTimeout;
  d["clockAfter"]    = settings.clockAfter;
  d["eyeTheme"]      = settings.eyeTheme;
  d["notifyOn"]      = settings.notifyOn;
  d["notifySecs"]    = settings.notifySecs;
  d["city"]          = weather.manualCity();
  d["clockStyle"]    = settings.clockStyle;
  d["aodOn"]         = settings.aodOn;
  d["aodMode"]       = settings.aodMode;
  d["aodExpr"]       = settings.aodExpr;
  d["aodEvery"]      = settings.aodEvery;
  d["aodDim"]        = settings.aodDim;
  d["wifiOn"]        = settings.wifiOn;
  d["hasPhoto"]      = photo.has();
  d["hasGif"]        = anim.has();
  d["navDir"]        = settings.navDir;
  d["battRing"]      = settings.battRing;
  ble.send(d);
}

// Selectable eye themes with their expressions (the status theme is not included)
void sendThemes() {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"] = "themes";
  JsonArray arr = d["themes"].to<JsonArray>();
  for (int t = 0; t < TH_COUNT; t++) {
    if (!THEME_SELECTABLE(t)) continue;
    JsonObject o = arr.add<JsonObject>();
    o["id"]   = t;
    o["name"] = THEME_NAMES[t];
    o["desc"] = THEME_DESC[t];
    JsonArray ex = o["expr"].to<JsonArray>();
    for (int i = 0; i < eyesEngine.count(); i++)
      if (eyesEngine.theme(i) == t) ex.add(eyesEngine.name(i));
  }
  ble.send(d);
}

// Time, location, weather and greeting for the app's Home screen
void sendInfo() {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"]  = "info";
  d["valid"] = timeValid();
  if (timeValid()) {
    time_t now = time(nullptr);
    struct tm t;
    localtime_r(&now, &t);
    char b[32];
    strftime(b, sizeof(b), "%H:%M", &t);
    d["time"] = b;
    strftime(b, sizeof(b), "%a, %d %b", &t);
    d["date"] = b;
  }
  WeatherData w = weather.snapshot();
  String loc = w.city;
  if (w.region.length() && w.region != w.city) loc += ", " + w.region;
  d["haveLoc"] = w.haveLocation;
  d["loc"]     = loc;
  d["manual"]  = w.manual;
  String gw = currentGreetingWord();
  gw.replace("\n", " ");
  d["greet"]   = gw;
  d["have"]    = w.haveWeather;
  if (w.haveWeather) {
    d["temp"]    = w.temp;
    d["feels"]   = w.feels;
    d["hum"]     = w.humidity;
    d["wind"]    = w.wind;
    d["tmax"]    = w.tmax;
    d["tmin"]    = w.tmin;
    d["text"]    = weatherText(w.code);
    d["code"]    = w.code;
    d["isDay"]   = w.isDay;
    d["sunrise"] = w.sunrise;
    d["sunset"]  = w.sunset;
  }
  ble.send(d);
}

void sendAck(const char *cmd, bool ok, const String &msg) {
  JsonDocument d;
  d["type"] = "ack";
  d["cmd"]  = cmd;
  d["ok"]   = ok;
  d["msg"]  = msg;
  ble.send(d);
}

void sendError(const String &msg) {
  JsonDocument d;
  d["type"] = "error";
  d["msg"]  = msg;
  ble.send(d);
}

void onScanDone(int n) {
  // sort by signal, drop hidden + duplicate SSIDs, max 20
  std::vector<int> idx;
  for (int i = 0; i < n; i++) idx.push_back(i);
  std::sort(idx.begin(), idx.end(), [](int a, int b) { return WiFi.RSSI(a) > WiFi.RSSI(b); });

  scanCache.clear();
  for (int i : idx) {
    String ssid = WiFi.SSID(i);
    if (!ssid.length()) continue;
    bool dup = false;
    for (auto &e : scanCache) if (e.ssid == ssid) { dup = true; break; }
    if (dup) continue;
    scanCache.push_back({ ssid, (int)WiFi.RSSI(i), WiFi.encryptionType(i) != WIFI_AUTH_OPEN });
    if (scanCache.size() >= 20) break;
  }
  Log.printf("[WiFi] Scan found %d networks\n", (int)scanCache.size());

  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"] = "scan";
  JsonArray arr = d["networks"].to<JsonArray>();
  for (auto &e : scanCache) {
    JsonObject o = arr.add<JsonObject>();
    o["ssid"]   = e.ssid;
    o["rssi"]   = e.rssi;
    o["secure"] = e.secure;
  }
  ble.send(d);
}

// ---------------- developer replies ----------------

const char *resetReason() {
  switch (esp_reset_reason()) {
    case ESP_RST_POWERON:  return "Power on";
    case ESP_RST_SW:       return "Software restart";
    case ESP_RST_PANIC:    return "Crash (panic)";
    case ESP_RST_INT_WDT:
    case ESP_RST_TASK_WDT:
    case ESP_RST_WDT:      return "Watchdog";
    case ESP_RST_BROWNOUT: return "Brownout (low power)";
    case ESP_RST_EXT:      return "Reset button";
    case ESP_RST_DEEPSLEEP:return "Wake from sleep";
    default:               return "Other";
  }
}

void sendDevStatus() {
  bool up = WiFi.status() == WL_CONNECTED;
  JsonDocument d;
  d["type"]     = "dev_status";
  d["name"]     = deviceName;
  d["fw"]       = FW_VERSION;
  d["uptime"]   = millis() / 1000;
  d["heap"]     = ESP.getFreeHeap();
  d["minHeap"]  = ESP.getMinFreeHeap();
  d["psram"]    = ESP.getFreePsram();
  d["temp"]     = temperatureRead();
  d["reset"]    = resetReason();
  d["sdk"]      = String(ESP_ARDUINO_VERSION_MAJOR) + "." + ESP_ARDUINO_VERSION_MINOR + "." +
                  ESP_ARDUINO_VERSION_PATCH + " / " + ESP.getSdkVersion();
  d["mac"]      = WiFi.macAddress();
  d["wifi"]     = wifiStateName();
  d["ssid"]     = wifi.currentSsid();
  d["ip"]       = up ? WiFi.localIP().toString() : "";
  d["rssi"]     = up ? WiFi.RSSI() : 0;
  d["trusted"]  = ble.trustedCount();
  d["imuOk"]    = imu.ok();
  d["ax"]       = imu.ax;
  d["ay"]       = imu.ay;
  d["az"]       = imu.az;
  d["g"]        = imu.magnitude();
  d["shakes"]   = imu.shakeCount;
  d["peaks"]    = imu.peakCount;
  d["lat"]      = imu.lateral();
  d["flicks"]   = imu.flickCount;
  d["gyro"]     = imu.gyroDps();
  d["imuOrder"] = imu.byteOrder();
  d["bat"]      = batt.percent();
  d["batV"]     = batt.volts();
  d["batState"] = batt.stateName();
  d["saver"]    = batterySaver;
  d["expr"]     = eyesEngine.current;
  d["exprName"] = eyesEngine.name(eyesEngine.current);
  d["screen"]   = screenName();
  d["notifs"]   = notifications.total();
  WeatherData w = weather.snapshot();
  long off = w.utcOffset, a = labs(off);
  char tz[16];
  snprintf(tz, sizeof(tz), "UTC%c%02ld:%02ld", off >= 0 ? '+' : '-', a / 3600, (a % 3600) / 60);
  d["tz"] = tz;
  String loc = w.city;
  if (w.region.length()) loc += ", " + w.region;
  if (w.country.length()) loc += ", " + w.country;
  d["loc"]      = loc;
  d["wxErr"]    = w.error;
  d["wxAge"]    = w.haveWeather ? (int)((millis() - w.updatedMs) / 1000) : -1;
  d["otaState"] = CloudOTA::stateName(ota.state());
  d["otaMsg"]   = ota.lastMessage();
  ble.send(d);
}

void sendExpressions() {
  JsonDocument d;
  d["type"] = "expressions";
  JsonArray names = d["names"].to<JsonArray>();
  JsonArray th = d["themes"].to<JsonArray>();
  for (int i = 0; i < eyesEngine.count(); i++) {
    names.add(eyesEngine.name(i));
    th.add(eyesEngine.theme(i));
  }
  JsonArray tn = d["themeNames"].to<JsonArray>();
  for (int t = 0; t < TH_COUNT; t++) tn.add(THEME_NAMES[t]);
  ble.send(d);
}

void sendLog(uint32_t since) {
  JsonDocument d;
  d["type"] = "log";
  JsonArray a = d["lines"].to<JsonArray>();
  int n = 0;
  Log.forEachSince(since, [&](uint32_t seq, uint32_t ms, const char *text) {
    if (n >= 30) return;                       // keep each reply small
    JsonObject o = a.add<JsonObject>();
    o["s"] = seq;
    o["t"] = ms;
    o["m"] = text;
    n++;
  });
  d["last"] = Log.lastSeq();
  ble.send(d);
}

// =====================================================================
//                          BATTERY SAVER
// =====================================================================
// Below SAVER_ON_PCT on battery: tell the phone (it shows a notification), show the
// Low Battery face, then dim the screen, shorten the screen timeout, switch Wi-Fi off
// and pause the always-on display. Off again once IRIS is charging / on USB.

void sendBatterySaver() {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"] = "battery_saver";
  d["on"]   = batterySaver;
  d["pct"]  = batt.percent();
  ble.send(d);
}

void setBatterySaver(bool on) {
  if (on == batterySaver) return;
  batterySaver = on;
  Log.printf("[Battery] Saver %s at %d%%\n", on ? "on" : "off", batt.percent());
  if (on) {
    showStatus("Low Battery", 4000);            // a battery alert: wakes the screen
    toast("Battery saver on", 4000);
  } else {
    toast("Battery saver off", 2500);
  }
  applySettings();                              // brightness, Wi-Fi, always-on
  sendBatterySaver();
  sendStatus();
}

// =====================================================================
//                       COMMANDS FROM THE APP
// =====================================================================

// Apply the fields present in a {"cmd":"set",...} message
void applySetCommand(JsonDocument &in) {
  if (in["brightness"].is<int>())    settings.brightness    = constrain(in["brightness"].as<int>(), 10, 255);
  if (in["labels"].is<bool>())       settings.labels        = in["labels"].as<bool>();
  if (in["auto"].is<bool>())         settings.autoCycle     = in["auto"].as<bool>();
  if (in["shake"].is<bool>())        settings.shake         = in["shake"].as<bool>();
  if (in["sens"].is<int>())          settings.sens          = constrain(in["sens"].as<int>(), 1, 10);
  if (in["shakeRandom"].is<bool>())  settings.shakeRandom   = in["shakeRandom"].as<bool>();
  if (in["screenTimeout"].is<int>()) settings.screenTimeout = constrain(in["screenTimeout"].as<int>(), 0, 3600);
  if (in["clockAfter"].is<int>())    settings.clockAfter    = constrain(in["clockAfter"].as<int>(), 0, 3600);
  if (in["notifyOn"].is<bool>())     settings.notifyOn      = in["notifyOn"].as<bool>();
  if (in["notifySecs"].is<int>())    settings.notifySecs    = constrain(in["notifySecs"].as<int>(), 3, 30);
  if (in["name"].is<const char *>()) {
    String n = in["name"].as<String>();
    n.trim();
    if (n.length() > 16) n = n.substring(0, 16);
    settings.name = n;
  }
  bool themeChanged = false;
  if (in["eyeTheme"].is<int>()) {
    int t = in["eyeTheme"].as<int>();
    if (THEME_SELECTABLE(t) && t != settings.eyeTheme) {
      settings.eyeTheme = t;                   // the newest choice replaces the old one
      themeChanged = true;
    }
  }
  if (in["city"].is<const char *>()) weather.setManualCity(in["city"].as<String>());
  if (in["clockStyle"].is<int>())    settings.clockStyle = constrain(in["clockStyle"].as<int>(), 0, NUM_CLOCK_STYLES - 1);
  if (in["navDir"].is<int>())        settings.navDir     = constrain(in["navDir"].as<int>(), 0, 3);
  if (in["battRing"].is<int>())      settings.battRing   = constrain(in["battRing"].as<int>(), 0, 2);
  if (in["aodOn"].is<bool>())        settings.aodOn      = in["aodOn"].as<bool>();
  if (in["aodMode"].is<int>())       settings.aodMode    = constrain(in["aodMode"].as<int>(), 0, 4);
  if (in["aodExpr"].is<const char *>() && eyesEngine.find(in["aodExpr"].as<const char *>()) >= 0)
    settings.aodExpr = in["aodExpr"].as<String>();
  if (in["aodEvery"].is<int>())      settings.aodEvery   = constrain(in["aodEvery"].as<int>(), 5, 3600);
  if (in["aodDim"].is<bool>())       settings.aodDim     = in["aodDim"].as<bool>();
  if (in["wifiOn"].is<bool>())       settings.wifiOn     = in["wifiOn"].as<bool>();
  applySettings();
  saveSettings();
  if (themeChanged) {
    eyesEngine.set(eyesEngine.firstEnabled());
    Log.printf("[App] Eye theme -> %s\n", THEME_NAMES[settings.eyeTheme]);
  }
}

// Developer-only commands (after dev_login)
void handleDevCommand(const String &cmd, JsonDocument &in) {
  if (cmd == "dev_status") {
    sendDevStatus();
  } else if (cmd == "dev_logout") {
    ble.setDev(false);
    sendAck("dev_logout", true, "Developer locked");
  } else if (cmd == "expressions") {
    sendExpressions();
  } else if (cmd == "expr") {
    int i = in["index"] | -1;
    if (i < 0 || i >= eyesEngine.count()) {
      sendError("No such expression");
      return;
    }
    eyesEngine.set(i);
    sendStatus();
  } else if (cmd == "log") {
    sendLog(in["since"] | 0);
  } else if (cmd == "reboot") {
    sendAck("reboot", true, "Rebooting...");
    scheduleReboot(1200);
  } else if (cmd == "fw_begin") {
    if (photo.active()) photo.abortUpload();
    if (Update.isRunning()) Update.abort();     // an earlier upload that was cut off
    fwActive = false;
    fwSize = in["size"] | 0;
    String md5 = in["md5"] | "";
    fwGot = 0;
    fwFailed = false;
    if (fwSize == 0 || !Update.begin(fwSize, U_FLASH)) {
      sendAck("fw_begin", false, String("Cannot start: ") + Update.errorString());
      return;
    }
    if (md5.length() == 32) Update.setMD5(md5.c_str());
    fwActive = true;
    Log.printf("[FW] Upload started, %u bytes\n", (unsigned)fwSize);
    sendAck("fw_begin", true, "Ready");
  } else if (cmd == "fw_end") {
    bool ok = fwActive && !fwFailed && fwGot == fwSize && Update.end(true);
    String msg = ok ? String("Installed! Restarting...") : String("Failed: ") + Update.errorString();
    if (!ok && fwActive) Update.abort();
    fwActive = false;
    Log.println("[FW] " + msg);
    sendAck("fw_end", ok, msg);
    if (ok) scheduleReboot(1500);
    else showStatus("Error", 2500);
  } else if (cmd == "fw_abort") {
    if (fwActive) Update.abort();
    fwActive = false;
    sendAck("fw_abort", true, "Upload cancelled");
  } else {
    sendError("Unknown developer command '" + cmd + "'");
  }
}

bool isDevCommand(const String &cmd) {
  return cmd.startsWith("dev_") || cmd.startsWith("fw_") || cmd == "expressions" || cmd == "expr" ||
         cmd == "log" || cmd == "reboot";
}

void handleCommand(JsonDocument &in) {
  String cmd = in["cmd"] | "";
  // Read-only questions and background data from the app don't count as activity,
  // so they never turn the screen on; everything else is a control used in the app.
  static const char *const passive[] = { "status", "info", "list", "get_settings", "themes",
                                         "log", "dev_status", "expressions", "has_icon", "auth",
                                         "icon", "time", "wx",
                                         "notify",     // notify wakes the screen itself, only if shown
                                         "music", "beat", "call_end",
                                         "bambu_list", "bambu", "bambu_img_begin", "bambu_img_end",
                                         "bambu_img_clear" };
  bool isPassive = false;
  for (const char *p : passive)
    if (cmd == p) isPassive = true;
  if (!isPassive) markActivity();

  // ---------------- pairing ----------------
  if (cmd == "auth") {
    String token = in["token"] | "";
    String pin   = in["pin"] | "";
    bool ok = false;
    String newToken;
    if (token.length()) {
      ok = ble.checkToken(token);
    } else {
      newToken = ble.checkPin(pin);
      ok = newToken.length() > 0;
    }
    JsonDocument d;
    d["type"] = "auth";
    d["ok"]   = ok;
    if (newToken.length()) d["token"] = newToken;
    d["msg"]  = ok ? String("Connected to ") + deviceName
                   : (token.length() ? String("Pair again with the code") : String("Wrong code"));
    ble.send(d);
    if (ok) {
      showStatus("Listening", 1500, false);   // a phone (re)connecting never wakes the screen
      pendingCheer = false;
      eyesEngine.set(eyesEngine.pleasant());
      sendStatus();
      sendSettings();
      sendList();
      if (batterySaver) sendBatterySaver();     // so a phone that was away still gets the warning
    }
    return;
  }

  if (!ble.isAuthed()) {
    sendError("Pair with the code first");
    return;
  }

  // ---------------- developer ----------------
  if (cmd == "dev_login") {
    String u = in["user"] | "";
    String p = in["pass"] | "";
    bool ok = (u == DEV_USER && p == DEV_PASS);
    ble.setDev(ok);
    Log.println(ok ? "[App] Developer unlocked" : "[App] Developer login failed");
    JsonDocument d;
    d["type"] = "dev_login";
    d["ok"]   = ok;
    d["msg"]  = ok ? "Developer unlocked" : "Wrong username or password";
    ble.send(d);
    return;
  }
  if (isDevCommand(cmd)) {
    if (!ble.isDev()) sendError("Developer login required");
    else handleDevCommand(cmd, in);
    return;
  }

  // ---------------- everyday ----------------
  if (cmd == "status") {
    sendStatus();
  } else if (cmd == "info") {
    sendInfo();
  } else if (cmd == "get_settings") {
    sendSettings();
  } else if (cmd == "themes") {
    sendThemes();
  } else if (cmd == "set") {
    applySetCommand(in);
    sendSettings();
    sendStatus();
  } else if (cmd == "next") {
    eyesEngine.next();
    sendStatus();
  } else if (cmd == "photo_begin") {
    if (fwActive || bambu.imgActive()) return sendAck("photo_begin", false, "Busy with another upload - try again in a moment");
    bool ok = photo.beginUpload(in["size"] | 0);
    sendAck("photo_begin", ok, ok ? String("Ready") : String("IRIS can't take a photo right now"));
  } else if (cmd == "photo_end") {
    bool ok = photo.endUpload();
    sendAck("photo_end", ok, ok ? String("Photo saved on IRIS") : String("Photo transfer failed - try again"));
    if (ok && settings.clockStyle != CLOCK_PHOTO && !settings.aodOn) markActivity();
    sendSettings();
  } else if (cmd == "photo_abort") {
    photo.abortUpload();
    sendAck("photo_abort", true, "Photo cancelled");
  } else if (cmd == "gif_begin") {
    if (fwActive || photo.active() || bambu.imgActive()) return sendAck("gif_begin", false, "Busy with another upload - try again in a moment");
    bool ok = anim.beginUpload(in["size"] | 0);
    sendAck("gif_begin", ok, ok ? String("Ready") : String("IRIS can't take this GIF (too big, or no storage)"));
  } else if (cmd == "gif_end") {
    bool ok = anim.endUpload();
    sendAck("gif_end", ok, ok ? String("GIF saved on IRIS") : String("GIF transfer failed - try again"));
    sendSettings();
  } else if (cmd == "gif_abort") {
    anim.abortUpload();
    sendAck("gif_abort", true, "GIF cancelled");
  } else if (cmd == "gif_delete") {
    anim.remove();
    if (settings.clockStyle == CLOCK_GIF) settings.clockStyle = CLOCK_CLASSIC;
    if (settings.aodMode == 4) settings.aodMode = 0;
    saveSettings();
    sendAck("gif_delete", true, "GIF removed");
    sendSettings();
  } else if (cmd == "restart") {              // power controls from the app
    sendAck("restart", true, "Restarting IRIS...");
    requestPower(PA_RESTART, 400);
  } else if (cmd == "power_off") {
    sendAck("power_off", true, "Switching IRIS off. Hold BOOT to switch it on.");
    requestPower(PA_OFF, 400);
  } else if (cmd == "factory_reset") {
    sendAck("factory_reset", true, "Erasing IRIS...");
    requestPower(PA_RESET, 400);
  } else if (cmd == "bambu_list") {           // Bambu monitor: printer names from the app
    bambu.setList(in);
  } else if (cmd == "bambu") {                // one printer's status
    bambu.update(in);
  } else if (cmd == "bambu_img_begin") {
    if (fwActive || photo.active() || anim.active()) return sendAck("bambu_img_begin", false, "Busy with another upload");
    bool ok = bambu.beginImg(in["i"] | -1, in["size"] | 0);
    sendAck("bambu_img_begin", ok, ok ? "Ready" : "No room for the picture");
  } else if (cmd == "bambu_img_end") {
    bool ok = bambu.endImg();
    sendAck("bambu_img_end", ok, ok ? "Picture saved" : "Picture transfer failed");
  } else if (cmd == "bambu_img_clear") {
    bambu.clearImg(in["i"] | -1);
  } else if (cmd == "bambu_alert") {          // a print finished / failed (wakes the screen)
    bambu.alert(in["i"] | -1, in["kind"] | "done");
  } else if (cmd == "music") {                // music playing on the phone: headphones on
    music.setPlaying(in["on"] | false);
  } else if (cmd == "beat") {                 // one beat heard by the phone
    music.beat();
  } else if (cmd == "call") {                 // incoming call
    callFrom = in["from"] | "";
    callApp  = in["app"] | "";
    callStart = millis();
    callUntil = callStart + 60000;
    markActivity();
    Log.printf("[Call] Incoming: %s (%s)\n", callFrom.c_str(), callApp.c_str());
  } else if (cmd == "call_end") {
    callUntil = 0;
  } else if (cmd == "photo_delete") {
    photo.remove();
    sendAck("photo_delete", true, "Photo removed");
    sendSettings();
  } else if (cmd == "sleep") {                  // from older apps: deep sleep was removed in 2.2
    sendAck("sleep", false, "Deep sleep was removed in IRIS 2.2");
  } else if (cmd == "wake") {
    sendAck("wake", true, "IRIS is already awake");
  } else if (cmd == "time") {                   // the phone's clock (used whenever IRIS isn't on Wi-Fi)
    bool online = wifi.link() == WifiManager::Link::Connected;
    if (in["offset"].is<long>() && !online) weather.setOffsetFromPhone(in["offset"].as<long>());
    uint32_t epoch = in["epoch"] | 0UL;           // seconds since 1970 (fits until 2106)
    if (epoch > 1700000000UL && (!online || !timeValid())) {
      struct timeval tv = { (time_t)epoch, 0 };
      settimeofday(&tv, nullptr);
    }
  } else if (cmd == "wx") {                     // location + weather looked up by the phone
    if (wifi.link() != WifiManager::Link::Connected) weather.setFromPhone(in);
  } else if (cmd == "greet") {
    startGreeting();
    sendAck("greet", true, "Hello!");
  } else if (cmd == "list") {
    sendList();
  } else if (cmd == "scan") {
    if (!wifi.enabled()) sendAck("scan", false, "IRIS's Wi-Fi is switched off");
    wifi.startScan();                           // (sends an empty list when off)
  } else if (cmd == "add") {
    String ssid = in["ssid"] | "";
    String pass = in["pass"] | "";
    if (ssid.length() == 0 || ssid.length() > 32) {
      sendAck("add", false, "Network name must be 1-32 characters");
      return;
    }
    if (pass.length() > 0 && (pass.length() < 8 || pass.length() > 63)) {
      sendAck("add", false, "Password must be 8-63 characters");
      return;
    }
    wifi.add(ssid, pass);
    wifi.connectTo(ssid);
    sendAck("add", true, wifi.enabled() ? "Saved '" + ssid + "', connecting..."
                                        : "Saved '" + ssid + "'. IRIS's Wi-Fi is off, so it will connect when you switch it on");
    sendList();
    toast("Wi-Fi saved");
  } else if (cmd == "delete") {
    String ssid = in["ssid"] | "";
    bool ok = wifi.remove(ssid);
    sendAck("delete", ok, ok ? String("Removed '") + ssid + "'" : String("Network not found"));
    sendList();
    sendStatus();
  } else if (cmd == "connect") {
    String ssid = in["ssid"] | "";
    if (!wifi.enabled()) {
      sendAck("connect", false, "Switch IRIS's Wi-Fi on first");
      return;
    }
    wifi.connectTo(ssid);
    sendAck("connect", true, "Connecting to '" + ssid + "'...");
  } else if (cmd == "ota") {
    if (!otaConfigured) {
      sendAck("ota", false, "Cloud updates aren't set up (OTA_MANIFEST_URL in Config.h)");
    } else if (!wifi.enabled()) {
      sendAck("ota", false, "IRIS's Wi-Fi is switched off");
    } else if (wifi.link() != WifiManager::Link::Connected) {
      sendAck("ota", false, "IRIS is not on Wi-Fi");
    } else {
      ota.requestCheck();
      sendAck("ota", true, "Checking for updates...");
    }
  } else if (cmd == "forget_me") {
    ble.forgetToken(in["token"] | "");
    sendAck("forget_me", true, "This phone was forgotten");

  // ---------------- notifications ----------------
  } else if (cmd == "icon") {
    notifications.iconPart(in["pkg"] | "", in["i"] | 0, in["n"] | 1, in["d"] | "");
  } else if (cmd == "has_icon") {
    JsonDocument d;
    d["type"] = "has_icon";
    d["pkg"]  = in["pkg"] | "";
    d["ok"]   = notifications.hasIcon(in["pkg"] | "");
    ble.send(d);
  } else if (cmd == "notify") {
    if (!settings.notifyOn) return;
    Notification n;
    n.pkg   = in["pkg"] | "";
    n.app   = in["app"] | "";
    n.title = in["title"] | "";
    n.text  = in["text"] | "";
    n.color = in["color"] | 0;
    notifications.push(n);
    markActivity();
  } else {
    sendError("Unknown command '" + cmd + "'");
  }
}

// =====================================================================
//                            SHAKE
// =====================================================================

void onShake() {
  // next / random within the selected theme (never the same one)
  int next = settings.shakeRandom ? eyesEngine.randomOther() : eyesEngine.nextIndex(eyesEngine.current);
  eyesEngine.set(next);
  Log.printf("[IMU] Shake! -> %s\n", eyesEngine.name(eyesEngine.current));
}

// =====================================================================
//                            SETUP / LOOP
// =====================================================================

// =====================================================================
//                      ALWAYS-ON DISPLAY (AOD)
// =====================================================================
void drawAlwaysOn(uint32_t now) {
  static int      cycleIdx = -1;
  static uint32_t cycleAt = 0;
  switch (settings.aodMode) {
    case 1: {                                  // auto-change within the chosen eye style
      if (cycleIdx < 0 || !eyesEngine.enabled(cycleIdx) || now - cycleAt > (uint32_t)settings.aodEvery * 1000UL) {
        cycleIdx = eyesEngine.nextIndex(cycleIdx < 0 ? eyesEngine.current : cycleIdx);
        cycleAt = now;
      }
      eyesEngine.drawAt(cycleIdx, now - cycleAt);
      music.apply(eyesEngine.selectedTheme(), now);
      break;
    }
    case 2: {                                  // clock (in the chosen clock style)
      WeatherData w = weather.snapshot();
      gfx->fillScreen(C_BLACK);
      drawClockFace(w, settings.clockStyle);
      break;
    }
    case 4:                                    // my GIF
      if (anim.has()) {
        anim.draw();
        break;
      }
      // no GIF yet: fall through to the photo
    case 3:                                    // my photo
      if (photo.has()) {
        photo.draw();
        break;
      }
      // no photo yet: fall through to one expression
    default: {                                 // one expression, all the time
      int i = eyesEngine.find(settings.aodExpr.c_str());
      eyesEngine.drawAt(i >= 0 ? i : eyesEngine.current, now);
      music.apply(eyesEngine.selectedTheme(), now);
      break;
    }
  }
}

// Unique name from the chip MAC, e.g. IRIS-3F2A
String makeDeviceName() {
  uint64_t mac = ESP.getEfuseMac();
  char suffix[5];
  snprintf(suffix, sizeof(suffix), "%02X%02X", (uint8_t)(mac >> 32), (uint8_t)(mac >> 40));
  return String(BLE_NAME_PREFIX) + "-" + suffix;
}

void setup() {
  Serial.begin(115200);
  Serial.setTimeout(20);
  pinMode(BOOT_BTN, INPUT_PULLUP);
  // switched off with the power menu? Only a long hold on BOOT switches IRIS back on
  bool switchedOnByHold = checkPowerOnHold();
  if (switchedOnByHold) menu.ignoreButtonUntilRelease();

  // release the backlight pin in case an older firmware (2.1) held it for deep sleep
  pinMode(LCD_BL, OUTPUT);
  digitalWrite(LCD_BL, LOW);
  gpio_hold_dis((gpio_num_t)LCD_BL);
  gpio_deep_sleep_hold_dis();

  if (!gfx->begin(80000000)) Log.println("Canvas init failed (enable PSRAM?)");
  randomSeed(esp_random());
  eyesEngine.begin();              // all expressions
  loadSettings();
  applySettings();                 // backlight on at saved brightness

  deviceName = makeDeviceName();
  Log.printf("\n%s  firmware v%s\n", deviceName.c_str(), FW_VERSION);

  // ---- Wi-Fi ----
  wifi.onScanDone = onScanDone;
  wifi.onStateChange = []() {
    static WifiManager::Link last = WifiManager::Link::NoNetworks;
    WifiManager::Link now = wifi.link();
    if (now != last) {
      if (now == WifiManager::Link::Connected) {
        startTimeSync();
        startWifiBanner();  // Wi-Fi icon + "Wi-Fi connected", then a happy face
      } else if (now == WifiManager::Link::Off) {
        toast("Wi-Fi off", 1500);
      } else if (last == WifiManager::Link::Connected) {
        toast("Wi-Fi lost", 1500);   // brief - the eyes keep running
      }
      last = now;
    }
    sendStatus();
  };
  wifi.begin(deviceName.c_str(), wifiWanted());
  wifiStarted = true;

  // ---- Time zone + location/weather ----
  weather.begin();                                   // loads cached location + time zone
  applyTimezone(weather.snapshot().utcOffset);       // internet time (NTP) starts once Wi-Fi connects

  // ---- Sensors ----
  imu.begin();
  batt.begin();
  photo.begin();
  anim.begin();
  applySettings();

  // ---- Bluetooth ----
  ble.onFirmwareData = onFirmwareChunk;
  ble.begin(deviceName);

  // ---- Cloud OTA (only if a real manifest URL is set in Config.h) ----
  otaConfigured = String(OTA_MANIFEST_URL).indexOf("YOUR_USER") < 0;
  if (!otaConfigured) Log.println("[OTA] Cloud updates not set up (OTA_MANIFEST_URL)");
  ota.begin(FW_VERSION, OTA_MANIFEST_URL);
  ota.setDeviceType(OTA_DEVICE_TYPE);
  ota.setCheckInterval(OTA_CHECK_INTERVAL_MS);
#ifdef OTA_ROOT_CA
  ota.setRootCA(OTA_ROOT_CA);
#else
  ota.setInsecure();
#endif
  ota.onProgress(drawOtaProgress);
  ota.onStateChange([](CloudOTA::State s, const String &msg) {
    if (s == CloudOTA::State::Checking) flashStatus("Processing");
    else toast(msg, 3500);
    if (s == CloudOTA::State::Failed) showStatus("Error", 2000, false);   // never wakes the screen
    if (s == CloudOTA::State::Success) flashStatus("Goodbye");
    sendStatus();
  });

  eyesEngine.set(eyesEngine.firstEnabled());
  autoCycle = settings.autoCycle;
  markActivity();
  screenOnAt = millis();

  // ---- Boot greeting ----
  if (weather.snapshot().haveLocation) {
    startGreeting();                                 // location known from last time
  } else {
    greetPending  = true;                            // first boot: wait for the location
    greetDeadline = millis() + 10000;
  }
}

void loop() {
  eyesEngine.handleInput();   // Serial expression picker (the BOOT button is the menu now)
  wifi.loop();
  ble.loop();
  static bool wasConnected = false;
  if (ble.isConnected() != wasConnected) {
    wasConnected = ble.isConnected();
    if (!wasConnected) {                        // phone gone: cancel any half-finished upload
      if (fwActive) {
        fwActive = false;
        Update.abort();
        Log.println("[FW] Upload cancelled (phone disconnected)");
        showStatus("Error", 2000, false);
      }
      if (photo.active()) {
        photo.abortUpload();
        Log.println("[Photo] Upload cancelled (phone disconnected)");
      }
      if (anim.active()) {
        anim.abortUpload();
        Log.println("[GIF] Upload cancelled (phone disconnected)");
      }
      music.setPlaying(false);
      callUntil = 0;
      bambu.abortImg();
    }
  }

  JsonDocument cmd;
  while (ble.poll(cmd)) handleCommand(cmd);

  uint32_t now = millis();

  // ---- BOOT button + flicks: the menu (focus timer, clock, relax, gallery) ----
  menu.poll(now);
  if (menu.active() && !batterySaver && !screenOff) lastActivity = now;   // menu screens stay on

  // ---- restart / power off / factory reset (power menu or app) ----
  if (powerPending != PA_NONE && (int32_t)(now - powerAt) >= 0) runPowerAction(powerPending);

  // ---- reboot requested (firmware upload / developer) ----
  if (rebootAt && (int32_t)(now - rebootAt) >= 0) {
    delay(100);
    ESP.restart();
  }

  // ---- time zone / time sync / pending greeting / cheer ----
  long offset;
  if (weather.takeOffsetChange(offset)) applyTimezone(offset);
  static bool timeLogged = false;
  if (!timeLogged && timeValid()) {
    timeLogged = true;
    time_t t = time(nullptr);
    struct tm tmv;
    localtime_r(&t, &tmv);
    char b[32];
    strftime(b, sizeof(b), "%Y-%m-%d %H:%M:%S", &tmv);
    Log.printf("[Time] Synced: %s\n", b);
  }
  // greet as soon as the location is known; don't wait if there is no Wi-Fi to wait for
  if (greetPending && (weather.takeFirstLocation() || (int32_t)(now - greetDeadline) >= 0 ||
                       wifi.link() == WifiManager::Link::NoNetworks || wifi.link() == WifiManager::Link::Off)) {
    greetPending = false;
    startGreeting();
  }
  // location switched (e.g. a new city typed in the app): greet again in the new place's style
  {
    static String   lastPlace;
    static uint32_t lastPlaceCheck = 0;
    if (!greetPending && now - lastPlaceCheck > 2000) {
      lastPlaceCheck = now;
      WeatherData w = weather.snapshot();
      if (w.haveLocation) {
        String place = w.countryCode + "|" + w.city;
        place.toLowerCase();
        if (lastPlace.length() && place != lastPlace) startGreeting();
        lastPlace = place;
      }
    }
  }
  if (pendingCheer && (int32_t)(now - bannerUntil) >= 0) {
    pendingCheer = false;
    cheerUp();
  }

  // ---- status faces from device events ----
  static uint32_t lastConnectingFace = 0;
  if (wifi.takeAttemptStarted() && (lastConnectingFace == 0 || now - lastConnectingFace > 60000) &&
      currentFace() == Face::Eyes && !screenOff) {
    lastConnectingFace = now;
    statusName  = "Connecting";              // brief and quiet: doesn't wake the screen
    statusStart = now;
    statusUntil = now + 1500;
  }
  if (batt.update()) {
    if (batt.state() == Battery::State::Charging) showStatus("Charging", 3000);
    else if (batt.state() == Battery::State::Full) showStatus("Battery Full", 3000);
  }
  // battery saver: on below SAVER_ON_PCT while on battery (after a minute of readings),
  // off once IRIS has been charging / on USB for 30 s
  static uint32_t notOnBatterySince = 0;
  bool onBattery = batt.state() == Battery::State::Discharging;
  if (onBattery) notOnBatterySince = 0;
  else if (notOnBatterySince == 0) notOnBatterySince = now ? now : 1;
  if (!batterySaver && onBattery && now > 60000 && batt.percent() < SAVER_ON_PCT) setBatterySaver(true);
  else if (batterySaver && !onBattery && now - notOnBatterySince > 30000) setBatterySaver(false);
  // keep the app's battery/status display fresh
  static uint32_t lastStatusPush = 0;
  if (ble.isAuthed() && now - lastStatusPush > 30000) {
    lastStatusPush = now;
    sendStatus();
  }

  bool pinScreen = ble.showPin();
  if (pinScreen) markActivity();
  if (fwActive || photo.active() || anim.active()) markActivity();
  bool calling  = (int32_t)(now - callUntil) < 0;
  bool printPop = bambu.alertActive(now);       // "Print done!" / "Print failed"
  bool greeting = (int32_t)(now - greetUntil) < 0;
  bool banner   = (int32_t)(now - bannerStart) >= 0 && (int32_t)(now - bannerUntil) < 0;
  notifications.setDurationHint(settings.notifySecs * 1000UL);
  bool notif    = notifications.update(settings.notifySecs * 1000UL);
  bool status   = statusActive();
  Face face     = currentFace();

  // ---- shake: dismiss a notification, change expression, or just wake ----
  if (imu.update()) {
    bool overlay = pinScreen || greeting || banner || status;
    if (calling) callUntil = 0;                  // shake hides the call screen
    else if (printPop) bambu.dismissAlert();
    else if (notif) notifications.dismiss();
    else if (face == Face::Eyes && !overlay && settings.shake) onShake();
    else if (face != Face::Eyes) Log.println("[IMU] Shake -> wake");
    markActivity();
    face = Face::Eyes;
  }

  // ---- dim the backlight while the always-on display shows ----
  bool wantDim = face == Face::Aod && settings.aodDim && !greeting && !banner && !pinScreen && !notif && !status && !calling && !printPop;
  if (wantDim != aodDimmed && !screenOff) {
    aodDimmed = wantDim;
    analogWrite(LCD_BL, backlightLevel());
  }

  // ---- screen off after the timeout ----
  if (face == Face::Off && !greeting && !banner && !pinScreen && !notif && !fwActive && !calling && !printPop) {
    if (!screenOff) {
      screenOff = true;
      analogWrite(LCD_BL, 0);
      Log.println("[Screen] Off (timeout) - shake to wake");
    }
    if (otaConfigured) ota.loop();
    delay(20);
    return;
  }

  if (fwActive) {
    drawOtaProgress(fwSize ? (int)((uint64_t)fwGot * 100 / fwSize) : 0);   // flushes itself
    delay(30);
    return;
  } else if (photo.active() || anim.active()) {
    int pct = photo.active() ? photo.percent() : anim.percent();
    gfx->fillScreen(C_BLACK);
    gfx->fillArc(MID_X, 120, 110, 98, 0, 360, C_TRACK);
    if (pct > 0) gfx->fillArc(MID_X, 120, 110, 98, 270, 270 + pct * 3.6f, C_PINK);
    printCentered(photo.active() ? "New photo" : "New GIF", 84, 2, C_PINK);
    printCentered(String(pct) + "%", 112, 3, C_WHITE);
  } else if (pinScreen) {
    drawPinScreen();
  } else if (calling) {
    gfx->fillScreen(C_BLACK);
    drawCall(now);
  } else if (printPop) {
    gfx->fillScreen(C_BLACK);
    bambu.drawAlert(now);
  } else if (notif) {
    if (notifications.inAttention()) eyesEngine.drawNamed("Attention", now % 1200);
    else notifications.draw();
  } else if (greeting) {
    gfx->fillScreen(C_BLACK);
    drawGreeting(now - greetStart, greetWord, settings.name, greetSub);
  } else if (banner) {
    gfx->fillScreen(C_BLACK);
    drawWifiBanner(now - bannerStart, bannerSsid, bannerIp);
  } else if (status) {
    eyesEngine.drawNamed(statusName, now - statusStart);
    if (millis() < toastUntil) drawToast();
  } else if (menu.active()) {
    menu.draw(now);
    if (millis() < toastUntil) drawToast();
  } else if (face == Face::Clock) {
    WeatherData w = weather.snapshot();
    gfx->fillScreen(C_BLACK);
    drawClockFace(w, settings.clockStyle);
  } else if (face == Face::Aod) {
    drawAlwaysOn(now);
  } else {
    eyesEngine.tick();
    music.apply(eyesEngine.selectedTheme(), now);   // headphones + vibing while music plays
    if (millis() < toastUntil)  drawToast();
    else if (settings.labels)   drawLabel(eyesEngine.name(eyesEngine.current));
  }
  bool uploading = photo.active() || anim.active();
  if (!uploading && !pinScreen && !calling && !notif) drawBatteryRing(now);
  drawStatusDots();
  gfx->flush();

  if (otaConfigured) ota.loop();   // blocks briefly while checking / updating
  delay(10);
}
