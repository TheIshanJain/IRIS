/*
 * Relax.h - Relax mode (IRIS 2.3): little animated scenes of IRIS doing electronics.
 *
 *   Soldering, probing signals on an oscilloscope, routing a PCB, building a humanoid,
 *   a robot arm doing pick & place, flashing firmware, and (RelaxBots.h) a humanoid
 *   warming up, a service robot saying hi, and the two of them lined up.
 *
 * Each scene plays for about 20 seconds, then the next one starts.
 * In the menu: flick left / right for the previous / next scene, BOOT twice to leave.
 * Needs printCentered() and the helpers from Eyes.h / Themes.h.
 */
#pragma once

const uint16_t RX_PCB    = MK_RGB(18, 90, 45);
const uint16_t RX_PCB_DK = MK_RGB(8, 50, 25);
const uint16_t RX_PAD    = MK_RGB(220, 170, 60);
const uint16_t RX_SOLDER = MK_RGB(210, 215, 225);
const uint16_t RX_METAL  = MK_RGB(130, 135, 150);
const uint16_t RX_BODY   = MK_RGB(60, 70, 95);
const uint16_t RX_HEAD   = MK_RGB(22, 26, 48);
const uint16_t RX_SCOPE  = MK_RGB(5, 30, 15);
const uint16_t RX_TRACE  = MK_RGB(90, 255, 130);

// IRIS herself: a little round head with her cyan eyes, looking towards (lx, ly)
void irisMini(int x, int y, int r, float lx, float ly, bool happy = false) {
  gfx->fillCircle(x, y, r, RX_HEAD);
  gfx->drawCircle(x, y, r, MK_RGB(60, 70, 110));
  float dx = lx - x, dy = ly - y, d = sqrtf(dx * dx + dy * dy);
  float ox = d > 1 ? dx / d * r * 0.18f : 0, oy = d > 1 ? dy / d * r * 0.18f : 0;
  int ex = r * 0.38f, ew = max(2, r / 7), eh = max(4, r * 2 / 5);
  if (happy) {
    roundArc(x - ex + ox, y + oy + 3, ew * 2, ew, 200, 340, C_CYAN);
    roundArc(x + ex + ox, y + oy + 3, ew * 2, ew, 200, 340, C_CYAN);
  } else {
    gfx->fillRoundRect(x - ex + ox - ew, y + oy - eh / 2, ew * 2, eh, ew, C_CYAN);
    gfx->fillRoundRect(x + ex + ox - ew, y + oy - eh / 2, ew * 2, eh, ew, C_CYAN);
  }
}

// ------------------------------------------------------------------ 1. soldering
void sceneSolder(uint32_t t) {
  gfx->fillRoundRect(30, 140, 180, 62, 6, RX_PCB);
  gfx->fillRect(96, 152, 48, 26, MK_RGB(25, 25, 30));               // a chip
  for (int i = 0; i < 4; i++) {
    gfx->fillRect(100 + i * 11, 148, 5, 4, RX_METAL);
    gfx->fillRect(100 + i * 11, 178, 5, 4, RX_METAL);
  }
  const int pads[6][2] = { { 50, 160 }, { 50, 184 }, { 74, 184 }, { 166, 160 }, { 190, 160 }, { 190, 184 } };
  int step = (t / 1500) % 7;                                       // one joint every 1.5 s, then start over
  for (int i = 0; i < 6; i++) {
    bool done = i < step;
    gfx->fillCircle(pads[i][0], pads[i][1], 7, done ? RX_SOLDER : RX_PAD);
    if (done) gfx->fillCircle(pads[i][0] - 2, pads[i][1] - 2, 2, C_WHITE);
    gfx->fillCircle(pads[i][0], pads[i][1], 2, RX_PCB_DK);
  }
  int target = min(step, 5);
  float k = (t % 1500) / 1500.0f;
  float tx = pads[target][0], ty = pads[target][1] - 6 - (k < 0.2f ? (0.2f - k) * 60 : 0);
  thickLine(tx, ty, tx + 46, ty - 64, 4, RX_METAL);                // iron tip
  thickLine(tx + 46, ty - 64, tx + 86, ty - 120, 12, M_ORANGE);    // handle
  if (k > 0.2f && step < 6) {                                      // smoke curling up
    for (int s = 0; s < 4; s++) {
      float sp = fmodf(t * 0.02f + s * 9, 36);
      gfx->fillCircle(tx - 4 + sinf(sp * 0.3f + s) * 6, ty - 10 - sp * 1.6f, 3 + sp / 10, scaled(120, 120, 130, 1 - sp / 40));
    }
  }
  irisMini(62, 82, 26, tx, ty);
}

