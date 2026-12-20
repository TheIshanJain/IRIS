/*
 * Bambu.h - "Bambu monitor": your 3D printers on IRIS (IRIS 2.3).
 *
 * The phone app talks to the printers on your Wi-Fi (up to 10) and sends IRIS
 * a small status for each one over Bluetooth, plus the job's preview picture.
 *
 *   {"cmd":"bambu_list","printers":["Lab X1C","Garage A1",...]}     names, in order
 *   {"cmd":"bambu","i":0,"on":true,"st":"RUNNING","pct":42,"rem":75,
 *    "lay":120,"tl":300,"nz":219,"nzt":220,"bd":60,"bdt":60,"spd":2,"job":"Gearbox"}
 *   {"cmd":"bambu_img_begin","i":0,"size":18432} + raw chunks + {"cmd":"bambu_img_end"}
 *   {"cmd":"bambu_img_clear","i":0}
 *   {"cmd":"bambu_alert","i":0,"kind":"done"|"failed"}               pop-up on IRIS
 *
 * The screen (from the BOOT menu): printer name (big), the job's picture, a progress
 * ring, time left + finish time, and the printer's state. Flick to change printer,
 * press for details (layers, temperatures, speed), press twice to leave.
 */
#pragma once

#define BAMBU_MAX 10
#define BAMBU_IMG 96                                        // preview picture: 96 x 96, RGB565

const uint16_t BB_GREEN  = MK_RGB(40, 200, 100);
const uint16_t BB_DGREEN = MK_RGB(10, 50, 28);
const uint16_t BB_AMBER  = MK_RGB(255, 180, 40);
const uint16_t BB_RED    = MK_RGB(255, 70, 80);
const uint16_t BB_BLUE   = MK_RGB(80, 170, 255);
const uint16_t BB_GREY   = MK_RGB(120, 126, 140);

// Our own little printer icon: a frame, a print head with a nozzle, and a part growing on the bed.
// fill = 0..1 how tall the part is; nozzleX = -1..1 where the head is.
void printerIcon(int x, int y, int r, uint16_t c, float fill = 0.6f, float nozzleX = 0) {
  int w = r * 2, h = r * 2;
  int x0 = x - r, y0 = y - r;
  int t = max(2, r / 7);
  gfx->fillRoundRect(x0, y0, w, t, t / 2, c);                     // top
  gfx->fillRoundRect(x0, y0, t, h, t / 2, c);                     // left post
  gfx->fillRoundRect(x0 + w - t, y0, t, h, t / 2, c);             // right post
  gfx->fillRoundRect(x0 - t / 2, y0 + h - t, w + t, t, t / 2, c); // base
  int railY = y0 + r * 2 / 3;
  gfx->drawFastHLine(x0 + t, railY, w - 2 * t, c);                // rail
  int hx = x + (int)(nozzleX * (r - 2 * t - r / 4));
  gfx->fillRoundRect(hx - r / 4, railY - r / 6, r / 2, r / 3 + 1, 2, c);     // print head
  gfx->fillTriangle(hx - r / 8, railY + r / 6, hx + r / 8, railY + r / 6, hx, railY + r / 3, c);   // nozzle
  int bedY = y0 + h - t - 1;
  gfx->fillRect(x - r / 2, bedY - 1, r, 2, c);                    // bed
  int ph = (int)((r * 0.75f) * constrain(fill, 0.0f, 1.0f));      // the part
  for (int k = 0; k < ph; k += 3) gfx->fillRect(x - r / 3 + (k % 6 ? 1 : 0), bedY - 2 - k - 2, r * 2 / 3 - (k % 6 ? 2 : 0), 2, c);
}

struct BambuPrinter {
  String   name;
  bool     online = false;
  String   state;                    // IDLE, PREPARE, RUNNING, PAUSE, FINISH, FAILED ...
  int      pct = 0, remain = -1;     // %, minutes
  int      layer = 0, layers = 0;
  int      nozzle = 0, nozzleT = 0, bed = 0, bedT = 0, speed = 0;
  String   job;
  uint32_t updatedAt = 0;
  uint16_t *img = nullptr;           // in PSRAM
  bool     hasImg = false;
};

