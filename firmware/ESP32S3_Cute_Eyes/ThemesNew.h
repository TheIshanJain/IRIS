/*
 * ThemesNew.h - four more expression themes (IRIS 2.3), 8 expressions each:
 *
 *   Retro Pixel   chunky 8-bit eyes on a CRT with scanlines
 *   Maker Lab     electronics moods: debugging, compiling, short circuit, eureka...
 *   Kawaii        extra-cute: sparkly, UwU, pleading, smug, >_< ...
 *   Synthwave     80s neon: sunset eyes, laser scan, cassette reels, equalizer...
 *
 * Included by Themes.h (uses its colours and helpers). Eyes.h is untouched.
 */
#pragma once

// ---------------------------------------------------------------------------
//  Shared helpers
// ---------------------------------------------------------------------------

// Draw a tiny bitmap made of strings ('X' = pixel) as big square "pixels", centred on cx, cy
void pixelArt(int cx, int cy, const char *const *rows, int nRows, int px, uint16_t col) {
  int nCols = strlen(rows[0]);
  int x0 = cx - nCols * px / 2, y0 = cy - nRows * px / 2;
  for (int r = 0; r < nRows; r++)
    for (int c = 0; c < nCols; c++)
      if (rows[r][c] == 'X') gfx->fillRect(x0 + c * px, y0 + r * px, px - 1, px - 1, col);
}

// CRT feel: dark scanlines across the whole screen
void scanlines() {
  for (int y = 0; y < 240; y += 3) gfx->drawFastHLine(0, y, 240, C_BLACK);
}

const uint16_t R_GREEN   = MK_RGB(150, 255, 90);     // retro phosphor green
const uint16_t R_GREEN_D = MK_RGB(30, 70, 20);
const uint16_t R_AMBER   = MK_RGB(255, 176, 0);
const uint16_t R_RED     = MK_RGB(255, 70, 60);
const uint16_t M_ORANGE  = MK_RGB(255, 150, 30);
const uint16_t M_PCB     = MK_RGB(10, 70, 35);
const uint16_t K_PINK    = MK_RGB(255, 150, 200);
const uint16_t K_LILAC   = MK_RGB(200, 160, 255);
const uint16_t S_MAGENTA = MK_RGB(255, 40, 200);
const uint16_t S_TEAL    = MK_RGB(0, 240, 230);
const uint16_t S_PURPLE  = MK_RGB(80, 20, 120);
const uint16_t S_SUN1    = MK_RGB(255, 210, 60);
const uint16_t S_SUN2    = MK_RGB(255, 60, 140);

// =====================================================================
//                         RETRO PIXEL
// =====================================================================
static const char *const RP_EYE[] = { ".XXXX.", "XXXXXX", "XXXXXX", "XXXXXX", "XXXXXX", ".XXXX." };
static const char *const RP_SHUT[] = { "XXXXXX" };
static const char *const RP_HAPPY[] = { "..XX..", ".XXXX.", "XX..XX", "X....X" };
static const char *const RP_HEART[] = { ".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..." };
static const char *const RP_X[] = { "X...X", ".X.X.", "..X..", ".X.X.", "X...X" };
static const char *const RP_HALF[] = { "XXXXXX", "XXXXXX", ".XXXX." };
static const char *const RP_Z[] = { "XXX", "..X", ".X.", "X..", "XXX" };
static const char *const RP_BIG[] = { "XXXXXXX", "X.....X", "X.....X", "X.....X", "X.....X", "X.....X", "XXXXXXX" };

void xRetroNeutral(uint32_t t) {
  bool shut = blinking(t, 2600, 180);
  int look = ((t / 1500) % 3) - 1;                     // glance left / centre / right
  for (int c : { EYE_LX, EYE_RX }) {
    if (shut) pixelArt(c, EYE_Y + 8, RP_SHUT, 1, 9, R_GREEN);
    else pixelArt(c + look * 6, EYE_Y, RP_EYE, 6, 9, R_GREEN);
  }
  scanlines();
}

