/*
 * Music.h - IRIS vibes along when music plays on the phone (IRIS 2.3).
 *
 *   - Whatever expression is showing gets a pair of headphones, styled for the selected
 *     eye theme (pixel ones for Retro, neon for Synthwave, ear defenders for Maker Lab...).
 *   - The face bobs and sways to the beat. The app sends a "beat" each time it hears one
 *     (if "Dance to the beat" is on); without beats IRIS grooves at a steady ~110 BPM.
 *   - No song title, no progress bar.
 */
#pragma once

class MusicVibe {
public:
  void setPlaying(bool on) {
    if (on == _on) return;
    _on = on;
    _beats = 0;
    Log.printf("[Music] %s\n", on ? "Playing - headphones on" : "Stopped");
  }
  bool playing() const { return _on; }

  void beat() {                                   // one beat heard by the phone
    uint32_t now = millis();
    uint32_t gap = now - _lastBeat;
    if (_lastBeat && gap > 250 && gap < 1500) _period = (_period * 3 + gap) / 4;   // follow the tempo
    _lastBeat = now;
    _beats++;
  }

  // Shift the picture on the canvas to the beat, then put the headphones on
  void apply(int theme, uint32_t now) {
    if (!_on) return;
    float bounce, sway;
    bool live = _beats > 0 && now - _lastBeat < 2500;
    if (live) {
      float k = (now - _lastBeat) / (float)_period;   // 0 right on the beat
      bounce = -10.0f * expf(-k * 5.0f);             // a quick nod up on each beat
      sway = sinf((now % (2 * _period)) / (float)_period * PI) * 5.0f;
    } else {
      float ph = now / 545.0f * PI;                  // ~110 BPM groove
      bounce = -fabsf(sinf(ph)) * 6.0f;
      sway = sinf(ph * 0.5f) * 5.0f;
    }
    shift((int)sway, (int)bounce);
    headphones(theme, (int)sway, (int)bounce, now);
  }

private:
  // Move the whole canvas picture by dx, dy (the empty edge becomes black)
  void shift(int dx, int dy) {
    uint16_t *fb = gfx->getFramebuffer();
    if (!fb || (dx == 0 && dy == 0)) return;
    const int W = 240, H = 240;
    if (dy < 0) {                                    // up
      memmove(fb, fb + (-dy) * W, (H + dy) * W * 2);
      memset(fb + (H + dy) * W, 0, (-dy) * W * 2);
    } else if (dy > 0) {
      memmove(fb + dy * W, fb, (H - dy) * W * 2);
      memset(fb, 0, dy * W * 2);
    }
    if (dx != 0) {
      int a = abs(dx);
      for (int y = 0; y < H; y++) {
        uint16_t *row = fb + y * W;
        if (dx > 0) {
          memmove(row + a, row, (W - a) * 2);
          memset(row, 0, a * 2);
        } else {
          memmove(row, row + a, (W - a) * 2);
          memset(row + W - a, 0, a * 2);
        }
      }
    }
  }

  void cups(int dx, int dy, int w, int h, int r, uint16_t col, uint16_t inner) {
    gfx->fillRoundRect(14 + dx, 82 + dy, w, h, r, col);
    gfx->fillRoundRect(226 - w + dx, 82 + dy, w, h, r, col);
    gfx->fillRoundRect(18 + dx, 90 + dy, w - 8, h - 16, r / 2, inner);
    gfx->fillRoundRect(230 - w + dx, 90 + dy, w - 8, h - 16, r / 2, inner);
  }

  void band(int dx, int dy, int thick, uint16_t col) {
    gfx->fillArc(MID_X + dx, 116 + dy, 104, 104 - thick, 196, 344, col);
  }