class BambuMonitor {
public:
  int count() const { return _n; }

  // ---------------------------------------------------------------- from the phone
  void setList(JsonDocument &in) {
    JsonArray a = in["printers"].as<JsonArray>();
    int n = 0;
    for (JsonVariant v : a) {
      if (n >= BAMBU_MAX) break;
      String nm = v.as<String>();
      if (_p[n].name != nm) {                     // a different printer in this slot: forget the old data
        _p[n].state = "";
        _p[n].online = false;
        _p[n].hasImg = false;
        _p[n].updatedAt = 0;
      }
      _p[n].name = nm;
      n++;
    }
    _n = n;
    if (_sel >= _n) _sel = 0;
  }

  void update(JsonDocument &in) {
    int i = in["i"] | -1;
    if (i < 0 || i >= _n) return;
    BambuPrinter &p = _p[i];
    p.online  = in["on"] | false;
    p.state   = in["st"] | "";
    p.pct     = in["pct"] | 0;
    p.remain  = in["rem"] | -1;
    p.layer   = in["lay"] | 0;
    p.layers  = in["tl"] | 0;
    p.nozzle  = in["nz"] | 0;
    p.nozzleT = in["nzt"] | 0;
    p.bed     = in["bd"] | 0;
    p.bedT    = in["bdt"] | 0;
    p.speed   = in["spd"] | 0;
    p.job     = in["job"] | "";
    p.updatedAt = millis();
  }

  // The preview picture arrives on the upload channel (like the photo)
  bool beginImg(int i, size_t size) {
    if (i < 0 || i >= _n || size != BAMBU_IMG * BAMBU_IMG * 2) return false;
    if (!_tmp) _tmp = (uint16_t *)ps_malloc(BAMBU_IMG * BAMBU_IMG * 2);
    if (!_tmp) return false;
    _imgFor = i;
    _got = 0;
    _imgActive = true;
    return true;
  }
  void imgChunk(const uint8_t *d, size_t len) {               // Bluetooth task
    size_t room = BAMBU_IMG * BAMBU_IMG * 2 - _got;
    if (len > room) len = room;
    memcpy((uint8_t *)_tmp + _got, d, len);
    _got += len;
  }
  bool endImg() {
    bool ok = _imgActive && _got == BAMBU_IMG * BAMBU_IMG * 2;
    _imgActive = false;
    if (!ok) return false;
    BambuPrinter &p = _p[_imgFor];
    if (!p.img) p.img = (uint16_t *)ps_malloc(BAMBU_IMG * BAMBU_IMG * 2);
    if (!p.img) return false;
    memcpy(p.img, _tmp, BAMBU_IMG * BAMBU_IMG * 2);
    p.hasImg = true;
    return true;
  }
  void abortImg() { _imgActive = false; }
  bool imgActive() const { return _imgActive; }
  void clearImg(int i) {
    if (i >= 0 && i < _n) _p[i].hasImg = false;
  }

  void alert(int i, const String &kind) {
    if (i < 0 || i >= _n) return;
    _alertFor = i;
    _alertOk = kind != "failed";
    _alertAt = millis();
    _alertUntil = _alertAt + 12000;
    Log.printf("[Bambu] %s: print %s\n", _p[i].name.c_str(), _alertOk ? "done" : "failed");
  }
  bool alertActive(uint32_t now) const { return _alertUntil && (int32_t)(now - _alertUntil) < 0; }
  void dismissAlert() { _alertUntil = 0; }

  // ---------------------------------------------------------------- the screen
  void open() {
    _detail = false;
    _slideAt = millis();
    _slideDir = 0;
  }
  void step(int dir) {
    if (_n < 2) return;
    _sel = (_sel + dir + _n) % _n;
    _slideAt = millis();
    _slideDir = dir;
  }
  void togglePage() { _detail = !_detail; }

