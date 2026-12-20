/*
 * Menu.h - IRIS's own menu, driven by the BOOT button and sideways flicks (IRIS 2.3).
 *
 *   BOOT once ............ open the menu / choose the highlighted item
 *   BOOT twice quickly ... go back / leave the menu
 *   flick right / left ... next / previous item (Settings -> Shake -> Menu flick direction)
 *
 *   hold BOOT 1.5 s ...... power menu: Restart / Power off / Factory reset (see Power.h)
 *
 * Items: Focus timer, Clock, Relax mode, Bambu monitor and (when you've sent one) your GIF / photo.
 *
 * Focus timer: 15, 30, 60 or 120 minutes; a 5-minute break after every 60 minutes.
 * The phone gets a notification at each break and when the session is done.
 */
#pragma once

enum class UiMode : uint8_t { None, Menu, FocusPick, Focus, Clock, Relax, Gallery, Bambu, Power, PowerConfirm };

// Single / double click and long hold on the BOOT button (with debounce)
class BootButton {
public:
  int poll(uint32_t now) {                 // 0 nothing, 1 single click, 2 double click, 3 long hold
    bool down = digitalRead(BOOT_BTN) == LOW;
    if (_ignore) {                         // still held from switching IRIS on: wait for release
      if (!down) {
        _ignore = false;
        _down = false;
        _clicks = 0;
        _edgeAt = now;
      }
      return 0;
    }
    if (down != _down && now - _edgeAt > 25) {
      _down = down;
      _edgeAt = now;
      if (down) {
        _pressed = true;
        _longFired = false;
      }
      if (!down) {                         // released
        if (_longFired) {                  // the end of a long hold is not a click
          _longFired = false;
          _clicks = 0;
          return 0;
        }
        _clicks++;
        _lastUp = now;
        if (_clicks >= 2) {
          _clicks = 0;
          return 2;
        }
      }
    }
    if (_down && !_longFired && now - _edgeAt >= POWER_HOLD_MS) {
      _longFired = true;
      _clicks = 0;
      return 3;
    }
    if (_clicks == 1 && !_down && now - _lastUp > 330) {
      _clicks = 0;
      return 1;
    }
    return 0;
  }
  bool takePress() {                       // true once when the button goes down
    bool p = _pressed;
    _pressed = false;
    return p;
  }

  void ignoreUntilRelease() { _ignore = true; }

private:
  bool     _down = false, _pressed = false, _longFired = false, _ignore = false;
  uint32_t _edgeAt = 0, _lastUp = 0;
  int      _clicks = 0;
};

class IrisMenu {
public:
  enum Item : uint8_t { IT_FOCUS, IT_CLOCK, IT_RELAX, IT_BAMBU, IT_GALLERY };
  enum PowerItem : uint8_t { PW_RESTART, PW_OFF, PW_RESET };

  UiMode mode() const { return _mode; }
  bool   active() const { return _mode != UiMode::None; }
  bool   focusRunning() const { return _mode == UiMode::Focus; }
  void   ignoreButtonUntilRelease() { _btn.ignoreUntilRelease(); }

  // ---- input: call every loop. Returns true if the BOOT button was used here ----
  bool poll(uint32_t now) {
    int click = _btn.poll(now);
    if (_btn.takePress()) {                           // a press always wakes the screen...
      if (screenOff) _swallow = true;                 // ...and if it was off, that's all it does
      markActivity();
    }
    imu.navMode = active();
    int flick = imu.takeFlick();
    updateFocus(now);

    if (click == 3) {                                 // long hold: the power menu, from anywhere
      _swallow = false;
      bambu.dismissAlert();
      openPower(now);
      return true;
    }
    if (click && _swallow) {
      _swallow = false;
      return true;
    }
    if (click && bambu.alertActive(now)) {            // a press closes the print pop-up
      bambu.dismissAlert();
      return true;
    }
    if (flick) {
      markActivity();
      onFlick(flick, now);
    }
    if (click == 1) onSelect(now);
    else if (click == 2) onBack(now);

    if ((_mode == UiMode::Menu || _mode == UiMode::Power || _mode == UiMode::PowerConfirm) &&
        now - _lastInput > 30000) close();                            // forgotten menu
    return click != 0;
  }

