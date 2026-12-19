/*
 * RelaxBots.h - the two robots for Relax mode (IRIS 2.3):
 *   - a bipedal humanoid (black and white armour, blue visor)
 *   - a service robot (boxy head with one round blue eye, white skirt body,
 *     speaker grille, wheeled base with a glowing cyan strip)
 *
 * Three scenes: the humanoid warming up, the service robot saying hi,
 * and the two of them lined up while IRIS boots them.
 * Drawn from shapes (no pictures stored), so they can move.
 * Included by Relax.h.
 */
#pragma once

const uint16_t BOT_WHITE = MK_RGB(232, 236, 244);
const uint16_t BOT_SHADE = MK_RGB(170, 176, 190);
const uint16_t BOT_DARK  = MK_RGB(34, 36, 44);
const uint16_t BOT_JOINT = MK_RGB(70, 74, 86);
const uint16_t BOT_BLUE  = MK_RGB(30, 140, 255);
const uint16_t BOT_DIM   = MK_RGB(10, 35, 70);
const uint16_t BOT_RING  = MK_RGB(20, 110, 230);

// A limb segment: dark core with a white armour plate along the middle part
static void botLimb(float x0, float y0, float x1, float y1, float w, bool plate) {
  thickLine(x0, y0, x1, y1, w, BOT_DARK);
  if (plate) {
    float ax = x0 + (x1 - x0) * 0.18f, ay = y0 + (y1 - y0) * 0.18f;
    float bx = x0 + (x1 - x0) * 0.78f, by = y0 + (y1 - y0) * 0.78f;
    thickLine(ax, ay, bx, by, w * 0.62f, BOT_WHITE);
  }
}

// Point at distance len from (x, y); angle a measured from straight down,
// positive = away from the body on side `side` (-1 left, +1 right).
static inline float limbX(float x, float a, float len, int side) { return x + side * sinf(a) * len; }
static inline float limbY(float y, float a, float len) { return y + cosf(a) * len; }

/*
 * The humanoid, front view. Feet on footY.
 *   lift[2]   how high each foot is raised (0..1)  - marching
 *   upper[2]  upper-arm angle per side (rad, 0 = hanging down, PI = straight up)
 *   fore[2]   forearm angle per side
 *   visor     0 = off, 1 = on; look = visor shift -1..1
 */
