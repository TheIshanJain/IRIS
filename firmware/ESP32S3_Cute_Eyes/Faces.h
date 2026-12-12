/*
 * Faces.h - extra full-screen faces (the eye expressions in Eyes.h are untouched):
 *   - clock face (24 h) with date, weather and locality
 *   - boot greeting in the local language + the user's name
 *   - "Wi-Fi connected" screen
 * Needs printCentered(), the colours and helpers from Eyes.h, and Weather.h.
 */
#pragma once

const uint16_t C_SUN   = MK_RGB(255, 200, 60);
const uint16_t C_CLOUD = MK_RGB(200, 210, 225);
const uint16_t C_DARKCLOUD = MK_RGB(130, 140, 160);

// ---------------------------------------------------------------------------
//  Weather icons (about 32 x 28 px, centred on x, y)
// ---------------------------------------------------------------------------
void iconCloud(int x, int y, uint16_t c) {
  gfx->fillCircle(x - 7, y + 2, 7, c);
  gfx->fillCircle(x + 1, y - 3, 9, c);
  gfx->fillCircle(x + 9, y + 2, 7, c);
  gfx->fillRoundRect(x - 14, y + 2, 30, 8, 4, c);
}

void iconSun(int x, int y, int r) {
  for (int a = 0; a < 360; a += 45) {
    float rad = a * DEG_TO_RAD;
    thickLine(x + cosf(rad) * (r + 3), y + sinf(rad) * (r + 3),
              x + cosf(rad) * (r + 7), y + sinf(rad) * (r + 7), 2, C_SUN);
  }
  gfx->fillCircle(x, y, r, C_SUN);
}

void iconMoon(int x, int y, int r) {
  gfx->fillCircle(x, y, r, C_SUN);
  gfx->fillCircle(x + r / 2, y - r / 3, r - 1, C_BLACK);
}

void drawWeatherIcon(int x, int y, int code, bool day) {
  if (code == 0 || code == 1) {                       // clear
    if (day) iconSun(x, y, 7); else iconMoon(x, y, 9);
  } else if (code == 2) {                             // partly cloudy
    if (day) iconSun(x - 6, y - 6, 5); else iconMoon(x - 6, y - 6, 6);
    iconCloud(x + 3, y + 3, C_CLOUD);
  } else if (code == 3) {
    iconCloud(x, y, C_CLOUD);
  } else if (code == 45 || code == 48) {              // fog
    for (int i = 0; i < 3; i++) thickLine(x - 13 + i * 3, y - 6 + i * 6, x + 13 - i * 3, y - 6 + i * 6, 3, C_CLOUD);
  } else if ((code >= 71 && code <= 77) || code == 85 || code == 86) {   // snow
    iconCloud(x, y - 4, C_CLOUD);
    for (int i = -1; i <= 1; i++) gfx->fillCircle(x + i * 8, y + 12, 2, C_WHITE);
  } else if (code >= 95) {                            // thunder
    iconCloud(x, y - 4, C_DARKCLOUD);
    gfx->fillTriangle(x + 1, y + 4, x - 5, y + 13, x + 1, y + 12, C_SUN);
    gfx->fillTriangle(x + 1, y + 10, x + 5, y + 10, x - 2, y + 19, C_SUN);
  } else if (code >= 51) {                            // drizzle / rain / showers
    iconCloud(x, y - 4, C_DARKCLOUD);
    for (int i = -1; i <= 1; i++) thickLine(x + i * 8 + 2, y + 8, x + i * 8 - 1, y + 15, 2, C_TEAR);
  } else {
    iconCloud(x, y, C_CLOUD);
  }
}