void xRetroHappy(uint32_t t) {
  int b = ((t / 250) % 2) ? -4 : 0;                    // 2-frame bounce, like an old game
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c, EYE_Y + b, RP_HAPPY, 4, 10, R_GREEN);
  pixelArt(EYE_LX - 18, EYE_Y + 40 + b, RP_SHUT, 1, 6, R_RED);
  pixelArt(EYE_RX + 18, EYE_Y + 40 + b, RP_SHUT, 1, 6, R_RED);
  scanlines();
}

void xRetroLove(uint32_t t) {
  int px = ((t / 300) % 2) ? 10 : 8;                   // pulsing pixel hearts
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c, EYE_Y, RP_HEART, 6, px, R_RED);
  if ((t / 400) % 3 == 0) gfx->fillRect(MID_X - 4, 44, 8, 8, R_RED);
  scanlines();
}

void xRetroAngry(uint32_t t) {
  int j = ((t / 90) % 2) ? 2 : -2;                     // shaking with rage
  for (int i = 0; i < 6; i++) {                        // stepped "pixel" brows
    gfx->fillRect(EYE_LX - 30 + i * 10 + j, EYE_Y - 52 + i * 4, 10, 8, R_RED);
    gfx->fillRect(EYE_RX + 20 - i * 10 + j, EYE_Y - 52 + i * 4, 10, 8, R_RED);
  }
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c + j, EYE_Y + 6, RP_HALF, 3, 10, R_RED);
  scanlines();
}

void xRetroSad(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c, EYE_Y + 6, RP_HALF, 3, 9, R_GREEN);
  int ty = EYE_Y + 24 + (t / 60) % 60;                 // a square tear falling in steps
  gfx->fillRect(EYE_LX + 14, ty - ty % 6, 8, 8, C_TEAR);
  for (int i = 0; i < 6; i++) gfx->fillRect(EYE_LX - 26 + i * 9, EYE_Y - 34 - (i < 3 ? 0 : i - 2) * 3, 8, 5, R_GREEN_D);
  scanlines();
}

void xRetroKO(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c, EYE_Y, RP_X, 5, 10, R_GREEN);
  int k = (t / 200) % 4;                               // little stars orbiting the head
  for (int i = 0; i < 3; i++) {
    float a = (i * 120 + k * 30) * DEG_TO_RAD;
    gfx->fillRect(MID_X + cosf(a) * 60 - 4, 52 + sinf(a) * 12 - 4, 8, 8, R_AMBER);
  }
  scanlines();
}

void xRetroSleepy(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) pixelArt(c, EYE_Y + 10, RP_SHUT, 1, 9, R_GREEN);
  for (int i = 0; i < 3; i++) {                        // Zzz rising in steps
    int ph = (t / 120 + i * 12) % 36;
    pixelArt(EYE_RX + 24 + ph, EYE_Y - 30 - ph * 2, RP_Z, 5, 3 + i, R_GREEN);
  }
  scanlines();
}

void xRetroWow(uint32_t t) {
  int look = ((t / 700) % 2) ? 6 : -6;
  for (int c : { EYE_LX, EYE_RX }) {
    pixelArt(c, EYE_Y, RP_BIG, 7, 8, R_GREEN);
    gfx->fillRect(c - 8 + look, EYE_Y - 8, 16, 16, R_GREEN);
  }
  if ((t / 250) % 2) {                                 // flashing "!"
    gfx->fillRect(MID_X - 4, 40, 8, 22, R_AMBER);
    gfx->fillRect(MID_X - 4, 66, 8, 8, R_AMBER);
  }
  scanlines();
}

// =====================================================================
//                         MAKER LAB
// =====================================================================

void makerEye(int c, int y, float px, float py, uint16_t col) {
  gfx->fillCircle(c, y, 28, col);
  gfx->fillCircle(c + px, y + py, 14, C_BLACK);
  gfx->fillCircle(c + px - 5, y + py - 5, 4, C_WHITE);
}

