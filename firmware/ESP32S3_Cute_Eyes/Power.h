/*
 * Power.h - switching IRIS on and off with the BOOT button (IRIS 2.3).
 *
 *   Hold BOOT ~1.5 s (IRIS on) ... power menu: Restart / Power off / Factory reset
 *   Hold BOOT ~1.5 s (IRIS off) .. switch on (a short press lets it sleep on)
 *
 * "Off" is the ESP32-S3's deep sleep with the screen, backlight, motion sensor and
 * radios off: the board has no way to cut its own battery, so a tiny current still
 * flows (weeks of standby rather than months). Only the BOOT button wakes it.
 *
 * Factory reset erases settings, saved Wi-Fi, pairing, location, photo and GIF.
 * The firmware stays.
 */
#pragma once
#include <esp_sleep.h>
#include <driver/rtc_io.h>
#include <nvs_flash.h>

RTC_DATA_ATTR bool rtcPoweredOff = false;     // survives deep sleep

enum PowerAction : uint8_t { PA_NONE, PA_RESTART, PA_OFF, PA_RESET };
PowerAction powerPending = PA_NONE;
uint32_t    powerAt = 0;

void holdBacklightOff() {
  pinMode(LCD_BL, OUTPUT);
  digitalWrite(LCD_BL, LOW);
  gpio_hold_en((gpio_num_t)LCD_BL);           // keep the backlight dark while asleep
  gpio_deep_sleep_hold_en();
}

void sleepUntilBoot() {
  rtcPoweredOff = true;
  holdBacklightOff();
  while (digitalRead(BOOT_BTN) == LOW) delay(10);   // let go first, or it wakes straight away
  delay(30);
  Serial.flush();
  rtc_gpio_pullup_en(GPIO_NUM_0);
  rtc_gpio_pulldown_dis(GPIO_NUM_0);
  esp_sleep_enable_ext0_wakeup(GPIO_NUM_0, 0);       // BOOT pressed = low
  esp_deep_sleep_start();
  for (;;) {}
}

/*
 * First thing in setup(). Returns true if IRIS was switched on by holding BOOT
 * (the button is probably still down: the menu must ignore that press).
 * If BOOT was only tapped while IRIS was off, IRIS goes back to sleep without lighting up.
 */
bool checkPowerOnHold() {
  bool fromOff = rtcPoweredOff;
  rtcPoweredOff = false;
  if (!fromOff || esp_sleep_get_wakeup_cause() != ESP_SLEEP_WAKEUP_EXT0) return false;
  rtc_gpio_deinit(GPIO_NUM_0);                       // back to a normal input
  pinMode(BOOT_BTN, INPUT_PULLUP);
  uint32_t t0 = millis();
  while (millis() - t0 < POWER_HOLD_MS) {
    if (digitalRead(BOOT_BTN) == HIGH) {             // let go too soon: stay off
      delay(20);
      if (digitalRead(BOOT_BTN) == HIGH) sleepUntilBoot();
    }
    delay(10);
  }
  return true;
}

void sendPower(const char *state) {
  if (!ble.isAuthed()) return;
  JsonDocument d;
  d["type"]  = "power";
  d["state"] = state;
  ble.send(d);
  delay(150);                                        // give it a moment to leave
}

// A short goodbye on screen before restarting / switching off / erasing
void farewell(const char *line1, const char *line2, uint16_t col, uint32_t ms) {
  analogWrite(LCD_BL, max(40, settings.brightness));
  uint32_t t0 = millis();
  while (millis() - t0 < ms) {
    eyesEngine.drawNamed("Goodbye", millis() - t0);
    printCentered(line1, 174, 2, col);
    printCentered(line2, 198, 1, C_LABEL);
    gfx->flush();
    delay(15);
  }
}

void requestPower(PowerAction a, uint32_t delayMs) {
  powerPending = a;
  powerAt = millis() + delayMs;
  markActivity();
}

void runPowerAction(PowerAction a) {
  powerPending = PA_NONE;
  if (a == PA_RESTART) {
    Log.println("[Power] Restart");
    sendPower("restart");
    farewell("Restarting", "see you in a second", C_CYAN, 1000);
    ESP.restart();
  } else if (a == PA_OFF) {
    Log.println("[Power] Off");
    sendPower("off");
    farewell("Bye for now", "hold BOOT to wake me", T_ORANGE, 1600);
    imu.powerDown();
    gfx->fillScreen(C_BLACK);
    gfx->flush();
    panel->displayOff();                             // the screen's own sleep mode
    analogWrite(LCD_BL, 0);
    WiFi.disconnect(true);
    WiFi.mode(WIFI_OFF);
    sleepUntilBoot();
  } else if (a == PA_RESET) {
    Log.println("[Power] Factory reset");
    sendPower("reset");
    farewell("Erasing...", "back to factory settings", T_RED, 1200);
    photo.remove();
    anim.remove();
    WiFi.disconnect(true, true);                     // also forgets the Wi-Fi the radio remembers
    nvs_flash_erase();                               // settings, Wi-Fi list, pairing, location
    nvs_flash_init();
    delay(200);
    ESP.restart();
  }
}