// ---------------------------------------------------------------------------
//  Clock face (24-hour)
// ---------------------------------------------------------------------------
void drawClockClassic(const WeatherData &w) {
  time_t now = time(nullptr);
  struct tm t;
  localtime_r(&now, &t);
  bool valid = timeValid();

  // seconds ring around the edge
  gfx->fillArc(MID_X, 120, 118, 114, 0, 360, C_TRACK);
  if (valid) gfx->fillArc(MID_X, 120, 118, 114, 270, 270 + (t.tm_sec + 1) * 6, C_CYAN);

  char buf[24];
  if (valid) {
    strftime(buf, sizeof(buf), "%a %d %b", &t);
    String d = buf;
    d.toUpperCase();
    printCentered(d, 44, 2, C_CYAN);
    strftime(buf, sizeof(buf), "%H:%M", &t);
    printCentered(buf, 72, 6, C_WHITE);
  } else {
    printCentered("--:--", 72, 6, C_DIM);
    printCentered("Waiting for time", 44, 1, C_LABEL);
  }

  if (w.haveWeather) {
    String ts = String((int)lroundf(w.temp));
    int16_t x1, y1;
    uint16_t tw, th;
    gfx->setTextSize(3);
    gfx->getTextBounds(ts.c_str(), 0, 0, &x1, &y1, &tw, &th);
    int total = 32 + 8 + tw + 8 + 16;
    int x0 = MID_X - total / 2;
    drawWeatherIcon(x0 + 16, 144, w.code, w.isDay);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(x0 + 40, 134);
    gfx->print(ts);
    gfx->drawCircle(x0 + 40 + tw + 3, 136, 3, C_WHITE);   // degree sign
    gfx->drawCircle(x0 + 40 + tw + 3, 136, 2, C_WHITE);
    gfx->setCursor(x0 + 40 + tw + 9, 134);
    gfx->print("C");
    printCentered(weatherText(w.code), 166, 2, C_CYAN);
  } else if (WiFi.status() == WL_CONNECTED) {
    printCentered("Getting weather...", 146, 1, C_LABEL);
  }

  if (w.haveLocation) {
    String loc = w.city;
    if (w.region.length() && w.region != w.city) loc += ", " + w.region;
    if (loc.length() > 28) loc = loc.substring(0, 27) + ".";
    printCentered(loc, 192, 1, C_LABEL);
  }
}

// ---------------------------------------------------------------------------
//  More clock styles (chosen in the app: Settings -> Display -> Clock style)
// ---------------------------------------------------------------------------
uint8_t fitSize(const String &s, uint8_t preferred, int maxW);   // defined below

enum ClockStyle { CLOCK_CLASSIC, CLOCK_ANALOG, CLOCK_ORBIT, CLOCK_WORDS, CLOCK_EYES, CLOCK_PHOTO, CLOCK_COUNT };

static bool clockNow(struct tm &t) {
  time_t now = time(nullptr);
  localtime_r(&now, &t);
  return timeValid();
}

// Point on a circle: 0 deg = 12 o'clock, clockwise
static float cxAt(float deg, float r) { return MID_X + sinf(deg * DEG_TO_RAD) * r; }
static float cyAt(float deg, float r) { return 120 - cosf(deg * DEG_TO_RAD) * r; }

void drawClockAnalog(const WeatherData &w) {
  struct tm t;
  bool ok = clockNow(t);
  gfx->fillCircle(MID_X, 120, 118, MK_RGB(10, 14, 28));
  gfx->drawCircle(MID_X, 120, 117, C_CYAN);
  for (int i = 0; i < 60; i++) {                     // minute ticks, longer every 5 minutes
    float a = i * 6, r1 = (i % 5 == 0) ? 98 : 105;
    thickLine(cxAt(a, r1), cyAt(a, r1), cxAt(a, 110), cyAt(a, 110), i % 5 == 0 ? 3 : 1, i % 15 == 0 ? C_CYAN : C_LABEL);
  }
  const char *nums[4] = { "12", "3", "6", "9" };
  for (int i = 0; i < 4; i++) {
    float a = i * 90;
    gfx->setTextSize(2);
    gfx->setTextColor(C_WHITE);
    int w2 = strlen(nums[i]) * 6;
    gfx->setCursor(cxAt(a, 80) - w2, cyAt(a, 80) - 7);
    gfx->print(nums[i]);
  }
  if (ok) {                                           // date window
    char d[4];
    snprintf(d, sizeof(d), "%d", t.tm_mday);
    gfx->fillRoundRect(150, 112, 30, 18, 4, MK_RGB(30, 36, 60));
    gfx->setTextSize(1);
    gfx->setTextColor(C_CYAN);
    gfx->setCursor(165 - strlen(d) * 3, 117);
    gfx->print(d);
    if (w.haveWeather) {
      String ts = String((int)lroundf(w.temp)) + "C";
      printCentered(ts, 156, 1, C_LABEL);
    }
    uint32_t ms = millis() % 1000;
    float sec = t.tm_sec + ms / 1000.0f;             // smooth sweeping second hand
    float minA = (t.tm_min + sec / 60.0f) * 6;
    float hourA = ((t.tm_hour % 12) + t.tm_min / 60.0f) * 30;
    thickLine(MID_X, 120, cxAt(hourA, 52), cyAt(hourA, 52), 7, C_WHITE);
    thickLine(MID_X, 120, cxAt(minA, 78), cyAt(minA, 78), 5, C_CYAN);
    thickLine(cxAt(sec * 6 + 180, 16), cyAt(sec * 6 + 180, 16), cxAt(sec * 6, 92), cyAt(sec * 6, 92), 2, C_PINK);
  }
  gfx->fillCircle(MID_X, 120, 6, C_PINK);
  gfx->fillCircle(MID_X, 120, 2, C_BLACK);
}