void drawHumanoid(float cx, float footY, float s, const float lift[2], const float upper[2],
                  const float fore[2], float visor, float look) {
  auto S = [&](float v) { return v * s; };
  // body sways over the standing leg
  float sway = (lift[1] - lift[0]) * S(3);
  float bx = cx + sway;
  float hipY  = footY - S(62) - fmaxf(lift[0], lift[1]) * S(2);
  float torsoT = hipY - S(50);

  // ---- legs (behind the pelvis)
  for (int i = 0; i < 2; i++) {
    int side = i ? 1 : -1;
    float hx = bx + side * S(10), hy = hipY;
    float fy = footY - S(6) - lift[i] * S(14);
    float fx = cx + side * S(12);
    float kx = (hx + fx) / 2 + side * lift[i] * S(5), ky = (hy + fy) / 2 - lift[i] * S(4);
    botLimb(hx, hy, kx, ky, S(14), true);                              // thigh
    botLimb(kx, ky, fx, fy, S(12), true);                              // shin
    gfx->fillCircle(kx, ky, S(6), BOT_JOINT);                          // knee
    gfx->fillRoundRect(kx - S(4), ky - S(4), S(8), S(6), S(2), BOT_WHITE);
    gfx->fillRoundRect(fx - S(10), fy + S(1), S(20), S(8), S(3), BOT_DARK);   // foot
    gfx->fillRoundRect(fx - S(4) + side * S(3), fy + S(3), S(7), S(4), S(1), BOT_WHITE);
  }
  // ---- pelvis
  gfx->fillRoundRect(bx - S(17), hipY - S(8), S(34), S(14), S(4), BOT_DARK);
  gfx->fillRoundRect(bx - S(14), hipY - S(6), S(10), S(6), S(2), BOT_JOINT);
  gfx->fillRoundRect(bx + S(4), hipY - S(6), S(10), S(6), S(2), BOT_JOINT);

  // ---- torso
  gfx->fillRoundRect(bx - S(24), torsoT, S(48), S(46), S(8), BOT_DARK);
  gfx->fillTriangle(bx - S(24), torsoT + S(6), bx - S(13), torsoT + S(6), bx - S(19), torsoT + S(40), BOT_WHITE);
  gfx->fillTriangle(bx + S(24), torsoT + S(6), bx + S(13), torsoT + S(6), bx + S(19), torsoT + S(40), BOT_WHITE);
  gfx->fillRoundRect(bx - S(13), torsoT + S(22), S(26), S(9), S(2), BOT_JOINT);   // abs
  gfx->fillRoundRect(bx - S(11), torsoT + S(33), S(22), S(8), S(2), BOT_JOINT);
  gfx->fillRoundRect(bx - S(7), torsoT + S(9), S(14), S(4), S(2), visor > 0.5f ? BOT_BLUE : BOT_DIM);  // chest light
  gfx->fillRoundRect(bx - S(12), torsoT - S(3), S(24), S(7), S(3), BOT_WHITE);   // collar

  // ---- arms
  for (int i = 0; i < 2; i++) {
    int side = i ? 1 : -1;
    float sx = bx + side * S(27), sy = torsoT + S(8);
    float ex = limbX(sx, upper[i], S(25), side), ey = limbY(sy, upper[i], S(25));
    float hx = limbX(ex, fore[i], S(23), side), hy = limbY(ey, fore[i], S(23));
    botLimb(sx, sy, ex, ey, S(12), true);
    botLimb(ex, ey, hx, hy, S(10), true);
    gfx->fillCircle(ex, ey, S(5), BOT_JOINT);                          // elbow
    gfx->fillCircle(hx, hy, S(6), BOT_JOINT);                          // hand
    gfx->fillRoundRect(sx - S(8), sy - S(11), S(16), S(20), S(6), BOT_WHITE);   // shoulder pad
    gfx->fillRoundRect(sx - S(4), sy - S(6), S(8), S(10), S(3), BOT_JOINT);
  }

  // ---- neck + head
  gfx->fillRect(bx - S(5), torsoT - S(9), S(10), S(7), BOT_JOINT);
  float hy = torsoT - S(36);
  gfx->fillRoundRect(bx - S(14), hy, S(28), S(29), S(7), BOT_WHITE);
  gfx->fillRoundRect(bx - S(11), hy + S(3), S(22), S(20), S(5), BOT_DARK);
  gfx->fillRoundRect(bx - S(7) + look * S(3), hy + S(8), S(14), S(9), S(2), visor > 0.5f ? BOT_BLUE : BOT_DIM);
  if (visor > 0.5f) gfx->fillRect(bx - S(5) + look * S(3), hy + S(9), S(4), S(2), MK_RGB(150, 210, 255));
}

/*
 * The service robot. Base on baseY.
 *   upper[2], fore[2]  arm angles (as above)
 *   eye     0 off, 1 open, -1 smiling (an arc)
 *   strip   brightness of the cyan light strip 0..1
 *   screen  0 dark, 1 "HI", 2 heart
 */