  // ---- drawing (full screen) ----
  void draw(uint32_t now) {
    gfx->fillScreen(C_BLACK);
    switch (_mode) {
      case UiMode::Menu:      drawMenu(now); break;
      case UiMode::FocusPick: drawFocusPick(now); break;
      case UiMode::Focus:     drawFocus(now); break;
      case UiMode::Clock:     drawClockView(now); break;
      case UiMode::Relax:     relax.draw(now); break;
      case UiMode::Gallery:   drawGallery(now); break;
      case UiMode::Bambu:     bambu.draw(now); break;
      case UiMode::Power:     drawPower(now); break;
      case UiMode::PowerConfirm: drawPowerConfirm(now); break;
      default: break;
    }
  }

  void close() {
    if (_mode == UiMode::Clock) saveClockChoice();
    _mode = UiMode::None;
    imu.navMode = false;
  }

private:
  // ------------------------------------------------------------------ navigation
  void open(UiMode m, uint32_t now) {
    _mode = m;
    _lastInput = now;
    _slideAt = now;
    _slideDir = 0;
    markActivity();
  }

  int itemCount() const { return (anim.has() || photo.has()) ? 5 : 4; }

  void onFlick(int dir, uint32_t now) {
    _lastInput = now;
    _slideAt = now;
    _slideDir = dir;
    switch (_mode) {
      case UiMode::Menu:      _sel = (_sel + dir + itemCount()) % itemCount(); break;
      case UiMode::FocusPick: _pick = (_pick + dir + 4) % 4; break;
      case UiMode::Clock:     stepClock(dir, now); break;
      case UiMode::Relax:     relax.step(dir); break;
      case UiMode::Gallery:   if (anim.has() && photo.has()) _galleryGif = !_galleryGif; break;
      case UiMode::Bambu:     bambu.step(dir); break;
      case UiMode::Power:     _psel = (_psel + dir + 3) % 3; break;
      default: break;
    }
  }

  void onSelect(uint32_t now) {
    _lastInput = now;
    switch (_mode) {
      case UiMode::None:
        _sel = 0;
        open(UiMode::Menu, now);
        break;
      case UiMode::Menu:
        if (_sel == IT_FOCUS) {
          _pick = 1;
          open(UiMode::FocusPick, now);
        } else if (_sel == IT_CLOCK) {
          _clockStyle = settings.clockStyle;
          _clockChangedAt = now;
          open(UiMode::Clock, now);
        } else if (_sel == IT_RELAX) {
          relax.start();
          open(UiMode::Relax, now);
        } else if (_sel == IT_BAMBU) {
          bambu.open();
          open(UiMode::Bambu, now);
        } else {
          _galleryGif = anim.has();
          open(UiMode::Gallery, now);
        }
        break;
      case UiMode::FocusPick:
        startFocus(FOCUS_MIN[_pick], now);
        break;
      case UiMode::Focus:                              // pause / resume
        if (_paused) {
          _phaseStart += now - _pausedAt;
          _paused = false;
        } else {
          _paused = true;
          _pausedAt = now;
        }
        break;
      case UiMode::Clock:                              // keep this style as the idle clock
        saveClockChoice();
        toast(String(CLOCK_NAMES[_clockStyle]) + " saved", 1500);
        _savedAt = now;
        break;
      case UiMode::Relax:
        relax.step(1);
        break;
      case UiMode::Bambu:                              // main page <-> details
        bambu.togglePage();
        break;
      case UiMode::Power:
        if (_psel == PW_RESET) open(UiMode::PowerConfirm, now);
        else {
          close();
          requestPower(_psel == PW_OFF ? PA_OFF : PA_RESTART, 0);
        }
        break;
      case UiMode::PowerConfirm:
        close();
        requestPower(PA_RESET, 0);
        break;
      default:
        break;
    }
  }