  void headphones(int theme, int dx, int dy, uint32_t now) {
    switch (theme) {
      case TH_RETRO:                                 // chunky pixel headphones
        for (int i = 0; i < 9; i++) {
          int x = 30 + i * 20, y = 40 - (i < 4 ? i : 8 - i) * 6;
          gfx->fillRect(x + dx, y + dy, 18, 10, R_GREEN);
        }
        gfx->fillRect(12 + dx, 84 + dy, 24, 48, R_GREEN);
        gfx->fillRect(204 + dx, 84 + dy, 24, 48, R_GREEN);
        gfx->fillRect(18 + dx, 92 + dy, 12, 32, R_GREEN_D);
        gfx->fillRect(210 + dx, 92 + dy, 12, 32, R_GREEN_D);
        break;
      case TH_MAKER:                                 // orange ear defenders
        band(dx, dy, 12, M_ORANGE);
        cups(dx, dy, 30, 58, 10, M_ORANGE, MK_RGB(40, 40, 46));
        break;
      case TH_KAWAII:                                // pastel with cat ears and a heart
        band(dx, dy, 9, K_PINK);
        gfx->fillTriangle(64 + dx, 34 + dy, 80 + dx, 6 + dy, 96 + dx, 30 + dy, K_PINK);
        gfx->fillTriangle(144 + dx, 30 + dy, 160 + dx, 6 + dy, 176 + dx, 34 + dy, K_PINK);
        cups(dx, dy, 26, 50, 13, K_PINK, C_WHITE);
        heartShape(27 + dx, 107 + dy, 6, C_PINK);
        heartShape(213 + dx, 107 + dy, 6, C_PINK);
        break;
      case TH_SYNTH: {                               // neon, colour-shifting
        uint16_t c1 = hsv565((now / 10) % 360, 255, 255), c2 = hsv565((now / 10 + 180) % 360, 255, 255);
        band(dx, dy, 5, c1);
        gfx->drawRoundRect(14 + dx, 82 + dy, 26, 52, 10, c2);
        gfx->drawRoundRect(15 + dx, 83 + dy, 24, 50, 9, c2);
        gfx->drawRoundRect(200 + dx, 82 + dy, 26, 52, 10, c2);
        gfx->drawRoundRect(201 + dx, 83 + dy, 24, 50, 9, c2);
        break;
      }
      case TH_ANIMATED: {                            // rainbow band
        for (int i = 0; i < 6; i++)
          gfx->fillArc(MID_X + dx, 116 + dy, 104 - i * 2, 102 - i * 2, 196, 344, hsv565((now / 8 + i * 40) % 360, 230, 255));
        cups(dx, dy, 26, 52, 12, MK_RGB(50, 50, 70), hsv565((now / 8) % 360, 200, 200));
        break;
      }
      case TH_SPECIAL:                               // sleek black with cyan accents
        band(dx, dy, 8, MK_RGB(40, 44, 56));
        cups(dx, dy, 28, 54, 8, MK_RGB(40, 44, 56), MK_RGB(10, 12, 16));
        gfx->fillRect(24 + dx, 100 + dy, 6, 20, C_CYAN);
        gfx->fillRect(210 + dx, 100 + dy, 6, 20, C_CYAN);
        break;
      case TH_PLAYFUL:                               // pink and white, cute
        band(dx, dy, 9, C_WHITE);
        cups(dx, dy, 26, 50, 13, C_PINK, MK_RGB(255, 170, 200));
        break;
      default:                                       // Basic: classic white + cyan
        band(dx, dy, 9, MK_RGB(220, 225, 235));
        cups(dx, dy, 26, 52, 12, MK_RGB(220, 225, 235), C_CYAN);
        break;
    }
    // a little note floating up now and then
    uint32_t np = now % 2400;
    if (np < 1600) {
      int nx = 206 - (int)(np / 60), ny = 60 - (int)(np / 40);
      gfx->fillCircle(nx + dx, ny + dy, 4, C_GOLD);
      gfx->drawFastVLine(nx + 3 + dx, ny - 12 + dy, 12, C_GOLD);
      gfx->drawLine(nx + 3 + dx, ny - 12 + dy, nx + 9 + dx, ny - 8 + dy, C_GOLD);
    }
  }

  bool     _on = false;
  uint32_t _lastBeat = 0, _period = 545, _beats = 0;
};

MusicVibe music;