void drawServiceBot(float cx, float baseY, float s, const float upper[2], const float fore[2],
                    float eye, float strip, int screen, float speak) {
  auto S = [&](float v) { return v * s; };
  // ---- base with the light strip
  gfx->fillRoundRect(cx - S(42), baseY - S(24), S(84), S(24), S(7), BOT_WHITE);
  gfx->drawFastHLine(cx - S(38), baseY - S(16), S(76), BOT_SHADE);
  gfx->fillRoundRect(cx - S(30), baseY - S(9), S(60), S(4), S(2), scaled(60, 220, 255, 0.25f + strip * 0.75f));
  // ---- skirt (flares out towards the base)
  float top = baseY - S(96), bot = baseY - S(24);
  gfx->fillTriangle(cx - S(25), top, cx + S(25), top, cx + S(37), bot, BOT_WHITE);
  gfx->fillTriangle(cx - S(25), top, cx + S(37), bot, cx - S(37), bot, BOT_WHITE);
  gfx->drawLine(cx + S(24), top + S(30), cx + S(34), bot - S(4), BOT_SHADE);   // a little shading
  gfx->drawLine(cx + S(25), top + S(30), cx + S(35), bot - S(4), BOT_SHADE);
  gfx->drawFastHLine(cx - S(27), top + S(20), S(54), BOT_SHADE);              // waist seam
  // speaker grille, with sound rings while speaking
  float gy = top + S(26);
  gfx->fillCircle(cx, gy, S(11), MK_RGB(222, 226, 234));
  gfx->drawCircle(cx, gy, S(11), BOT_SHADE);
  for (int r = -2; r <= 2; r++)
    for (int c = -2; c <= 2; c++)
      if (r * r + c * c <= 5) gfx->fillCircle(cx + c * S(3.6f), gy + r * S(3.6f), max(1, (int)S(1)), BOT_DARK);
  if (speak > 0) {
    for (int k = 0; k < 2; k++) {
      float rr = S(14) + fmodf(speak * 20 + k * 10, 20) * s;
      uint16_t col = scaled(60, 220, 255, 1 - (rr - S(14)) / S(20));
      gfx->drawCircle(cx, gy, rr, col);
    }
  }
  // ---- chest
  float ct = baseY - S(118);
  gfx->fillRoundRect(cx - S(25), ct, S(50), S(30), S(9), BOT_WHITE);
  gfx->fillRoundRect(cx - S(12), ct + S(6), S(24), S(13), S(2), BOT_DARK);
  if (screen == 1) {
    gfx->setTextSize(1);
    gfx->setTextColor(C_CYAN);
    gfx->setCursor(cx - 6, ct + S(9));
    gfx->print("HI");
  } else if (screen == 2) {
    float hx = cx, hy = ct + S(12);
    gfx->fillCircle(hx - S(2.5f), hy - S(1), S(3), C_PINK);
    gfx->fillCircle(hx + S(2.5f), hy - S(1), S(3), C_PINK);
    gfx->fillTriangle(hx - S(5.5f), hy, hx + S(5.5f), hy, hx, hy + S(5), C_PINK);
  }
  // ---- arms
  for (int i = 0; i < 2; i++) {
    int side = i ? 1 : -1;
    float sx = cx + side * S(29), sy = ct + S(8);
    float ex = limbX(sx, upper[i], S(26), side), ey = limbY(sy, upper[i], S(26));
    float hx = limbX(ex, fore[i], S(25), side), hy = limbY(ey, fore[i], S(25));
    thickLine(sx, sy, ex, ey, S(11), BOT_DARK);
    thickLine(ex, ey, hx, hy, S(10), BOT_DARK);
    gfx->fillCircle(ex, ey, S(6), BOT_JOINT);
    float cxm = (ex + hx) / 2 * 0.4f + ex * 0.6f, cym = (ey + hy) / 2 * 0.4f + ey * 0.6f;
    thickLine(cxm, cym, (cxm + hx) / 2, (cym + hy) / 2, S(10), BOT_WHITE);    // white cuff
    gfx->fillCircle(hx, hy, S(6), BOT_JOINT);
    thickLine(hx, hy, limbX(hx, fore[i] + 0.3f, S(6), side), limbY(hy, fore[i] + 0.3f, S(6)), S(3), BOT_DARK);
    gfx->fillCircle(sx, sy, S(9), BOT_DARK);                           // shoulder
    gfx->fillCircle(sx, sy, S(4), BOT_JOINT);
  }
  // ---- neck + head
  gfx->fillRect(cx - S(5), ct - S(7), S(10), S(8), BOT_DARK);
  float hy = ct - S(36);
  gfx->fillRoundRect(cx - S(15), hy, S(30), S(30), S(7), BOT_WHITE);
  gfx->fillRoundRect(cx - S(12), hy + S(3), S(24), S(23), S(5), BOT_DARK);
  float ey = hy + S(14);
  if (eye > 0.5f) {
    gfx->fillCircle(cx, ey, S(7), BOT_BLUE);
    gfx->fillCircle(cx - S(2), ey - S(2), S(2), MK_RGB(150, 210, 255));
  } else if (eye < -0.5f) {
    roundArc(cx, ey + S(3), S(7), max(2, (int)S(3)), 200, 340, BOT_BLUE);
  } else {
    gfx->fillRoundRect(cx - S(6), ey - 1, S(12), 3, 1, BOT_DIM);
  }
}