  void onBack(uint32_t now) {
    _lastInput = now;
    switch (_mode) {
      case UiMode::None:      onSelect(now); break;    // double press from the eyes: also opens the menu
      case UiMode::Menu:      close(); break;
      case UiMode::FocusPick: open(UiMode::Menu, now); break;
      case UiMode::Power:                              // cancel: back to where we were
      case UiMode::PowerConfirm:
        if (_beforePower == UiMode::None || _beforePower == UiMode::Power || _beforePower == UiMode::PowerConfirm) close();
        else open(_beforePower, now);
        break;
      case UiMode::Focus:
        Log.println("[Focus] Stopped");
        sendFocus("stopped");
        close();
        break;
      default:
        close();
        break;
    }
  }

  // ------------------------------------------------------------------ menu screen
  static void iconFocus(int x, int y, int r, uint16_t c) {
    gfx->drawCircle(x, y + r / 8, r, c);
    gfx->drawCircle(x, y + r / 8, r - 1, c);
    gfx->fillRect(x - r / 5, y - r - r / 4, r * 2 / 5, r / 5, c);
    thickLine(x, y + r / 8, x + r * 0.45f, y - r * 0.35f, max(2, r / 8), c);
  }
  static void iconClock(int x, int y, int r, uint16_t c) {
    gfx->drawCircle(x, y, r, c);
    gfx->drawCircle(x, y, r - 1, c);
    thickLine(x, y, x, y - r * 0.65f, max(2, r / 8), c);
    thickLine(x, y, x + r * 0.45f, y + r * 0.2f, max(2, r / 8), c);
  }
  static void iconRelax(int x, int y, int r, uint16_t c) {      // a chip
    gfx->drawRoundRect(x - r / 2, y - r / 2, r, r, 3, c);
    gfx->drawRoundRect(x - r / 2 + 1, y - r / 2 + 1, r - 2, r - 2, 2, c);
    for (int i = -1; i <= 1; i++) {
      int o = i * r / 4;
      gfx->drawFastHLine(x - r, y + o, r / 2, c);
      gfx->drawFastHLine(x + r / 2, y + o, r / 2, c);
      gfx->drawFastVLine(x + o, y - r, r / 2, c);
      gfx->drawFastVLine(x + o, y + r / 2, r / 2, c);
    }
  }
  static void iconGallery(int x, int y, int r, uint16_t c) {
    gfx->drawRoundRect(x - r, y - r * 3 / 4, r * 2, r * 3 / 2, 4, c);
    gfx->fillTriangle(x - r + 4, y + r * 3 / 4 - 4, x - r / 3, y - r / 6, x + r / 4, y + r * 3 / 4 - 4, c);
    gfx->fillCircle(x + r / 2, y - r / 3, max(2, r / 6), c);
  }

  void drawItemIcon(int item, int x, int y, int r, uint16_t c) {
    switch (item) {
      case IT_FOCUS: iconFocus(x, y, r, c); break;
      case IT_CLOCK: iconClock(x, y, r, c); break;
      case IT_RELAX: iconRelax(x, y, r, c); break;
      case IT_BAMBU: printerIcon(x, y, r, c == C_LABEL ? C_LABEL : BB_GREEN, 0.6f, 0); break;
      default:       iconGallery(x, y, r, c); break;
    }
  }

  const char *itemName(int item) const {
    static const char *const N[5] = { "Focus timer", "Clock", "Relax mode", "Bambu monitor", "My GIF" };
    if (item == IT_GALLERY && !anim.has()) return "My photo";
    return N[item];
  }

  // A carousel: big item in the middle, neighbours at the sides
  void carousel(int n, int sel, uint32_t now, uint16_t accent,
                void (IrisMenu::*drawBig)(int, int, int), const char *(IrisMenu::*label)(int) const) {
    float k = constrain((now - _slideAt) / 180.0f, 0.0f, 1.0f);
    int off = (int)((1 - k) * _slideDir * 60);
    gfx->fillCircle(MID_X + off, 104, 52, MK_RGB(14, 18, 30));
    (this->*drawBig)(sel, MID_X + off, 104);
    if (n > 1) {
      int l = (sel - 1 + n) % n, r = (sel + 1) % n;
      (this->*drawBig)(l | 0x100, 28 + off / 2, 104);
      (this->*drawBig)(r | 0x100, 212 + off / 2, 104);
    }
    String name = (this->*label)(sel);
    printCentered(name, 168, fitSize(name, 2, 190), accent);
    for (int i = 0; i < n; i++) {
      int x = MID_X - (n - 1) * 7 + i * 14;
      if (i == sel) gfx->fillCircle(x, 194, 4, accent);
      else gfx->drawCircle(x, 194, 3, C_LABEL);
    }
    printCentered("flick < >   press: open   2x: back", 212, 1, C_LABEL);
  }