void xDebugging(uint32_t t) {
  float sweep = sinf(t * 0.003f) * 10;
  makerEye(EYE_LX, EYE_Y, sweep, 4, C_CYAN);
  makerEye(EYE_RX, EYE_Y, sweep, 4, C_CYAN);
  int gx = EYE_RX + (int)sweep;                         // magnifying glass over the right eye
  ringEye(gx, EYE_Y, 40, 33, C_GOLD);
  thickLine(gx + 28, EYE_Y + 28, gx + 50, EYE_Y + 50, 9, C_GOLD);
  // a tiny "bug" crawling under the eyes
  int bx = 70 + (t / 25) % 100, by = 178;
  gfx->fillEllipse(bx, by, 7, 5, T_GREEN);
  for (int i = -1; i <= 1; i++) {
    gfx->drawLine(bx + i * 4, by, bx + i * 5, by - 8, T_GREEN);
    gfx->drawLine(bx + i * 4, by, bx + i * 5, by + 8, T_GREEN);
  }
}

void xCompiling(uint32_t t) {
  makerEye(EYE_LX, EYE_Y - 6, 0, 10, C_CYAN);           // looking down at the progress bar
  makerEye(EYE_RX, EYE_Y - 6, 0, 10, C_CYAN);
  int p = (t / 30) % 120;
  gfx->drawRoundRect(60, 166, 120, 16, 6, C_CYAN);
  gfx->fillRoundRect(63, 169, min(p, 114), 10, 4, T_GREEN);
  for (int i = 0; i < 3; i++)
    if ((t / 300) % 4 > i) gfx->fillCircle(108 + i * 12, 198, 3, C_LABEL);
}

void xOverheating(uint32_t t) {
  float wob = sinf(t * 0.02f) * 2;
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y + wob, 28, T_RED);
    gfx->fillRect(c - 30, EYE_Y - 30 + wob, 60, 18, C_BLACK);    // droopy, tired lids
  }
  for (int i = 0; i < 3; i++) {                        // heat waves rising
    int y = 70 - (int)((t / 18 + i * 20) % 50);
    for (int x = 84 + i * 26; x < 100 + i * 26; x += 2)
      gfx->fillCircle(x, y + sinf(x * 0.5f + t * 0.01f) * 3, 1, T_ORANGE);
  }
  drop(EYE_RX + 40, EYE_Y - 20 + (t / 40) % 30, 5, C_TEAR);
}

void xShortCircuit(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) {                   // zig-zag eyes
    for (int i = 0; i < 4; i++)
      thickLine(c - 24 + i * 12, EYE_Y + ((i % 2) ? 10 : -10), c - 12 + i * 12, EYE_Y + ((i % 2) ? -10 : 10), 6, T_YELLOW);
  }
  if ((t / 80) % 3 != 0) {                             // sparks
    for (int k = 0; k < 6; k++) {
      int x = random(40, 200), y = random(40, 200);
      if (abs(x - MID_X) < 20 && abs(y - EYE_Y) < 20) continue;
      sparkle(x, y, random(4, 9), (k % 2) ? C_WHITE : T_YELLOW);
    }
  }
  if ((t / 600) % 2) gfx->fillTriangle(MID_X, 150, MID_X - 10, 176, MID_X + 4, 172, T_YELLOW);
}

void xEureka(uint32_t t) {
  float k = fabsf(sinf(t * 0.004f));
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y + 6, 26, C_CYAN);
    gfx->fillCircle(c, EYE_Y + 6, 12, C_BLACK);
    sparkle(c + 12, EYE_Y - 6, 7, C_WHITE);
  }
  // light bulb above, glowing
  uint16_t glow = scaled(255, 230, 120, 0.5f + k * 0.5f);
  gfx->fillCircle(MID_X, 50, 17 + (int)(k * 3), scaled(90, 80, 20, k));
  gfx->fillCircle(MID_X, 50, 14, glow);
  gfx->fillRect(MID_X - 7, 64, 14, 10, C_LABEL);
  for (int a = 200; a <= 340; a += 35) {
    float r = a * DEG_TO_RAD;
    thickLine(MID_X + cosf(r) * 24, 50 + sinf(r) * 24, MID_X + cosf(r) * (30 + k * 4), 50 + sinf(r) * (30 + k * 4), 3, glow);
  }
}