// ------------------------------------------------------------------ 7. humanoid warm-up
void sceneHumanoidWarmup(uint32_t t) {
  uint32_t ph = t % 13000;          // march, wave, flex, then start over
  float lift[2] = { 0, 0 }, up[2] = { 0.18f, 0.18f }, fo[2] = { 0.10f, 0.10f };
  bool happy = false;
  float look = 0;
  if (ph < 5000) {                                                 // marching on the spot
    float p = ph * 0.006f;
    lift[0] = fmaxf(0, sinf(p));
    lift[1] = fmaxf(0, -sinf(p));
    up[0] = 0.18f + lift[1] * 0.35f;
    up[1] = 0.18f + lift[0] * 0.35f;
    fo[0] = up[0] + 0.5f * lift[1];
    fo[1] = up[1] + 0.5f * lift[0];
    gfx->fillRoundRect(40, 197, 160, 3, 1, MK_RGB(20, 40, 80));   // ground
    for (int k = 0; k < 5; k++) {                                   // floor dashes sliding by
      int x = 40 + (int)(fmodf(k * 34 + ph * 0.05f, 160));
      gfx->fillRect(x, 197, 12, 3, BOT_RING);
    }
  } else if (ph < 9000) {                                          // wave hello
    float w = (ph - 5000) * 0.012f;
    up[1] = 2.35f;
    fo[1] = 2.85f + sinf(w) * 0.4f;
    happy = true;
    look = sinf((ph - 5000) * 0.002f);
    gfx->fillRoundRect(40, 197, 160, 3, 1, BOT_RING);
  } else {                                                         // flex!
    float k = constrain((ph - 9000) / 600.0f, 0.0f, 1.0f);
    up[0] = up[1] = 0.18f + k * 1.4f;
    fo[0] = fo[1] = 0.10f + k * (2.9f + sinf(ph * 0.01f) * 0.15f);
    gfx->fillRoundRect(40, 197, 160, 3, 1, BOT_RING);
    if ((ph / 300) % 2) {
      sparkle(84, 70, 7, C_GOLD);
      sparkle(196, 80, 6, C_GOLD);
    }
  }
  drawHumanoid(142, 196, 1.0f, lift, up, fo, 1, look);
  irisMini(52, 130, 24, 142, 70, happy || ph > 9000);
}

// ------------------------------------------------------------------ 8. service robot says hi
void sceneServiceBot(uint32_t t) {
  uint32_t ph = t % 14000;
  float x;
  if (ph < 2500) { float k = ph / 2500.0f; k = k * k * (3 - 2 * k); x = 230 - k * 94; }    // glides in
  else if (ph < 11000) x = 136;
  else { float k = (ph - 11000) / 3000.0f; k = k * k; x = 136 + k * 120; }                 // glides away
  float up[2] = { 0.12f, 0.12f }, fo[2] = { 0.05f, 0.05f };
  float eye = 1, speak = 0;
  int screen = 0;
  bool moving = ph < 2500 || ph > 11000;
  if (ph >= 2500 && ph < 7000) {                                   // waving and saying hi
    float w = (ph - 2500) * 0.011f;
    up[0] = 2.3f;
    fo[0] = 2.9f + sinf(w) * 0.45f;
    screen = 1;
    speak = (ph - 2500) / 1000.0f;
  } else if (ph >= 7000 && ph < 11000) {                           // a happy face and a heart
    eye = -1;
    screen = 2;
    up[0] = up[1] = 0.5f + sinf(ph * 0.004f) * 0.15f;
    fo[0] = fo[1] = 1.6f;
  } else if (moving) {
    up[0] = up[1] = 0.12f + sinf(ph * 0.01f) * 0.05f;
  }
  if ((ph / 2200) % 5 == 4 && eye > 0) eye = 0;                    // a blink now and then
  float strip = moving ? 0.6f + 0.4f * sinf(ph * 0.03f) : 0.5f + 0.5f * sinf(ph * 0.005f);
  gfx->fillRoundRect(30, 199, 180, 3, 1, MK_RGB(20, 40, 80));      // floor
  if (moving) gfx->fillRoundRect(x - 30, 202, 60, 2, 1, scaled(60, 220, 255, 0.5f));   // glow on the floor
  drawServiceBot(x, 198, 1.0f, up, fo, eye, strip, screen, speak);
  bool greeted = ph >= 2500 && ph < 11000;
  irisMini(48, 140, 24, x, 80, greeted);
}