  void bigMenuIcon(int v, int x, int y) {
    bool small = v & 0x100;
    int item = v & 0xFF;
    drawItemIcon(item, x, y, small ? 14 : 30, small ? C_LABEL : C_CYAN);
  }
  const char *menuLabel(int item) const { return itemName(item); }

  void drawMenu(uint32_t now) {
    printCentered("MENU", 30, 1, C_LABEL);
    carousel(itemCount(), _sel, now, C_CYAN, &IrisMenu::bigMenuIcon, &IrisMenu::menuLabel);
  }

  // ------------------------------------------------------------------ power menu
  void openPower(uint32_t now) {
    if (_mode != UiMode::Power && _mode != UiMode::PowerConfirm) _beforePower = _mode;
    if (_mode == UiMode::Clock) saveClockChoice();
    _psel = PW_RESTART;
    open(UiMode::Power, now);
  }

  static void iconRestart(int x, int y, int r, uint16_t c) {
    gfx->fillArc(x, y, r, r - max(3, r / 6), 320, 320 + 300, c);
    float a = 320 * DEG_TO_RAD;
    int tx = x + cosf(a) * (r - r / 12), ty = y + sinf(a) * (r - r / 12);
    gfx->fillTriangle(tx - r / 3, ty - r / 8, tx + r / 6, ty - r / 3, tx + r / 8, ty + r / 4, c);
  }
  static void iconPower(int x, int y, int r, uint16_t c) {
    int t = max(3, r / 6);
    gfx->fillArc(x, y + r / 10, r, r - t, 300, 300 + 300, c);
    gfx->fillRoundRect(x - t / 2, y - r, t, r, t / 2, c);
  }
  static void iconReset(int x, int y, int r, uint16_t c) {     // a bin with a sparkle
    int t = max(2, r / 8);
    gfx->fillRoundRect(x - r * 2 / 3, y - r / 2, r * 4 / 3, t, t / 2, c);
    gfx->fillRect(x - r / 5, y - r / 2 - t, r * 2 / 5, t, c);
    gfx->fillRoundRect(x - r / 2, y - r / 2 + t + 2, r, r + r / 3, 3, c);
    for (int i = -1; i <= 1; i++) gfx->fillRect(x + i * r / 4 - 1, y - r / 3 + t, 2, r, C_BLACK);
  }
  static uint16_t powerColour(int i) { return i == PW_RESTART ? C_CYAN : i == PW_OFF ? T_ORANGE : T_RED; }
  void bigPowerIcon(int v, int x, int y) {
    bool small = v & 0x100;
    int i = v & 0xFF;
    int r = small ? 14 : 30;
    uint16_t c = small ? C_LABEL : powerColour(i);
    if (i == PW_RESTART) iconRestart(x, y, r, c);
    else if (i == PW_OFF) iconPower(x, y, r, c);
    else iconReset(x, y, r, c);
  }
  const char *powerLabel(int i) const {
    static const char *const L[3] = { "Restart", "Power off", "Factory reset" };
    return L[i];
  }
  void drawPower(uint32_t now) {
    printCentered("POWER", 30, 1, C_LABEL);
    carousel(3, _psel, now, powerColour(_psel), &IrisMenu::bigPowerIcon, &IrisMenu::powerLabel);
  }
  void drawPowerConfirm(uint32_t now) {
    gfx->fillArc(MID_X, 120, 112, 106, 0, 360, (now / 400) % 2 ? T_RED : MK_RGB(90, 20, 30));
    iconReset(MID_X, 66, 24, T_RED);
    printCentered("Factory reset?", 104, 2, C_WHITE);
    printCentered("Erases settings, Wi-Fi,", 134, 1, C_LABEL);
    printCentered("pairing, photo and GIF", 148, 1, C_LABEL);
    printCentered("press: erase", 176, 2, T_RED);
    printCentered("2x: cancel", 200, 1, C_LABEL);
  }