// ------------------------------------------------------------------ 2. oscilloscope
void sceneScope(uint32_t t) {
  gfx->fillRoundRect(28, 56, 144, 110, 8, MK_RGB(40, 44, 60));      // the scope
  gfx->fillRect(38, 66, 100, 76, RX_SCOPE);
  for (int x = 38; x <= 138; x += 20) gfx->drawFastVLine(x, 66, 76, MK_RGB(15, 60, 30));
  for (int y = 66; y <= 142; y += 19) gfx->drawFastHLine(38, y, 100, MK_RGB(15, 60, 30));
  int wave = (t / 3000) % 4;                                       // sine, square, saw, noise
  float ph = t * 0.01f;
  int lastY = 104;
  for (int x = 0; x <= 100; x += 2) {
    float u = x * 0.12f + ph, v;
    if (wave == 0) v = sinf(u);
    else if (wave == 1) v = sinf(u) > 0 ? 0.8f : -0.8f;
    else if (wave == 2) v = fmodf(u, 2 * PI) / PI - 1;
    else v = (random(100) - 50) / 70.0f;
    int y = 104 - (int)(v * 30);
    if (x) gfx->drawLine(36 + x, lastY, 38 + x, y, RX_TRACE);
    lastY = y;
  }
  for (int i = 0; i < 3; i++) gfx->fillCircle(155, 76 + i * 24, 7, RX_METAL);   // knobs
  gfx->fillRoundRect(60, 186, 70, 22, 4, RX_PCB);                  // the board being probed
  gfx->drawLine(120, 166, 128, 186, C_GOLD);                       // probe lead
  gfx->drawLine(121, 166, 129, 186, C_GOLD);
  const char *names[4] = { "SINE", "SQUARE", "SAW", "NOISE" };
  gfx->setTextSize(1);
  gfx->setTextColor(RX_TRACE);
  gfx->setCursor(42, 70);
  gfx->print(names[wave]);
  irisMini(196, 120, 26, 88, 104, wave == 1);
}

// ------------------------------------------------------------------ 3. PCB design
void scenePcb(uint32_t t) {
  gfx->fillCircle(MID_X, 120, 119, MK_RGB(8, 12, 30));
  for (int x = 0; x < 240; x += 12)
    for (int y = 30; y < 200; y += 12) gfx->drawPixel(x, y, MK_RGB(30, 40, 80));
  gfx->drawRect(98, 90, 44, 44, MK_RGB(200, 200, 220));            // a chip footprint
  for (int i = 0; i < 4; i++) {
    gfx->fillRect(92, 96 + i * 10, 6, 5, RX_PAD);
    gfx->fillRect(142, 96 + i * 10, 6, 5, RX_PAD);
  }
  // traces: each a list of points; drawn bit by bit like an autorouter
  static const int16_t tr[5][6] = {
    { 92, 98, 60, 98, 60, 60 }, { 92, 108, 50, 108, 40, 140 }, { 148, 98, 180, 66, 200, 66 },
    { 148, 118, 186, 118, 186, 170 }, { 92, 128, 70, 150, 70, 180 },
  };
  const uint16_t cols[2] = { MK_RGB(230, 60, 60), MK_RGB(60, 110, 255) };   // top / bottom copper
  float prog = (t % 10000) / 10000.0f * 5.5f;                      // 5 traces in ~9 s, then a pause
  int cx = -1, cy = -1;
  for (int i = 0; i < 5; i++) {
    float p = constrain(prog - i, 0.0f, 1.0f);
    if (p <= 0) break;
    float seg = p * 2;
    for (int s = 0; s < 2; s++) {
      float q = constrain(seg - s, 0.0f, 1.0f);
      if (q <= 0) break;
      int x0 = tr[i][s * 2], y0 = tr[i][s * 2 + 1], x1 = tr[i][s * 2 + 2], y1 = tr[i][s * 2 + 3];
      int xe = x0 + (x1 - x0) * q, ye = y0 + (y1 - y0) * q;
      thickLine(x0, y0, xe, ye, 4, cols[i % 2]);
      cx = xe;
      cy = ye;
    }
    if (p >= 1) {                                                  // a via at the end of each trace
      gfx->fillCircle(tr[i][4], tr[i][5], 5, RX_PAD);
      gfx->fillCircle(tr[i][4], tr[i][5], 2, C_BLACK);
    }
  }
  if (cx >= 0) {                                                   // the routing cursor
    gfx->drawFastHLine(cx - 10, cy, 21, C_WHITE);
    gfx->drawFastVLine(cx, cy - 10, 21, C_WHITE);
  }
  irisMini(120, 198, 20, cx >= 0 ? cx : 120, cy >= 0 ? cy : 110);
}

