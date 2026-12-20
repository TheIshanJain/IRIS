/*
 * BatteryRing.h - the battery level as a glowing ring around the edge of the screen (IRIS 2.3).
 *
 *   length ...... how full the battery is (from the top, clockwise)
 *   colour ...... teal (full) -> green -> yellow -> orange -> red (empty)
 *   pulsing ..... 15 % or less
 *   a light running round ... charging; slow breathing ... full
 *
 * Setting (app: Settings -> Display): 1 always, 2 only for a few seconds after the screen
 * wakes, 0 off. Hidden on the call, notification, pairing and upload screens.
 */
#pragma once

static uint16_t ringRGB(float r, float g, float b, float k) {
  k = constrain(k, 0.0f, 1.0f);
  return MK_RGB((int)(r * k), (int)(g * k), (int)(b * k));
}

// colour for a battery level: five stops, blended
static void ringColour(int pct, float &r, float &g, float &b) {
  static const float P[5]    = { 0, 20, 45, 75, 100 };
  static const float C[5][3] = { { 255, 45, 60 }, { 255, 140, 40 }, { 245, 215, 60 }, { 60, 230, 120 }, { 40, 220, 210 } };
  int i = 0;
  while (i < 3 && pct > P[i + 1]) i++;
  float t = constrain((pct - P[i]) / (P[i + 1] - P[i]), 0.0f, 1.0f);
  r = C[i][0] + (C[i + 1][0] - C[i][0]) * t;
  g = C[i][1] + (C[i + 1][1] - C[i][1]) * t;
  b = C[i][2] + (C[i + 1][2] - C[i][2]) * t;
}

void drawBatteryRing(uint32_t now) {
  if (settings.battRing == 0) return;
  Battery::State st = batt.state();
  if (st == Battery::State::None) return;            // no battery connected
  float vis = 1;
  uint32_t on = now - screenOnAt;
  if (on < 400) vis = on / 400.0f;                   // fade in when the screen wakes
  if (settings.battRing == 2) {                      // only after waking
    if (on > 6000) return;
    if (on > 5000) vis = 1 - (on - 5000) / 1000.0f;
  }
  int pct = constrain(batt.percent(), 0, 100);
  bool charging = st == Battery::State::Charging, full = st == Battery::State::Full;
  float r, g, b;
  ringColour(full ? 100 : pct, r, g, b);
  float k = vis;
  if (!charging && !full && pct <= 15) k *= 0.55f + 0.45f * (0.5f + 0.5f * sinf(now * 0.006f));   // low: pulse
  if (full) k *= 0.75f + 0.25f * (0.5f + 0.5f * sinf(now * 0.002f));                               // full: breathe

  float span = max(4.0f, (full ? 100 : pct) * 3.6f);
  gfx->fillArc(MID_X, 120, 119, 116, 0, 360, ringRGB(r, g, b, 0.10f * vis));      // faint track
  gfx->fillArc(MID_X, 120, 116, 113, 270, 270 + span, ringRGB(r, g, b, 0.28f * k)); // soft glow inside
  gfx->fillArc(MID_X, 120, 119, 116, 270, 270 + span, ringRGB(r, g, b, k));         // the light itself
  // bright tip
  float a = (270 + span) * DEG_TO_RAD;
  gfx->fillCircle(MID_X + cosf(a) * 117.5f, 120 + sinf(a) * 117.5f, 2,
                  ringRGB(min(255.0f, r + 90), min(255.0f, g + 90), min(255.0f, b + 90), k));
  if (charging) {                                    // a light running round the filled part
    float pos = fmodf(now * 0.12f, span);
    float s0 = 270 + max(0.0f, pos - 22), s1 = 270 + pos;
    gfx->fillArc(MID_X, 120, 119, 114, s0, s1, ringRGB(min(255.0f, r + 120), min(255.0f, g + 120), min(255.0f, b + 120), vis));
  }
}