  void draw(uint32_t now) {
    if (_n == 0) {
      printerIcon(MID_X, 92, 34, BB_GREEN, 0.5f + 0.3f * sinf(now * 0.002f), sinf(now * 0.003f));
      printCentered("No printers yet", 148, 2, C_WHITE);
      printCentered("Add them in the app:", 174, 1, C_LABEL);
      printCentered("Settings > Bambu monitor", 188, 1, C_LABEL);
      return;
    }
    BambuPrinter &p = _p[_sel];
    float k = constrain((now - _slideAt) / 200.0f, 0.0f, 1.0f);
    int off = (int)((1 - k) * _slideDir * 50);
    bool live = isLive(p, now);
    uint16_t col = stateColour(p, live);

    // progress ring (inside the battery ring)
    gfx->fillArc(MID_X, 120, 110, 104, 0, 360, BB_DGREEN);
    if (live && p.pct > 0) gfx->fillArc(MID_X, 120, 110, 104, 270, 270 + p.pct * 3.6f, col);

    // status chip at the top
    const char *st = stateName(p, live);
    int cw = strlen(st) * 6 + 20;
    gfx->fillRoundRect(MID_X - cw / 2, 28, cw, 15, 7, col);
    printCentered(st, 32, 1, C_BLACK);

    if (_detail) drawDetail(p, live, off);
    else drawMain(p, live, col, off, now);

    // the printer's name: the most important part, big, where the round screen is widest
    String nm = p.name.length() ? p.name : String("Printer ") + (_sel + 1);
    int sz = fitSize(nm, 3, 192);
    if (sz < 2) {                                 // too long even at size 2: shorten it
      sz = 2;
      if (nm.length() > 15) nm = nm.substring(0, 14) + ".";
    }
    printCentered(nm, sz >= 3 ? 150 : 154, sz, C_WHITE);
    // which printer (dots)
    if (_n > 1)
      for (int i = 0; i < _n; i++) {
        int x = MID_X - (_n - 1) * 4 + i * 8;
        if (i == _sel) gfx->fillCircle(x, 214, 3, BB_GREEN);
        else gfx->fillCircle(x, 214, 1, C_LABEL);
      }
  }

  void drawAlert(uint32_t now) {
    BambuPrinter &p = _p[_alertFor];
    uint16_t c = _alertOk ? BB_GREEN : BB_RED;
    float pop = constrain((now - _alertAt) / 250.0f, 0.0f, 1.0f);
    gfx->fillArc(MID_X, 120, 112, 104, 0, 360, c);
    int r = (int)(34 * pop);
    gfx->fillCircle(MID_X, 78, r, c);
    if (pop >= 1) {
      if (_alertOk) {
        thickLine(MID_X - 15, 78, MID_X - 4, 90, 6, C_BLACK);
        thickLine(MID_X - 4, 90, MID_X + 16, 66, 6, C_BLACK);
      } else {
        thickLine(MID_X - 12, 66, MID_X + 12, 90, 6, C_BLACK);
        thickLine(MID_X + 12, 66, MID_X - 12, 90, 6, C_BLACK);
      }
    }
    printCentered(_alertOk ? "Print done!" : "Print failed", 124, 2, c);
    String nm = p.name;
    printCentered(nm, 150, fitSize(nm, 2, 180), C_WHITE);
    if (p.job.length()) {
      String j = p.job.length() > 26 ? p.job.substring(0, 25) + "." : p.job;
      printCentered(j, 176, 1, C_LABEL);
    }
    printCentered("shake / press: close", 200, 1, C_LABEL);
  }

private:
  static bool isLive(const BambuPrinter &p, uint32_t now) {
    return p.online && p.updatedAt && now - p.updatedAt < 120000;
  }
  static bool printing(const BambuPrinter &p) {
    return p.state == "RUNNING" || p.state == "PREPARE" || p.state == "PAUSE" || p.state == "SLICING";
  }
  static uint16_t stateColour(const BambuPrinter &p, bool live) {
    if (!live) return BB_GREY;
    if (p.state == "RUNNING" || p.state == "FINISH") return BB_GREEN;
    if (p.state == "PREPARE" || p.state == "SLICING") return BB_BLUE;
    if (p.state == "PAUSE") return BB_AMBER;
    if (p.state == "FAILED") return BB_RED;
    return BB_GREY;
  }
  static const char *stateName(const BambuPrinter &p, bool live) {
    if (!p.updatedAt) return "No data yet";
    if (!live) return "Offline";
    if (p.state == "RUNNING") return "Printing";
    if (p.state == "PREPARE") return "Preparing";
    if (p.state == "SLICING") return "Slicing";
    if (p.state == "PAUSE") return "Paused";
    if (p.state == "FINISH") return "Finished";
    if (p.state == "FAILED") return "Failed";
    return "Idle";
  }
  static String hm(int minutes) {
    if (minutes < 60) return String(minutes) + "m";
    return String(minutes / 60) + "h " + String(minutes % 60) + "m";
  }