// ------------------------------------------------------------------ 4. building a humanoid
void sceneHumanoid(uint32_t t) {
  uint32_t ph = t % 12000;                                         // build, wave, start over
  float drop = 0;
  auto part = [&](uint32_t at) -> float {                         // 0 = not yet, then slides into place
    if (ph < at) return -1;
    return constrain((ph - at) / 500.0f, 0.0f, 1.0f);
  };
  const int cx = 140;
  float legs = part(500), torso = part(1700), arms = part(2900), head = part(4100);
  if (legs >= 0) {
    drop = (1 - legs) * 60;
    gfx->fillRoundRect(cx - 22, 150 - drop, 14, 50, 6, RX_METAL);
    gfx->fillRoundRect(cx + 8, 150 - drop, 14, 50, 6, RX_METAL);
    gfx->fillRoundRect(cx - 26, 196 - drop, 20, 8, 3, RX_BODY);
    gfx->fillRoundRect(cx + 6, 196 - drop, 20, 8, 3, RX_BODY);
  }
  if (torso >= 0) {
    drop = (1 - torso) * 70;
    gfx->fillRoundRect(cx - 28, 96 - drop, 56, 58, 10, RX_BODY);
    gfx->fillCircle(cx, 122 - drop, 9, (ph / 300) % 2 ? C_CYAN : MK_RGB(20, 80, 100));   // chest light
  }
  if (arms >= 0) {
    drop = (1 - arms) * 70;
    bool waving = ph > 5500;
    float wa = waving ? sinf(ph * 0.012f) * 0.6f : 0;
    thickLine(cx - 32, 104 - drop, cx - 44, 146 - drop, 10, RX_METAL);
    float ax = cx + 32 + sinf(-0.6f + wa) * 40, ay = 104 - drop - cosf(-0.6f + wa) * 40 * (waving ? 1 : -1);
    thickLine(cx + 32, 104 - drop, ax, ay, 10, RX_METAL);
  }
  if (head >= 0) {
    drop = (1 - head) * 80;
    gfx->fillRoundRect(cx - 22, 52 - drop, 44, 38, 10, RX_BODY);
    bool lit = ph > 4800;
    gfx->fillCircle(cx - 9, 70 - drop, 5, lit ? C_CYAN : RX_HEAD);
    gfx->fillCircle(cx + 9, 70 - drop, 5, lit ? C_CYAN : RX_HEAD);
    gfx->drawFastVLine(cx, 40 - drop, 12, RX_METAL);
    gfx->fillCircle(cx, 38 - drop, 3, lit ? T_RED : RX_METAL);
  }
  if ((ph > 4800 && ph < 5600) || (ph / 200) % 9 == 0) sparkle(cx + random(-40, 40), random(50, 190), 6, C_GOLD);
  float tx = cx - 30, ty = 60 + (ph / 1200) % 5 * 30;
  irisMini(58, 150, 26, tx, ty, ph > 4800);
  thickLine(80, 162, 96 + sinf(t * 0.02f) * 4, 150, 5, RX_METAL);  // a wrench, tightening
}