void drawClockOrbit(const WeatherData &w) {
  struct tm t;
  bool ok = clockNow(t);
  int h12 = ok ? (t.tm_hour % 12) : -1;
  for (int i = 0; i < 12; i++) {                      // 12 hour "planets"
    float a = i * 30;
    bool past = ok && i <= h12, cur = ok && i == h12;
    gfx->fillCircle(cxAt(a, 104), cyAt(a, 104), cur ? 8 : 4, cur ? C_PINK : past ? C_CYAN : MK_RGB(40, 46, 70));
  }
  gfx->fillArc(MID_X, 120, 88, 84, 0, 360, MK_RGB(28, 32, 52));      // minute ring
  if (ok && t.tm_min > 0) gfx->fillArc(MID_X, 120, 88, 84, 270, 270 + t.tm_min * 6, C_CYAN);
  if (ok) {                                           // seconds comet with a fading tail
    float sec = t.tm_sec + (millis() % 1000) / 1000.0f;
    for (int k = 0; k < 8; k++) {
      float a = (sec - k * 0.25f) * 6;
      gfx->fillCircle(cxAt(a, 72), cyAt(a, 72), 4 - k / 2, scaled(255, 225, 120, 1.0f - k / 8.0f));
    }
    char hm[6];
    strftime(hm, sizeof(hm), "%H:%M", &t);
    printCentered(hm, 104, 4, C_WHITE);
    char d[16];
    strftime(d, sizeof(d), "%a %d", &t);
    String ds = d;
    ds.toUpperCase();
    printCentered(ds, 142, 1, C_LABEL);
  } else {
    printCentered("--:--", 104, 4, C_DIM);
  }
}