  void drawMain(BambuPrinter &p, bool live, uint16_t col, int off, uint32_t now) {
    int x = MID_X - BAMBU_IMG / 2 + off, y = 50;
    if (p.hasImg && p.img) {
      gfx->draw16bitRGBBitmap(x, y, p.img, BAMBU_IMG, BAMBU_IMG);
    } else {                                      // no picture: our printer, printing away
      bool busy = live && printing(p);
      float fill = busy ? max(0.08f, p.pct / 100.0f) : (live && p.state == "FINISH" ? 1.0f : 0.25f);
      printerIcon(MID_X + off, y + BAMBU_IMG / 2, 40, busy || p.state == "FINISH" ? BB_GREEN : BB_DGREEN,
                  fill, busy && p.state != "PAUSE" ? sinf(now * 0.004f) : 0);
    }
    String big, small;
    if (!live) {
      big = "--";
      small = p.updatedAt ? "phone can't reach it" : "";
    } else if (printing(p)) {
      big = p.remain >= 0 ? hm(p.remain) + " left" : String(p.pct) + "%";
      small = String(p.pct) + "%";
      if (p.remain >= 0 && timeValid()) {
        time_t t = time(nullptr) + p.remain * 60;
        struct tm tmv;
        localtime_r(&t, &tmv);
        char b[24];
        snprintf(b, sizeof(b), "  -  ends %02d:%02d", tmv.tm_hour, tmv.tm_min);
        small += b;
      }
    } else if (p.state == "FINISH") {
      big = "Done";
      small = p.job;
    } else if (p.state == "FAILED") {
      big = "Stopped";
      small = p.job;
    } else {
      big = "Ready";
      small = String("Bed ") + p.bed + "C  Nozzle " + p.nozzle + "C";
    }
    if (small.length() > 22) small = small.substring(0, 21) + ".";
    printCentered(big, 180, 2, live ? BB_GREEN : C_LABEL);
    printCentered(small, 200, 1, C_LABEL);
  }

  void row(int y, const char *label, const String &val, uint16_t c) {
    gfx->setTextSize(1);
    gfx->setTextColor(C_LABEL);
    gfx->setCursor(44, y + 4);
    gfx->print(label);
    gfx->setTextSize(2);
    gfx->setTextColor(c);
    gfx->setCursor(196 - val.length() * 12, y);
    gfx->print(val);
  }

  void drawDetail(BambuPrinter &p, bool live, int off) {
    uint16_t c = live ? C_WHITE : C_LABEL;
    static const char *const SPEED[] = { "-", "Silent", "Standard", "Sport", "Ludicrous" };
    row(52, "Layer", p.layers ? String(p.layer) + "/" + p.layers : String("-"), c);
    row(74, "Nozzle", String(p.nozzle) + "/" + p.nozzleT + "C", c);
    row(96, "Bed", String(p.bed) + "/" + p.bedT + "C", c);
    row(118, "Speed", SPEED[constrain(p.speed, 0, 4)], c);
    String j = p.job.length() ? p.job : String("no job");
    if (j.length() > 24) j = j.substring(0, 23) + ".";
    printCentered(j, 182, 1, C_LABEL);
    printCentered(String(p.pct) + "% done", 196, 1, BB_GREEN);
  }

  BambuPrinter _p[BAMBU_MAX];
  int      _n = 0, _sel = 0;
  bool     _detail = false;
  uint32_t _slideAt = 0;
  int      _slideDir = 0;

  uint16_t *_tmp = nullptr;
  volatile bool _imgActive = false;
  volatile size_t _got = 0;
  int      _imgFor = 0;

  int      _alertFor = 0;
  bool     _alertOk = true;
  uint32_t _alertAt = 0, _alertUntil = 0;
};

BambuMonitor bambu;
