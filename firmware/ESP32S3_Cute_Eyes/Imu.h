/*
 * Imu.h - QMI8658 6-axis sensor (accelerometer + gyroscope) and shake detection.
 * Waveshare ESP32-S3-LCD-1.28: I2C SDA=GPIO6, SCL=GPIO7, address 0x6B (or 0x6A).
 *
 * v2.1 fixes "shaking does nothing":
 *  - Same register setup as Waveshare's own QMI8658 demo for this board
 *    (accelerometer AND gyroscope on, 1 kHz output data rate).
 *  - Reads the sensor in its own background task at 100 Hz, so quick jolts are
 *    never missed while the screen is busy drawing.
 *  - Works out the sensor's byte order by itself at start-up (resting reading must be ~1 g).
 *  - A shake = 3 sharp movements within 1.2 s, counted from the accelerometer
 *    AND from the gyroscope (rotation is the most reliable sign of a hand shake).
 *
 * Sensitivity 1 (needs a hard shake) .. 10 (a light shake is enough).
 */
#pragma once
#include <Wire.h>

#define IMU_SDA 6
#define IMU_SCL 7

class Imu {
public:
  bool begin() {
    Wire.begin(IMU_SDA, IMU_SCL, 400000);
    const uint8_t addrs[] = { 0x6B, 0x6A };
    for (uint8_t a : addrs) {
      _addr = a;
      if (read8(REG_WHO_AM_I) == 0x05) {
        _ok = true;
        break;
      }
    }
    if (!_ok) {
      Log.println("[IMU] QMI8658 not found on I2C (SDA 6 / SCL 7) - shake disabled");
      return false;
    }
    write8(REG_RESET, 0xB0);       // soft reset
    delay(30);
    write8(REG_CTRL1, 0x60);       // auto address increment (as in Waveshare's demo)
    write8(REG_CTRL2, 0x23);       // accelerometer: +-8 g, 1000 Hz
    write8(REG_CTRL3, 0x53);       // gyroscope: +-512 dps, 1000 Hz
    write8(REG_CTRL5, 0x00);       // no low-pass filter
    write8(REG_CTRL7, 0x03);       // accelerometer + gyroscope ON
    delay(50);
    detectByteOrder();
    xTaskCreatePinnedToCore(taskEntry, "imu", 4096, this, 2, nullptr, 0);
    return true;
  }

  // Before IRIS switches off: stops reading and puts the QMI8658 to sleep
  void powerDown() {
    if (!_ok) return;
    _sleepReq = true;
    for (int i = 0; i < 40 && !_asleep; i++) delay(5);
  }

  // Called from the main loop: true once for every detected shake
  bool update() {
    if (!_ok) return false;
    if (_pending) {
      _pending = false;
      return true;
    }
    return false;
  }

  bool ok() const { return _ok; }
  float magnitude() const { return _mag; }
  float gyroDps() const { return _gyro; }
  const char *byteOrder() const { return _bigEndian ? "big-endian" : "little-endian"; }

  volatile float ax = 0, ay = 0, az = 0;
  bool enabled = true;
  int sensitivity = 5;
  volatile uint32_t shakeCount = 0;
  volatile uint32_t peakCount = 0;     // every single jolt (handy for testing in Developer)

  // ---- menu navigation (Menu.h): a single sideways flick, left or right ----
  // While navMode is on, shakes aren't reported; flicks are (takeFlick()).
  volatile bool navMode = false;
  int  navDir = 0;                     // which way is "right": 0 X, 1 X reversed, 2 Y, 3 Y reversed (app setting)
  int  takeFlick() {                   // -1 left, +1 right, 0 none (called from the main loop)
    int d = _flick;
    _flick = 0;
    return d;
  }
  float lateral() const { return _lat; }
  volatile uint32_t flickCount = 0;

private:
  static constexpr uint8_t REG_WHO_AM_I = 0x00;
  static constexpr uint8_t REG_CTRL1    = 0x02;
  static constexpr uint8_t REG_CTRL2    = 0x03;
  static constexpr uint8_t REG_CTRL3    = 0x04;
  static constexpr uint8_t REG_CTRL5    = 0x06;
  static constexpr uint8_t REG_CTRL7    = 0x08;
  static constexpr uint8_t REG_AX_L     = 0x35;   // AX, AY, AZ, GX, GY, GZ (12 bytes)
  static constexpr uint8_t REG_RESET    = 0x60;

  static constexpr float ACC_LSB_PER_G   = 4096.0f;   // +-8 g
  static constexpr float GYR_LSB_PER_DPS = 64.0f;     // +-512 dps

  static void taskEntry(void *p) { static_cast<Imu *>(p)->run(); }

  int16_t word(const uint8_t *b) const {
    return _bigEndian ? (int16_t)((b[0] << 8) | b[1]) : (int16_t)(b[0] | (b[1] << 8));
  }

  // The resting reading must be about 1 g; pick the byte order that gives that
  void detectByteOrder() {
    float le = 0, be = 0;
    int n = 0;
    for (int i = 0; i < 10; i++) {
      uint8_t b[6];
      if (readBytes(REG_AX_L, b, 6)) {
        for (int pass = 0; pass < 2; pass++) {
          _bigEndian = pass == 1;
          float x = word(b) / ACC_LSB_PER_G, y = word(b + 2) / ACC_LSB_PER_G, z = word(b + 4) / ACC_LSB_PER_G;
          float m = sqrtf(x * x + y * y + z * z);
          (pass ? be : le) += fabsf(m - 1.0f);
        }
        n++;
      }
      delay(10);
    }
    _bigEndian = n && be < le;
    Log.printf("[IMU] QMI8658 at 0x%02X, %s data (error LE %.2f / BE %.2f)\n", _addr, byteOrder(),
               n ? le / n : -1, n ? be / n : -1);
  }