void xScopeEyes(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y, 32, MK_RGB(10, 30, 20));
    gfx->drawCircle(c, EYE_Y, 32, T_GREEN);
    gfx->drawFastHLine(c - 28, EYE_Y, 56, MK_RGB(20, 70, 40));
    gfx->drawFastVLine(c, EYE_Y - 28, 56, MK_RGB(20, 70, 40));
    int lastY = EYE_Y;
    for (int x = -26; x <= 26; x += 2) {               // a moving sine trace in each "scope"
      float ph = x * 0.25f + t * 0.008f + (c == EYE_RX ? 1.6f : 0);
      int y = EYE_Y + (int)(sinf(ph) * 14);
      if (x > -26) gfx->drawLine(c + x - 2, lastY, c + x, y, T_GREEN);
      lastY = y;
    }
  }
}

void xLedBlink(uint32_t t) {
  bool leftOn = (t / 400) % 2;
  int cs[2] = { EYE_LX, EYE_RX };
  for (int i = 0; i < 2; i++) {
    int c = cs[i];
    bool on = (i == 0) == leftOn;
    uint16_t body = on ? T_RED : MK_RGB(70, 10, 15);
    if (on) gfx->fillCircle(c, EYE_Y - 4, 36, MK_RGB(60, 0, 10));   // glow
    gfx->fillRoundRect(c - 20, EYE_Y - 30, 40, 50, 20, body);       // LED dome
    gfx->fillRect(c - 24, EYE_Y + 18, 48, 6, body);                  // rim
    gfx->fillRect(c - 10, EYE_Y + 24, 4, 34, C_LABEL);               // legs
    gfx->fillRect(c + 6, EYE_Y + 24, 4, 26, C_LABEL);
    if (on) gfx->fillCircle(c - 8, EYE_Y - 16, 5, C_WHITE);
  }
}

void xLowVoltage(uint32_t t) {
  bool flick = random(10) == 0;                        // brown-out flicker
  float k = flick ? 0.15f : 0.45f + sinf(t * 0.002f) * 0.1f;
  uint16_t col = scaled(70, 225, 255, k);
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y + 10, 24, col);
    gfx->fillRect(c - 26, EYE_Y - 16, 52, 18, C_BLACK);
  }
  battery(96, 168, 0, C_LABEL, T_RED);                 // empty battery
}

// =====================================================================
//                         KAWAII
// =====================================================================

void kawaiiEye(int c, int y, int r, uint16_t iris) {
  gfx->fillCircle(c, y, r, iris);
  gfx->fillCircle(c, y + 3, r - 8, C_BLACK);
  gfx->fillCircle(c - r / 3, y - r / 3, r / 4, C_WHITE);
  gfx->fillCircle(c + r / 4, y + r / 4, r / 8 + 1, C_WHITE);
}

void xSparkly(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) kawaiiEye(c, EYE_Y, 32, K_LILAC);
  int ph = (t / 150) % 8;
  sparkle(EYE_LX + 10, EYE_Y - 10, 4 + (ph % 4), C_WHITE);
  sparkle(EYE_RX + 10, EYE_Y - 10, 4 + ((ph + 2) % 4), C_WHITE);
  sparkle(40 + (t / 30) % 20, 50, 6, K_PINK);
  sparkle(200 - (t / 40) % 20, 60, 5, C_GOLD);
  blush(EYE_LX - 8, EYE_Y + 40, C_BLUSH_BG);
  blush(EYE_RX + 8, EYE_Y + 40, C_BLUSH_BG);
}

