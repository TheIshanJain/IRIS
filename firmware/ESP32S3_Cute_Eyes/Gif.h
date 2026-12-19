/*
 * Gif.h - the user's own animated GIF on the round screen (IRIS 2.3).
 *
 * The phone app does the heavy work: it decodes the GIF, crops the centre square,
 * shrinks it to 240x240, picks the best 256 colours and sends only what changes from
 * one frame to the next. IRIS stores that file in flash (/anim.bin) and plays it.
 *
 * File format (little-endian):
 *   "IRA1"                      magic
 *   u16  frames                 1..MAX_FRAMES
 *   u16  size                   always 240
 *   u16  palette[256]           RGB565 colours
 *   u16  delay[frames]          ms per frame
 *   u32  offset[frames]         where each frame's data starts (from the start of the file)
 *   frame data: a list of  [u16 skip][u16 count][count colour indices]  against the previous
 *   frame (the first frame is against an all-zero picture), until the next frame's offset.
 */
#pragma once
#include <FFat.h>

class AnimStore {
public:
  static constexpr int    W = 240, H = 240;
  static constexpr size_t PIXELS = (size_t)W * H;
  static constexpr int    MAX_FRAMES = 150;
  static constexpr size_t MAX_BYTES  = 2000000;         // ~2 MB, plenty for a short GIF
  static constexpr size_t MAX_FRAME_BYTES = 131072;

  void begin() {
    _idx  = (uint8_t *)ps_malloc(PIXELS);
    _comp = (uint8_t *)ps_malloc(MAX_FRAME_BYTES);
    if (!_idx || !_comp || !photo.fsOk()) {
      Log.println("[GIF] Not available (no PSRAM or flash storage)");
      return;
    }
    _ok = true;
    load();
    Log.printf("[GIF] %s\n", _has ? "GIF loaded" : "No GIF yet");
  }

  bool has() const { return _has; }
  bool active() const { return _active; }
  int  percent() const { return _size ? (int)((uint64_t)_got * 100 / _size) : 0; }
  int  frames() const { return _frames; }

  // Draw the current frame (advancing it when its time is up) onto the whole canvas
  void draw() {
    if (!_has) return;
    uint32_t now = millis();
    if (!_shown || (int32_t)(now - _nextAt) >= 0) {
      int next = _shown ? (_cur + 1) % _frames : 0;
      if (!decode(next)) {                               // a broken file: stop showing it
        _has = false;
        return;
      }
      _cur = next;
      _shown = true;
      uint16_t d = _delay[_cur];
      _nextAt = now + (d < 20 ? 20 : d);
    }
    uint16_t *fb = gfx->getFramebuffer();
    if (!fb) return;
    for (size_t i = 0; i < PIXELS; i++) fb[i] = _pal[_idx[i]];
  }

  // ---- upload: begin -> chunks (Bluetooth task) -> end ----
  bool beginUpload(size_t size) {
    if (!_ok || size < 600 || size > MAX_BYTES) return false;
    if (_file) _file.close();
    FFat.remove(TMP);
    _file = FFat.open(TMP, "w");
    if (!_file) return false;
    _size = size;
    _got = 0;
    _failed = false;
    _active = true;
    return true;
  }

  void chunk(const uint8_t *data, size_t n) {
    if (!_active || _failed) return;
    if (_got + n > _size || _file.write(data, n) != n) {
      _failed = true;
      return;
    }
    _got += n;
  }

  bool endUpload() {
    _active = false;
    if (_file) _file.close();
    bool ok = !_failed && _got == _size && validFile(TMP);
    if (ok) {
      closePlayer();
      FFat.remove(PATH);
      ok = FFat.rename(TMP, PATH);
    }
    if (!ok) FFat.remove(TMP);
    load();
    Log.printf("[GIF] %s\n", ok ? "New GIF saved" : "GIF upload failed");
    return ok;
  }

  void abortUpload() {
    _active = false;
    if (_file) _file.close();
    FFat.remove(TMP);
  }

  void remove() {
    closePlayer();
    if (_ok) FFat.remove(PATH);
    _has = false;
    Log.println("[GIF] GIF removed");
  }

private:
  static constexpr const char *PATH = "/anim.bin";
  static constexpr const char *TMP  = "/anim.tmp";

  bool readHeader(File &f, uint16_t &frames) {
    char magic[4];
    uint16_t size = 0;
    if (f.read((uint8_t *)magic, 4) != 4 || memcmp(magic, "IRA1", 4) != 0) return false;
    if (f.read((uint8_t *)&frames, 2) != 2 || f.read((uint8_t *)&size, 2) != 2) return false;
    return frames >= 1 && frames <= MAX_FRAMES && size == W;
  }

  bool validFile(const char *path) {
    File f = FFat.open(path, "r");
    if (!f) return false;
    uint16_t n = 0;
    bool ok = readHeader(f, n) && f.size() > 8 + 512 + (size_t)n * 6;
    f.close();
    return ok;
  }

  void closePlayer() {
    if (_rd) _rd.close();
    _has = false;
    _shown = false;
  }

  void load() {
    closePlayer();
    if (!_ok) return;
    _rd = FFat.open(PATH, "r");
    if (!_rd) return;
    uint16_t n = 0;
    bool ok = readHeader(_rd, n) &&
              _rd.read((uint8_t *)_pal, 512) == 512 &&
              _rd.read((uint8_t *)_delay, n * 2) == (size_t)n * 2 &&
              _rd.read((uint8_t *)_off, n * 4) == (size_t)n * 4;
    if (!ok) {
      _rd.close();
      return;
    }
    _frames = n;
    _fileSize = _rd.size();
    _cur = 0;
    _has = true;
  }

  // Apply frame i's changes to the colour-index picture
  bool decode(int i) {
    if (i == 0) memset(_idx, 0, PIXELS);
    uint32_t start = _off[i];
    uint32_t end = (i + 1 < _frames) ? _off[i + 1] : _fileSize;
    if (end < start || end - start > MAX_FRAME_BYTES || end > _fileSize) return false;
    size_t len = end - start;
    if (!_rd.seek(start) || _rd.read(_comp, len) != len) return false;
    size_t p = 0, pos = 0;
    while (p + 4 <= len) {
      uint16_t skip  = _comp[p] | (_comp[p + 1] << 8);
      uint16_t count = _comp[p + 2] | (_comp[p + 3] << 8);
      p += 4;
      pos += skip;
      if (pos + count > PIXELS || p + count > len) return false;
      memcpy(_idx + pos, _comp + p, count);
      pos += count;
      p += count;
    }
    return true;
  }

  bool          _ok = false;
  uint8_t      *_idx = nullptr, *_comp = nullptr;
  uint16_t      _pal[256];
  uint16_t      _delay[MAX_FRAMES];
  uint32_t      _off[MAX_FRAMES];
  int           _frames = 0, _cur = 0;
  uint32_t      _fileSize = 0, _nextAt = 0;
  bool          _shown = false;
  volatile bool _has = false;
  File          _rd;

  File            _file;
  volatile bool   _active = false;
  volatile bool   _failed = false;
  size_t          _size = 0;
  volatile size_t _got = 0;
};

AnimStore anim;