  void run() {
    const TickType_t period = pdMS_TO_TICKS(10);    // 100 Hz
    TickType_t last = xTaskGetTickCount();
    for (;;) {
      vTaskDelayUntil(&last, period);
      if (_sleepReq) {                                 // switching off: put the sensor to sleep too
        write8(REG_CTRL7, 0x00);                       // accelerometer + gyroscope off
        _asleep = true;
        vTaskDelete(nullptr);
      }
      uint8_t b[12];
      if (!readBytes(REG_AX_L, b, 12)) continue;
      float x = word(b) / ACC_LSB_PER_G, y = word(b + 2) / ACC_LSB_PER_G, z = word(b + 4) / ACC_LSB_PER_G;
      float gx = word(b + 6) / GYR_LSB_PER_DPS, gy = word(b + 8) / GYR_LSB_PER_DPS, gz = word(b + 10) / GYR_LSB_PER_DPS;
      ax = x; ay = y; az = z;
      if (!_baseInit) { _bx = x; _by = y; _baseInit = true; }
      _bx += (x - _bx) * 0.03f;                       // slow average = gravity; what's left = movement
      _by += (y - _by) * 0.03f;
      float l = (navDir >= 2) ? (y - _by) : (x - _bx);
      _lat = (navDir % 2) ? -l : l;
      _mag  = sqrtf(x * x + y * y + z * z);
      _gyro = sqrtf(gx * gx + gy * gy + gz * gz);
      if (enabled) detect(millis());
    }
  }

  void detect(uint32_t now) {
    int s = constrain(sensitivity, 1, 10);
    if (navMode) {                                     // menu: one flick = one step
      float thr = 0.75f - s * 0.045f;                  // 1 -> 0.71 g, 5 -> 0.53 g, 10 -> 0.30 g
      // The first peak gives the direction; the opposite "braking" peak right after is ignored.
      if (fabsf(_lat) > thr && now - _lastFlick > 450) {
        _lastFlick = now;
        _flick = _lat > 0 ? 1 : -1;
        flickCount = flickCount + 1;
      }
      _wasAcc = _wasGyr = false;
      return;
    }
    float accThr = 1.6f - s * 0.11f;         // extra g beyond gravity: 1 -> 1.49 g, 5 -> 1.05 g, 10 -> 0.5 g
    float gyrThr = 520.0f - s * 38.0f;       // rotation: 1 -> 482 dps, 5 -> 330 dps, 10 -> 140 dps
    // Each sensor gets its own edge detector: in a hard shake the gyroscope peaks mid-swing and the
    // accelerometer at each turn-around, so a combined "either is high" signal could stay high the
    // whole time and count only one jolt.
    bool accAbove = fabsf(_mag - 1.0f) > accThr;
    bool gyrAbove = _gyro > gyrThr;
    bool edge = (accAbove && !_wasAcc) || (gyrAbove && !_wasGyr);
    _wasAcc = accAbove;
    _wasGyr = gyrAbove;

    if (edge && now - _lastPeak > 70) {                  // a new jolt (rising edge, debounced)
      _lastPeak = now;
      peakCount = peakCount + 1;
      _peaks[_head] = now;
      _head = (_head + 1) % 3;
      uint32_t oldest = _peaks[_head];                     // the 3rd-last jolt
      if (oldest && now - oldest < 1200 && now - _lastShake > 1000) {
        _lastShake = now;
        shakeCount = shakeCount + 1;
        _pending = true;
        _peaks[0] = _peaks[1] = _peaks[2] = 0;
      }
    }
  }

  uint8_t read8(uint8_t reg) {
    uint8_t v = 0xFF;
    readBytes(reg, &v, 1);
    return v;
  }

  bool readBytes(uint8_t reg, uint8_t *buf, uint8_t n) {
    Wire.beginTransmission(_addr);
    Wire.write(reg);
    if (Wire.endTransmission(false) != 0) return false;
    if (Wire.requestFrom((uint16_t)_addr, (size_t)n) != n) return false;
    for (uint8_t i = 0; i < n; i++) buf[i] = Wire.read();
    return true;
  }

  void write8(uint8_t reg, uint8_t v) {
    Wire.beginTransmission(_addr);
    Wire.write(reg);
    Wire.write(v);
    Wire.endTransmission();
  }

  uint8_t           _addr = 0x6B;
  bool              _ok = false;
  bool              _bigEndian = false;
  volatile float    _mag = 1.0f, _gyro = 0;
  volatile bool     _pending = false;
  bool              _wasAcc = false, _wasGyr = false;
  uint32_t          _peaks[3] = { 0, 0, 0 };
  int               _head = 0;
  uint32_t          _lastPeak = 0, _lastShake = 0;
  volatile float    _lat = 0;
  float             _bx = 0, _by = 0;
  bool              _baseInit = false;
  volatile int      _flick = 0;
  volatile bool     _sleepReq = false, _asleep = false;
  uint32_t          _lastFlick = 0;
};