void xUwu(uint32_t t) {
  float b = sinf(t * 0.005f) * 3;
  for (int c : { EYE_LX, EYE_RX }) roundArc(c, EYE_Y - 4 + b, 22, 8, 20, 160, K_PINK);   // "u" eyes
  roundArc(MID_X - 8, EYE_Y + 30 + b, 8, 4, 10, 170, K_PINK);                             // little "w" mouth
  roundArc(MID_X + 8, EYE_Y + 30 + b, 8, 4, 10, 170, K_PINK);
  for (int c : { EYE_LX - 14, EYE_RX + 14 })
    for (int i = 0; i < 3; i++) thickLine(c - 10 + i * 8, EYE_Y + 36 + b, c - 14 + i * 8, EYE_Y + 44 + b, 2, K_PINK);
}

void xStarry(uint32_t t) {
  float r = 30 + sinf(t * 0.006f) * 4;
  for (int c : { EYE_LX, EYE_RX }) {
    star5(c, EYE_Y, r, C_GOLD);
    star5(c, EYE_Y, r * 0.45f, C_WHITE);
  }
  if ((t / 200) % 2) sparkle(MID_X, 60, 8, C_GOLD);
}

void xPleading(uint32_t t) {
  float wob = sinf(t * 0.02f) * 1.5f;                 // trembling
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y + 4, 34, C_CYAN);
    gfx->fillCircle(c, EYE_Y + 8, 24, C_BLACK);
    gfx->fillCircle(c - 10 + wob, EYE_Y - 6, 9, C_WHITE);
    gfx->fillCircle(c + 10 + wob, EYE_Y + 14, 4, C_WHITE);
    gfx->fillCircle(c + wob, EYE_Y + 20, 3, C_WHITE);
    // welling tears along the lower edge
    gfx->fillEllipse(c, EYE_Y + 34, 22, 5, C_TEAR);
  }
  roundArc(MID_X, 186, 10, 3, 200, 340, C_CYAN);      // wobbly little frown
}

void xSmug(uint32_t t) {
  int look = (t / 2000) % 2 ? 8 : -8;
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y, 26, C_CYAN);
    gfx->fillCircle(c + look, EYE_Y + 6, 10, C_BLACK);
    gfx->fillRect(c - 28, EYE_Y - 28, 56, 22, C_BLACK);          // heavy, half-shut lids
    thickLine(c - 26, EYE_Y - 6, c + 26, EYE_Y - 6, 4, C_CYAN);
  }
  thickLine(EYE_RX - 24, EYE_Y - 44, EYE_RX + 22, EYE_Y - 52, 5, C_CYAN);   // one raised brow
  roundArc(MID_X + 14, EYE_Y + 22, 18, 4, 30, 120, C_CYAN);               // sideways smirk
}

void xSqueeze(uint32_t t) {
  float s = 1.0f + fabsf(sinf(t * 0.008f)) * 0.15f;
  thickLine(EYE_LX - 20 * s, EYE_Y - 18, EYE_LX + 16, EYE_Y, 7, C_CYAN);   // ">"
  thickLine(EYE_LX + 16, EYE_Y, EYE_LX - 20 * s, EYE_Y + 18, 7, C_CYAN);
  thickLine(EYE_RX + 20 * s, EYE_Y - 18, EYE_RX - 16, EYE_Y, 7, C_CYAN);   // "<"
  thickLine(EYE_RX - 16, EYE_Y, EYE_RX + 20 * s, EYE_Y + 18, 7, C_CYAN);
  thickLine(MID_X - 14, EYE_Y + 34, MID_X + 14, EYE_Y + 34, 4, C_CYAN);   // "_"
  for (int c : { EYE_LX - 18, EYE_RX + 18 })
    for (int i = 0; i < 3; i++) thickLine(c - 8 + i * 7, EYE_Y + 28, c - 11 + i * 7, EYE_Y + 36, 2, C_PINK);
}