// ------------------------------------------------------------------ 9. the line-up
void sceneRobotLineup(uint32_t t) {
  uint32_t ph = t % 12000;
  gfx->drawCircle(MID_X, 120, 112, BOT_RING);                      // the ring from the emblem
  gfx->drawCircle(MID_X, 120, 111, BOT_RING);
  gfx->fillRect(6, 112, 3, 16, BOT_RING);
  gfx->fillRect(231, 112, 3, 16, BOT_RING);
  gfx->fillRect(40, 194, 160, 2, BOT_RING);                        // floor
  // boot sequence: dark -> IRIS scans -> visors light up -> say hi together
  float scan = (ph > 1200 && ph < 3400) ? (ph - 1200) / 2200.0f : -1;
  bool on1 = ph > 3400, on2 = ph > 3900;
  float lift[2] = { 0, 0 }, hu[2] = { 0.15f, 0.15f }, hf[2] = { 0.08f, 0.08f };
  float su[2] = { 0.12f, 0.12f }, sf[2] = { 0.05f, 0.05f };
  float look = on1 ? sinf(ph * 0.0015f) : 0, eye = on2 ? 1 : 0;
  int screen = 0;
  bool five = false;
  if (ph > 7500 && ph < 10500) {                                   // high five in the middle
    float k = constrain((ph - 7500) / 700.0f, 0.0f, 1.0f);
    float tap = ph > 8200 ? fabsf(sinf((ph - 8200) * 0.006f)) : 1;   // hands meet when tap ~ 0
    hu[1] = 0.15f + k * (2.82f - 0.15f);                            // elbows either side of the middle,
    hf[1] = 0.08f + k * (2.75f + tap * 0.40f - 0.08f);              // hands meet at about (121, 52)
    su[0] = 0.12f + k * (2.77f - 0.12f);
    sf[0] = 0.05f + k * (2.72f + tap * 0.40f - 0.05f);
    five = ph > 8200 && tap < 0.25f;
    eye = -1;
    screen = 1;
  }
  float strip = on2 ? 0.55f + 0.45f * sinf(ph * 0.006f) : 0;
  drawHumanoid(80, 192, 0.92f, lift, hu, hf, on1 ? 1 : 0, look);
  drawServiceBot(164, 192, 0.92f, su, sf, eye, strip, screen, 0);
  if (scan >= 0) {                                                  // IRIS's scan line
    int y = 44 + scan * 150;
    gfx->drawFastHLine(32, y, 176, C_CYAN);
    gfx->drawFastHLine(40, y - 2, 160, scaled(70, 225, 255, 0.35f));
  }
  if (five) {
    sparkle(121, 50, 10, C_GOLD);
    sparkle(104, 44, 5, C_CYAN);
    sparkle(138, 42, 5, C_CYAN);
  }
  if ((ph > 3400 && ph < 3700) || (ph > 3900 && ph < 4200)) sparkle(ph < 3700 ? 80 : 164, ph < 3700 ? 60 : 92, 8, C_CYAN);
  float lx = scan >= 0 ? 120 : (ph < 7500 ? (((ph / 1500) % 2) ? 164 : 80) : 120);
  irisMini(122, 26, 13, lx, scan >= 0 ? 44 + scan * 150 : (ph > 7500 && ph < 10500 ? 50 : 90));
}