  // ------------------------------------------------------------------ focus timer
  static constexpr int FOCUS_MIN[4] = { 15, 30, 60, 120 };
  static constexpr uint32_t BREAK_MS = 5UL * 60UL * 1000UL;

  void bigFocusOption(int i, int x, int y) {
    String s = String(FOCUS_MIN[i]);
    gfx->fillArc(x, y, 50, 44, 0, 360, MK_RGB(40, 20, 10));
    gfx->fillArc(x, y, 50, 44, 270, 270 + FOCUS_MIN[i] * 3, T_ORANGE);
    int sz = 4;
    gfx->setTextSize(sz);
    gfx->setTextColor(C_WHITE);
    gfx->setCursor(x - s.length() * 3 * sz, y - 4 * sz - 6);
    gfx->print(s);
    gfx->setTextSize(1);
    gfx->setTextColor(C_LABEL);
    gfx->setCursor(x - 9, y + 18);
    gfx->print("min");
  }
  const char *focusLabel(int i) const {
    static const char *const L[4] = { "Quick focus", "Focus", "Deep focus", "60 + break + 60" };
    return L[i];
  }

  void drawFocusPick(uint32_t now) {
    printCentered("FOCUS TIMER", 30, 1, T_ORANGE);
    float k = constrain((now - _slideAt) / 180.0f, 0.0f, 1.0f);
    int off = (int)((1 - k) * _slideDir * 60);
    bigFocusOption(_pick, MID_X + off, 104);
    for (int d : { -1, 1 }) {                          // neighbours as small numbers
      int i = (_pick + d + 4) % 4;
      String s = String(FOCUS_MIN[i]);
      gfx->setTextSize(2);
      gfx->setTextColor(C_LABEL);
      gfx->setCursor((d < 0 ? 28 : 212) - s.length() * 6 + off / 2, 98);
      gfx->print(s);
    }
    String lab = focusLabel(_pick);
    printCentered(lab, 168, 2, T_ORANGE);
    for (int i = 0; i < 4; i++) {
      int x = MID_X - 21 + i * 14;
      if (i == _pick) gfx->fillCircle(x, 194, 4, T_ORANGE);
      else gfx->drawCircle(x, 194, 3, C_LABEL);
    }
    printCentered("press: start   2x: back", 212, 1, C_LABEL);
  }

  void startFocus(int minutes, uint32_t now) {
    _focusTotal = minutes;
    _focusLeftMin = minutes;
    _onBreak = false;
    _paused = false;
    beginBlock(now);
    open(UiMode::Focus, now);
    Log.printf("[Focus] %d min started\n", minutes);
    sendFocus("start");
  }

  void beginBlock(uint32_t now) {
    int block = min(60, _focusLeftMin);
    _focusLeftMin -= block;
    _phaseLen = (uint32_t)block * 60000UL;
    _phaseStart = now;
    _onBreak = false;
  }

  void updateFocus(uint32_t now) {
    if (_mode != UiMode::Focus || _paused) return;
    if (now - _phaseStart < _phaseLen) return;
    if (_onBreak) {                                    // break over: next focus block
      beginBlock(now);
      announce("Back to focus!", now);
      sendFocus("resume");
    } else if (_focusLeftMin > 0) {                    // 60 minutes done: 5-minute break
      _onBreak = true;
      _phaseStart = now;
      _phaseLen = BREAK_MS;
      announce("Break time!", now);
      sendFocus("break");
    } else {                                           // all done
      Log.printf("[Focus] %d min done\n", _focusTotal);
      sendFocus("done");
      close();
      showStatus("Greeting", 3500);
      toast("Focus done! Well done", 4000);
    }
  }

  void announce(const char *msg, uint32_t now) {
    _announce = msg;
    _announceUntil = now + 4000;
    markActivity();
  }

  void sendFocus(const char *event) {
    if (!ble.isAuthed()) return;
    JsonDocument d;
    d["type"]  = "focus";
    d["event"] = event;
    d["min"]   = _focusTotal;
    ble.send(d);
  }