void xHeartPop(uint32_t t) {
  for (int i = 0; i < 2; i++) {
    int c = i ? EYE_RX : EYE_LX;
    float ph = t * 0.008f + i * 1.2f;
    float s = 24 + fabsf(sinf(ph)) * 8;
    heartShape(c, EYE_Y + sinf(ph) * 4, s, C_PINK);
    gfx->fillCircle(c - s * 0.4f, EYE_Y - s * 0.3f, 4, C_WHITE);
  }
  int hy = 200 - (t / 20) % 160;                       // a small heart floating up
  heartShape(MID_X + sinf(t * 0.005f) * 10, hy, 8, K_PINK);
}

void xSleepyBubble(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) roundArc(c, EYE_Y - 10, 20, 6, 30, 150, K_LILAC);   // peaceful closed eyes
  float g = (t % 3000) / 3000.0f;                      // bubble grows, then pops
  if (g < 0.9f) {
    int r = 4 + (int)(g * 18);
    gfx->drawCircle(MID_X + 20, EYE_Y + 40, r, C_TEAR);
    gfx->fillCircle(MID_X + 20 - r / 3, EYE_Y + 40 - r / 3, max(1, r / 5), C_WHITE);
  } else {
    sparkle(MID_X + 20, EYE_Y + 40, 10, C_TEAR);
  }
  blush(EYE_LX - 6, EYE_Y + 24, C_BLUSH_BG);
  blush(EYE_RX + 6, EYE_Y + 24, C_BLUSH_BG);
}

// =====================================================================
//                         SYNTHWAVE
// =====================================================================

// The classic striped retro sun, used as an eye
void synthSun(int c, int y, int r, uint32_t t) {
  for (int dy = -r; dy <= r; dy++) {
    float k = (dy + r) / (2.0f * r);
    int half = (int)sqrtf((float)(r * r - dy * dy));
    uint8_t rr = 255, gg = (uint8_t)(210 - k * 160), bb = (uint8_t)(60 + k * 90);
    gfx->drawFastHLine(c - half, y + dy, half * 2, MK_RGB(rr, gg, bb));
  }
  int shift = (t / 60) % 8;                            // scrolling cut-out stripes
  for (int i = 0; i < 5; i++) {
    int sy = y + 2 + i * 8 + shift;
    if (sy < y + r) gfx->fillRect(c - r, sy, r * 2 + 1, 2 + i / 2, C_BLACK);
  }
}

void synthGrid(uint32_t t) {
  int off = (t / 40) % 12;
  for (int y = 168; y < 240; y += 12) gfx->drawFastHLine(0, y + off * (y - 160) / 80, 240, S_PURPLE);
  for (int i = -6; i <= 6; i++) gfx->drawLine(MID_X + i * 12, 168, MID_X + i * 60, 240, S_PURPLE);
  gfx->drawFastHLine(0, 166, 240, S_MAGENTA);
}

void xSunsetEyes(uint32_t t) {
  synthGrid(t);
  synthSun(EYE_LX, EYE_Y, 30, t);
  synthSun(EYE_RX, EYE_Y, 30, t);
}

void xNeonGrid(uint32_t t) {
  synthGrid(t);
  bool shut = blinking(t, 3000, 150);
  for (int c : { EYE_LX, EYE_RX }) {
    if (shut) { thickLine(c - 24, EYE_Y, c + 24, EYE_Y, 4, S_TEAL); continue; }
    gfx->drawRoundRect(c - 26, EYE_Y - 30, 52, 60, 22, S_TEAL);
    gfx->drawRoundRect(c - 25, EYE_Y - 29, 50, 58, 21, S_TEAL);
    gfx->fillCircle(c + sinf(t * 0.002f) * 8, EYE_Y, 9, S_MAGENTA);
  }
}

void xLaser(uint32_t t) {
  float sweep = sinf(t * 0.004f);
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillCircle(c, EYE_Y, 26, MK_RGB(40, 0, 30));
    gfx->fillCircle(c, EYE_Y, 12, T_RED);
    gfx->fillCircle(c, EYE_Y, 5, C_WHITE);
    int tx = MID_X + (int)(sweep * 110), ty = 228;
    gfx->drawLine(c, EYE_Y, tx, ty, T_RED);
    gfx->drawLine(c + 1, EYE_Y, tx + 1, ty, T_RED);
  }
  gfx->fillCircle(MID_X + (int)(sweep * 110), 228, 4, C_WHITE);
}

