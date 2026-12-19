/*
 * Photo.h - the user's own photo for the round screen.
 *
 * The app crops the photo to a circle-friendly square, shrinks it to 240x240 and sends
 * it as raw RGB565 pixels (115,200 bytes) over the Bluetooth data channel.
 * It is kept in the board's FAT flash partition (/photo.rgb), so it survives restarts,
 * and in PSRAM for fast drawing.
 *
 * Needs the "16M Flash (3MB APP/9.9MB FATFS)" partition scheme (already required for OTA).
 */
#pragma once
#include <FFat.h>

class PhotoStore {
public:
  static constexpr int    W = 240, H = 240;
  static constexpr size_t BYTES = (size_t)W * H * 2;

  void begin() {
    _buf = (uint16_t *)ps_malloc(BYTES);
    if (!_buf) {
      Log.println("[Photo] No PSRAM for the photo - photos disabled");
      return;
    }
    _fsOk = FFat.begin(true);     // formats the partition the very first time (takes a few seconds once)
    if (!_fsOk) {
      Log.println("[Photo] Flash storage not available (check the partition scheme)");
      return;
    }
    load();
    Log.printf("[Photo] %s\n", _has ? "Photo loaded" : "No photo yet");
  }

  bool has() const { return _has; }
  bool fsOk() const { return _fsOk; }       // the flash file system is mounted (also used by Gif.h)
  bool active() const { return _active; }
  int  percent() const { return (int)((uint64_t)_got * 100 / BYTES); }

  void draw() {
    if (_has) gfx->draw16bitRGBBitmap(0, 0, _buf, W, H);
  }

  // ---- upload: begin -> chunks (Bluetooth task) -> end ----
  bool beginUpload(size_t size) {
    if (!_buf || !_fsOk || size != BYTES) return false;
    _got = 0;
    _failed = false;
    _has = false;
    _active = true;
    return true;
  }

  void chunk(const uint8_t *data, size_t n) {
    if (!_active || _failed) return;
    if (_got + n > BYTES) {
      _failed = true;
      return;
    }
    memcpy((uint8_t *)_buf + _got, data, n);
    _got += n;
  }

  bool endUpload() {
    _active = false;
    if (_failed || _got != BYTES || !save()) {
      load();                       // keep the previous photo if this one failed
      return false;
    }
    _has = true;
    Log.println("[Photo] New photo saved");
    return true;
  }

  void abortUpload() {
    _active = false;
    load();
  }

  void remove() {
    _has = false;
    if (_fsOk) FFat.remove(PATH);
    Log.println("[Photo] Photo removed");
  }

private:
  static constexpr const char *PATH = "/photo.rgb";

  void load() {
    _has = false;
    if (!_fsOk || !_buf) return;
    File f = FFat.open(PATH, "r");
    if (!f) return;
    if (f.size() == BYTES && f.read((uint8_t *)_buf, BYTES) == BYTES) _has = true;
    f.close();
  }

  bool save() {
    if (!_fsOk) return false;
    File f = FFat.open(PATH, "w");
    if (!f) return false;
    bool ok = f.write((uint8_t *)_buf, BYTES) == BYTES;
    f.close();
    return ok;
  }

  uint16_t       *_buf = nullptr;
  bool            _fsOk = false;
  volatile bool   _has = false;
  volatile bool   _active = false;
  volatile bool   _failed = false;
  volatile size_t _got = 0;
};

PhotoStore photo;