// ------------------------------------------------------------------ 5. robot arm pick & place
void sceneArm(uint32_t t) {
  gfx->fillRect(20, 196, 200, 6, RX_METAL);                        // the bench
  gfx->fillRoundRect(26, 178, 50, 18, 3, MK_RGB(70, 60, 40));     // parts tray
  gfx->fillRoundRect(150, 176, 64, 20, 4, RX_PCB);                 // the board
  float k = (t % 4000) / 4000.0f;                                  // pick at 0.25, place at 0.75
  float u = (k < 0.5f) ? k * 2 : 2 - k * 2;                        // 0 tray .. 1 board .. 0
  float s = u * u * (3 - 2 * u);
  float tx = 50 + s * 132, ty = 172 - sinf(s * PI) * 50;           // gripper path
  bool holding = k > 0.25f && k < 0.75f;
  const float bx = 120, by = 196, L1 = 70, L2 = 62;                // 2-link arm, solved for the gripper
  float dx = tx - bx, dy = ty - by, d = constrain(sqrtf(dx * dx + dy * dy), 10.0f, L1 + L2 - 1);
  float a2 = acosf(constrain((d * d - L1 * L1 - L2 * L2) / (2 * L1 * L2), -1.0f, 1.0f));
  float a1 = atan2f(dy, dx) - atan2f(L2 * sinf(a2), L1 + L2 * cosf(a2));
  float ex = bx + cosf(a1) * L1, ey = by + sinf(a1) * L1;
  gfx->fillRoundRect(bx - 16, by - 12, 32, 14, 4, RX_BODY);
  thickLine(bx, by - 6, ex, ey, 10, M_ORANGE);
  thickLine(ex, ey, tx, ty - 10, 8, M_ORANGE);
  gfx->fillCircle(ex, ey, 7, RX_METAL);
  thickLine(tx - 8, ty - 10, tx - 8, ty, 3, RX_METAL);             // gripper fingers
  thickLine(tx + 8, ty - 10, tx + 8, ty, 3, RX_METAL);
  if (holding) gfx->fillRect(tx - 7, ty - 2, 14, 8, MK_RGB(25, 25, 30));
  else gfx->fillRect(k < 0.25f ? 44 : 176, 172, 14, 8, MK_RGB(25, 25, 30));
  irisMini(70, 86, 26, tx, ty);
}

// ------------------------------------------------------------------ 6. flashing firmware
void sceneFlash(uint32_t t) {
  uint32_t ph = t % 9000;
  gfx->fillRoundRect(24, 40, 192, 118, 6, MK_RGB(12, 14, 20));     // terminal
  gfx->setTextSize(1);
  gfx->setTextColor(C_GREEN);
  int pct = constrain((int)(ph - 1500) / 50, 0, 100);
  const char *lines[5] = { "$ esptool write_flash", "Chip is ESP32-S3", "Erasing flash...", "", "" };
  for (int i = 0; i < 3; i++) {
    if (ph > (uint32_t)i * 500) {
      gfx->setCursor(32, 50 + i * 12);
      gfx->print(lines[i]);
    }
  }
  if (ph > 1500) {
    char buf[32];
    snprintf(buf, sizeof(buf), "Writing... (%d %%)", pct);
    gfx->setCursor(32, 86);
    gfx->print(buf);
    gfx->drawRect(32, 100, 176, 10, C_GREEN);
    gfx->fillRect(34, 102, pct * 172 / 100, 6, C_GREEN);
  }
  if (pct >= 100) {
    gfx->setCursor(32, 118);
    gfx->print("Hash verified. Resetting");
  }
  // the dev board with its LED
  gfx->fillRoundRect(150, 170, 64, 34, 4, MK_RGB(20, 20, 26));
  bool led = pct >= 100 ? (ph / 250) % 2 : (pct > 0 && (ph / 80) % 2);
  gfx->fillCircle(200, 180, 4, led ? (pct >= 100 ? C_GREEN : T_RED) : MK_RGB(40, 10, 10));
  thickLine(150, 186, 110, 200, 4, C_LABEL);                       // USB cable
  irisMini(78, 190, 22, 120, 90, pct >= 100);
}

#include "RelaxBots.h"   // 7-9: the humanoid and the service robot

// ------------------------------------------------------------------ the mode itself
struct RelaxScene { const char *name; void (*draw)(uint32_t); };
const RelaxScene RELAX_SCENES[] = {
  { "Soldering", sceneSolder },        { "Probing signals", sceneScope },
  { "Routing a PCB", scenePcb },       { "Building a humanoid", sceneHumanoid },
  { "Pick & place", sceneArm },        { "Flashing firmware", sceneFlash },
  { "Humanoid warm-up", sceneHumanoidWarmup }, { "Service robot says hi", sceneServiceBot },
  { "Robot line-up", sceneRobotLineup },
};
const int RELAX_COUNT = sizeof(RELAX_SCENES) / sizeof(RELAX_SCENES[0]);

class RelaxMode {
public:
  void start() {
    _scene = random(RELAX_COUNT);
    _start = millis();
  }
  void step(int dir) {
    _scene = (_scene + dir + RELAX_COUNT) % RELAX_COUNT;
    _start = millis();
  }
  void draw(uint32_t now) {
    if (now - _start > 20000) step(1);
    gfx->fillScreen(C_BLACK);
    RELAX_SCENES[_scene].draw(now - _start);
    printCentered(RELAX_SCENES[_scene].name, 216, 1, C_LABEL);
  }

private:
  int      _scene = 0;
  uint32_t _start = 0;
};

RelaxMode relax;