void xVapor(uint32_t t) {
  int off = ((t / 90) % 10 == 0) ? 8 : 3;              // chromatic aberration, sometimes jumpy
  for (int c : { EYE_LX, EYE_RX }) {
    gfx->fillRoundRect(c - 24 - off, EYE_Y - 30, 48, 60, 20, S_MAGENTA);
    gfx->fillRoundRect(c - 24 + off, EYE_Y - 30, 48, 60, 20, S_TEAL);
    gfx->fillRoundRect(c - 24, EYE_Y - 30, 48, 60, 20, C_WHITE);
  }
  for (int i = 0; i < 4; i++) gfx->drawFastHLine(0, (t / 7 + i * 60) % 240, 240, MK_RGB(40, 10, 50));
}

void xCassette(uint32_t t) {
  gfx->drawRoundRect(22, 64, 196, 104, 10, S_TEAL);
  gfx->drawRoundRect(56, 150, 128, 18, 4, S_TEAL);
  for (int i = 0; i < 2; i++) {
    int c = i ? EYE_RX : EYE_LX;
    gfx->fillCircle(c, EYE_Y, 28, S_MAGENTA);
    gfx->fillCircle(c, EYE_Y, 12, C_BLACK);
    float a = t * 0.006f;                              // spinning reel teeth
    for (int k = 0; k < 6; k++) {
      float r = a + k * PI / 3;
      gfx->fillCircle(c + cosf(r) * 9, EYE_Y + sinf(r) * 9, 2, S_MAGENTA);
    }
  }
  gfx->drawLine(EYE_LX, EYE_Y + 28, EYE_RX, EYE_Y + 28, C_LABEL);   // the tape
}

void xEqualizer(uint32_t t) {
  for (int e = 0; e < 2; e++) {
    int c = e ? EYE_RX : EYE_LX;
    for (int b = 0; b < 5; b++) {
      float v = fabsf(sinf(t * 0.006f * (1 + b * 0.37f) + e + b));
      int h = 10 + (int)(v * 48);
      uint16_t col = hsv565(280 + b * 18, 220, 255);
      gfx->fillRoundRect(c - 28 + b * 12, EYE_Y + 28 - h, 9, h, 3, col);
    }
  }
}

void xNightDrive(uint32_t t) {
  for (int c : { EYE_LX, EYE_RX }) {                   // headlight eyes
    gfx->fillCircle(c, EYE_Y - 10, 34, MK_RGB(40, 36, 10));
    gfx->fillCircle(c, EYE_Y - 10, 22, S_SUN1);
    gfx->fillCircle(c, EYE_Y - 10, 12, C_WHITE);
  }
  gfx->fillTriangle(MID_X - 20, 150, MID_X + 20, 150, MID_X + 90, 240, MK_RGB(25, 25, 35));
  gfx->fillTriangle(MID_X - 20, 150, MID_X - 90, 240, MID_X + 90, 240, MK_RGB(25, 25, 35));
  int ph = (t / 30) % 30;                              // road stripes rushing past
  for (int k = 0; k < 3; k++) {
    int y = 152 + ((ph + k * 30) % 90);
    int w = 2 + (y - 150) / 12;
    gfx->fillRect(MID_X - w / 2, y, w, 4 + (y - 150) / 10, S_SUN1);
  }
}

void xNeonHeart(uint32_t t) {
  float s = 26 + sinf(t * 0.008f) * 4;
  for (int c : { EYE_LX, EYE_RX }) {
    heartShape(c, EYE_Y, s + 4, S_MAGENTA);
    heartShape(c, EYE_Y, s, C_BLACK);
    heartShape(c, EYE_Y, s - 6, MK_RGB(90, 0, 60));
  }
  synthGrid(t);
}