  void drawFocus(uint32_t now) {
    uint32_t el = _paused ? _pausedAt - _phaseStart : now - _phaseStart;
    if (el > _phaseLen) el = _phaseLen;
    uint32_t left = (_phaseLen - el + 999) / 1000;
    float frac = _phaseLen ? (float)el / _phaseLen : 0;
    uint16_t col = _onBreak ? C_GREEN : T_ORANGE;
    gfx->fillArc(MID_X, 120, 112, 103, 0, 360, MK_RGB(30, 30, 36));      // inside the battery ring
    if (frac > 0.002f) gfx->fillArc(MID_X, 120, 112, 103, 270, 270 + frac * 360, col);

    // concentrating little eyes (or relaxed ones on a break)
    if (_onBreak) {
      roundArc(96, 78, 14, 5, 200, 340, C_CYAN);
      roundArc(144, 78, 14, 5, 200, 340, C_CYAN);
    } else {
      bool blink = blinking(now, 4000, 150);
      gfx->fillRoundRect(84, 70, 24, blink ? 4 : 14, 4, C_CYAN);
      gfx->fillRoundRect(132, 70, 24, blink ? 4 : 14, 4, C_CYAN);
    }
    char buf[16];
    snprintf(buf, sizeof(buf), "%02lu:%02lu", (unsigned long)(left / 60), (unsigned long)(left % 60));
    printCentered(buf, 104, 5, C_WHITE);
    printCentered(_onBreak ? "BREAK" : "FOCUS", 152, 2, col);
    if (_paused && (now / 500) % 2) printCentered("PAUSED", 178, 1, C_WHITE);
    else if (!_onBreak && _focusTotal > 60) printCentered(_focusLeftMin > 0 ? "break after this block" : "last block", 178, 1, C_LABEL);
    printCentered("press: pause   2x: stop", 200, 1, C_LABEL);
    if ((int32_t)(now - _announceUntil) < 0) {
      gfx->fillRoundRect(30, 96, 180, 48, 16, col);
      printCentered(_announce, 112, 2, C_BLACK);
    }
  }

  // ------------------------------------------------------------------ clock view
  bool clockAllowed(int s) const {
    if (s == CLOCK_PHOTO) return photo.has();
    if (s == CLOCK_GIF) return anim.has();
    return true;
  }
  void stepClock(int dir, uint32_t now) {
    int s = _clockStyle;
    for (int i = 0; i < CLOCK_COUNT; i++) {
      s = (s + dir + CLOCK_COUNT) % CLOCK_COUNT;
      if (clockAllowed(s)) break;
    }
    _clockStyle = s;
    _clockChangedAt = now;
  }
  void saveClockChoice() {
    if (_clockStyle == settings.clockStyle) return;
    settings.clockStyle = _clockStyle;
    saveSettings();
    sendSettings();
  }
  void drawClockView(uint32_t now) {
    WeatherData w = weather.snapshot();
    drawClockFace(w, _clockStyle);
    if (now - _clockChangedAt < 1800) {
      String n = CLOCK_NAMES[_clockStyle];
      gfx->fillRoundRect(46, 206, 148, 20, 10, MK_RGB(20, 24, 40));
      printCentered(n, 212, 1, C_WHITE);
    }
  }

  // ------------------------------------------------------------------ gallery
  void drawGallery(uint32_t now) {
    if (_galleryGif && anim.has()) anim.draw();
    else if (photo.has()) photo.draw();
    else printCentered("Nothing here yet", 112, 2, C_LABEL);
  }

  // ------------------------------------------------------------------ state
  BootButton _btn;
  bool     _swallow = false;
  UiMode   _mode = UiMode::None;
  int      _sel = 0, _pick = 1;
  uint32_t _lastInput = 0, _slideAt = 0;
  int      _slideDir = 0;

  int      _focusTotal = 0, _focusLeftMin = 0;
  bool     _onBreak = false, _paused = false;
  uint32_t _phaseStart = 0, _phaseLen = 0, _pausedAt = 0;
  const char *_announce = "";
  uint32_t _announceUntil = 0;

  int      _clockStyle = 0;
  uint32_t _clockChangedAt = 0, _savedAt = 0;
  bool     _galleryGif = true;

  int      _psel = 0;
  UiMode   _beforePower = UiMode::None;
};

IrisMenu menu;