static const char *const HOUR_WORDS[12] = { "TWELVE", "ONE", "TWO", "THREE", "FOUR", "FIVE",
                                            "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "ELEVEN" };

void drawClockWords(const WeatherData &w) {
  struct tm t;
  if (!clockNow(t)) {
    printCentered("WAITING", 100, 3, C_DIM);
    printCentered("FOR TIME", 132, 2, C_DIM);
    return;
  }
  int m5 = (t.tm_min / 5) * 5;                       // the five minutes just passed (dots add the rest)
  int hour = t.tm_hour;
  if (m5 == 60) { m5 = 0; hour++; }
  if (m5 > 30) hour++;
  const char *phrases[12][2] = {
    { "", "" }, { "FIVE", "PAST" }, { "TEN", "PAST" }, { "QUARTER", "PAST" }, { "TWENTY", "PAST" },
    { "TWENTY FIVE", "PAST" }, { "HALF", "PAST" }, { "TWENTY FIVE", "TO" }, { "TWENTY", "TO" },
    { "QUARTER", "TO" }, { "TEN", "TO" }, { "FIVE", "TO" } };
  String lines[4];
  uint16_t cols[4];
  uint8_t sizes[4];
  int n = 0;
  lines[n] = "IT'S"; cols[n] = C_LABEL; sizes[n++] = 2;
  if (m5 == 0) {
    lines[n] = HOUR_WORDS[hour % 12]; cols[n] = C_WHITE; sizes[n++] = 3;
    lines[n] = "O'CLOCK"; cols[n] = C_CYAN; sizes[n++] = 2;
  } else {
    lines[n] = phrases[m5 / 5][0]; cols[n] = C_CYAN; sizes[n++] = 2;
    lines[n] = phrases[m5 / 5][1]; cols[n] = C_LABEL; sizes[n++] = 2;
    lines[n] = HOUR_WORDS[hour % 12]; cols[n] = C_WHITE; sizes[n++] = 3;
  }
  int total = 0;
  for (int i = 0; i < n; i++) total += sizes[i] * 8 + 8;
  int y = 120 - total / 2;
  for (int i = 0; i < n; i++) {
    printCentered(lines[i], y, fitSize(lines[i], sizes[i], 200), cols[i]);
    y += sizes[i] * 8 + 8;
  }
  // a dot per extra minute past the five, like classic word clocks
  int extra = t.tm_min - m5;                         // 0..4
  for (int i = 0; i < 4; i++) gfx->fillCircle(102 + i * 12, 206, 3, i < extra ? C_PINK : MK_RGB(40, 46, 70));
}

void drawClockEyes(const WeatherData &w) {
  struct tm t;
  bool ok = clockNow(t);
  float hourA = ok ? ((t.tm_hour % 12) + t.tm_min / 60.0f) * 30 : 0;
  float minA  = ok ? t.tm_min * 6 + t.tm_sec * 0.1f : 0;
  const int ey = 96, ex[2] = { 78, 162 };
  float angles[2] = { hourA, minA };                 // left eye looks at the hour, right at the minute
  for (int e = 0; e < 2; e++) {
    gfx->fillCircle(ex[e], ey, 38, C_WHITE);
    gfx->drawCircle(ex[e], ey, 38, C_CYAN);
    float px = ex[e] + sinf(angles[e] * DEG_TO_RAD) * 19, py = ey - cosf(angles[e] * DEG_TO_RAD) * 19;
    gfx->fillCircle(px, py, 15, MK_RGB(20, 30, 60));
    gfx->fillCircle(px, py, 8, C_BLACK);
    gfx->fillCircle(px - 5, py - 5, 4, C_WHITE);
  }
  if (blinking(millis(), 4500, 140)) {               // the occasional blink
    gfx->fillRect(38, 56, 166, 80, C_BLACK);
    closedEye(ex[0], ey);
    closedEye(ex[1], ey);
  }
  if (ok) {
    char hm[6];
    strftime(hm, sizeof(hm), "%H:%M", &t);
    printCentered(hm, 156, 3, C_CYAN);
    printCentered("hours      minutes", 186, 1, C_LABEL);
  } else {
    printCentered("--:--", 156, 3, C_DIM);
  }
}

void drawClockPhoto(const WeatherData &w) {
  if (!photo.has()) {                                 // no photo yet: fall back to the classic face
    drawClockClassic(w);
    return;
  }
  photo.draw();
  struct tm t;
  if (clockNow(t)) {
    char hm[6];
    strftime(hm, sizeof(hm), "%H:%M", &t);
    gfx->fillRoundRect(70, 172, 100, 36, 18, MK_RGB(10, 12, 24));
    printCentered(hm, 179, 3, C_WHITE);
  }
}

void drawClockFace(const WeatherData &w, int style) {
  switch (style) {
    case CLOCK_ANALOG: drawClockAnalog(w); break;
    case CLOCK_ORBIT:  drawClockOrbit(w);  break;
    case CLOCK_WORDS:  drawClockWords(w);  break;
    case CLOCK_EYES:   drawClockEyes(w);   break;
    case CLOCK_PHOTO:  drawClockPhoto(w);  break;
    default:           drawClockClassic(w); break;
  }
}

// ---------------------------------------------------------------------------
//  Boot greeting:  local hello + name, with happy eyes and sparkles
// ---------------------------------------------------------------------------
uint8_t fitSize(const String &s, uint8_t preferred, int maxW) {
  for (uint8_t sz = preferred; sz > 1; sz--)
    if ((int)s.length() * 6 * sz <= maxW) return sz;
  return 1;
}

String timeOfDayLine() {
  if (!timeValid()) return "Nice to see you!";
  time_t now = time(nullptr);
  struct tm t;
  localtime_r(&now, &t);
  int h = t.tm_hour;
  if (h >= 5 && h < 12)  return "Good morning!";
  if (h >= 12 && h < 17) return "Good afternoon!";
  if (h >= 17 && h < 21) return "Good evening!";
  if (h >= 21)           return "Good night!";
  return "Up late, huh?";
}

void drawGreeting(uint32_t t, const String &word, const String &name, const String &sub) {
  // Message only - no eyes. Each line fades in and glides up a little, one after another.
  auto fade = [&](int32_t startMs) { return constrain(((int32_t)t - startMs) / 450.0f, 0.0f, 1.0f); };
  float k1 = fade(0), k2 = fade(350), k3 = fade(900);
  bool hasName = name.length() > 0;

  String line1 = hasName ? word + "," : word + "!";
  int y1 = hasName ? 80 : 104;
  printCentered(line1, y1 + (int)((1 - k1) * 10), fitSize(line1, 3, 200), scaled(70, 225, 255, k1));
  if (hasName) {
    String line2 = name + "!";
    printCentered(line2, 118 + (int)((1 - k2) * 10), fitSize(line2, 4, 196), scaled(255, 80, 140, k2));
  }
  if (k3 > 0) printCentered(sub, 172, 1, scaled(150, 156, 180, k3));
}

// ---------------------------------------------------------------------------
//  "Wi-Fi connected" screen
// ---------------------------------------------------------------------------
void drawWifiBanner(uint32_t t, const String &ssid, const String &ip) {
  const int cx = MID_X, cy = 112;
  gfx->fillCircle(cx, cy, 6, C_GREEN);
  const int radii[3] = { 20, 34, 48 };
  for (int i = 0; i < 3; i++)
    if (t > (uint32_t)(i + 1) * 180) roundArc(cx, cy, radii[i], 7, 228, 312, C_GREEN);

  printCentered("Wi-Fi connected", 132, 2, C_GREEN);
  printCentered(ssid, 158, fitSize(ssid, 2, 180), C_WHITE);
  printCentered(ip, 184, 1, C_LABEL);
}
