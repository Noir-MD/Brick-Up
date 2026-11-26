# Brick Up: Development Scheme (ESP32-C3 BLE Beacon → Android App)

Based on the *Brick Up – Technical Design* document and the 10-screen UI mockup.

---

## 0. Decisions to Settle First

The Technical Design and the UI mockup disagree in a few places. Settle these before coding.

| Issue | Technical Design | UI Mockup | Proposed Resolution |
|---|---|---|---|
| **Lock direction** | Lock when distance ≤ radius | Lock when the phone is **outside** the Brick's radius (Brick stays in the hallway, phone in bed) | **Follow the UI.** Apps lock when the phone is far from the Brick during the window. Brick nearby means unlocked. |
| **UWB** | Rejected (BLE only) | Screen 04 says "UWB ready" | Remove the UWB label, or mark it as future work. |
| **Beacon power** | CR2032, 12–18 months | n/a | Not realistic for an ESP32-C3 (see Phase 1). |
| **Backend** | "Golang" in the text, "Node.js / Go" in the diagram | n/a | Pick **Go**. |
| **Platform** | Android + iOS | iPhone mockups | Build **Android first**. iOS Family Controls needs an Apple entitlement and can't read beacon RSSI in the background the same way. |

**Missing safety rule:** if the beacon is not heard at all (no packets for N seconds, or Bluetooth is off), treat it as "far", which means **locked**. Otherwise users can bypass the wall by switching Bluetooth off.

---

## 1. Phase 1: Beacon Firmware (ESP32-C3)

**Stack:** ESP-IDF with NimBLE (or Arduino-ESP32 for a quicker prototype).

- **Advertising packet:** iBeacon-style manufacturer data containing UUID, Major/Minor and the 1 m calibrated TxPower. Use a 1000 ms interval on channels 37/38/39, as in the design.
- **Custom service UUID:** include it in the advert so Android's `ScanFilter` can filter in hardware (the Chapter III battery solution).
- **Optional GATT (connect only during pairing):** Battery Level (0x180F), and a config characteristic for TX power and the Brick name.
- **NFC:** the ESP32-C3 has **no NFC**. Put a passive **NTAG213 sticker** inside the Brick with an NDEF record holding the Brick ID and pairing secret. This is what the "tap your phone to pair" step uses.
- **Power:** the ESP32-C3 draws too much current for a CR2032 to supply during radio bursts, and it won't last months. Use USB-C or a LiPo plus a charger for the prototype, and state in the report that a coin-cell version would need a lower-power SoC such as an nRF52.
- **Later hardening:** a static ID can be cloned by any other ESP32. Add a rotating ID (an HMAC of a time counter, using the secret from NFC pairing) so the phone can verify the real Brick.

**Deliverable:** ESP32-C3 advertising a stable beacon, visible in a BLE scanner app (e.g. nRF Connect).

---

## 2. Phase 2: Signal Pipeline (Core of the Project)

Do this early, because everything else depends on it.

1. **Characterize the RSSI first.** Log RSSI at 1, 2, 3, 4 and 5 m in your real room, with the phone on a bed, in a pocket, behind a wall, and with Wi-Fi on. Get at least 5 minutes per point. Use this data to set `n` in the path-loss model:
   `d = 10^((TxPower − RSSI) / (10·n))`
2. **Smoothing:** a 1-D Kalman filter on RSSI.
3. **Decide on the filtered RSSI threshold directly.** Convert the slider's meters (2–5 m) to an RSSI threshold from your calibration, since distance estimates are noisy.
4. **Hysteresis and dwell time:** use two thresholds (an "enter" and an "exit" level, a few dB apart) plus a dwell time, so the state doesn't flicker. The design uses 15 s in one direction. Use a different dwell for each direction: fast for locking, slower for unlocking.
5. **Beacon-lost timeout**, as described in section 0.

**Deliverable:** a test harness that replays logged RSSI and outputs stable `NEAR` / `FAR` decisions.

---

## 3. Phase 3: Android App Core (Kotlin)

```
Schedule trigger ──► Foreground Service ──► BleScanner ──► Kalman + Hysteresis
 (AlarmManager,        (scan starts           (ScanFilter,        │
  15 min before)        15 min early)          adaptive duty)     ▼
                                                             FSM Evaluator
 Emergency Break ───────────────────────────────────────────────►│
                                                                  ▼
                                                     Enforcer (Accessibility Service)
                                                      → intercept screen / overlay
                                                                  │
                                                   Room + SQLCipher ◄──► Sync Queue
```

- **FSM states:** `IDLE → SCANNING → BRICKED → TEMP_UNLOCKED (3 min) → BRICKED`, plus `BEACON_LOST`, which is handled as BRICKED.
- **Scheduler:** `AlarmManager` (exact alarms) to start, `WorkManager` as backup, and a re-arm after reboot.
- **Scanner:** a foreground service with a persistent notification, a `ScanFilter` on the service UUID, and a duty cycle that is slow outside the window and faster near and inside it.
- **Enforcer:** an `AccessibilityService` detects the foreground package. If it is blacklisted, launch the intercept screen (mockup 10: "It's time to go to bed", the countdown, "Close TikTok"). Phone and Messages are always allowed.
- **Anti-tamper:** compare wall clock against `SystemClock.elapsedRealtime()` and flag drift.
- **Local data:** Room with SQLCipher, holding windows, blocked apps, Brick pairing info and a telemetry queue.

**Deliverable:** an end-to-end lock. The app blocks TikTok when the phone is far from the Brick during the window.

---

## 4. Phase 4: UI (Jetpack Compose)

| Screens | Wiring |
|---|---|
| 01–05 Onboarding | Permission steps (Bluetooth scan, notifications, Accessibility, exact alarm). Screen 04 runs the NFC tap pairing, then the BLE **Rescan**, and the radius slider drives calibration. |
| 06 Home | Live Brick status and distance ("4.2 m from Brick") from the filtered signal, and the next-window countdown. |
| 07 Brick Windows / 08 Blocked Apps | CRUD on the Room tables, which also queues a sync to the cloud. |
| 09 Brick Mode active / 10 Intercept | Observe the FSM state, and show the hours-left countdown and the Emergency Break button. |

---

## 5. Phase 5: Cloud and Sync

- **Go REST API:** auth, schedule and app-list sync, and a `POST /api/v1/telemetry` batch endpoint.
- **PostgreSQL:** users, windows, lock events. **Redis:** active session state.
- **Sleep Discipline Score:** computed server-side with the weighted moving average.
- **Client sync:** an offline queue, uploaded by WorkManager with exponential backoff once the network returns.

---

## 6. Phase 6: Testing

- **Accuracy:** false-lock and false-unlock rates, measured across 10+ nights or simulated runs.
- **Edge cases:** Bluetooth off, Airplane mode, a dead Brick battery, the phone rebooting mid-window, and a manual clock change.
- **Battery:** measure phone drain per night against the <2% target.
- **OEM background kills:** test on Xiaomi, Oppo/Realme and Samsung phones, which are common in Indonesia and kill background services aggressively. Document the battery-whitelist steps.
- **Interference:** run with Wi-Fi routers nearby and with several other BLE devices around.

---

## 7. Suggested Timeline (adjust to your deadline)

| Week | Deliverable |
|---|---|
| 1 | Resolve section 0; ESP32-C3 advertising iBeacon; Android app seeing the packets |
| 2 | RSSI dataset and calibration; Kalman + hysteresis in a test harness |
| 3 | FSM, scheduler, foreground service |
| 4 | Accessibility enforcement and intercept screen (end-to-end lock works) |
| 5 | Compose UI for screens 01–10, NFC pairing |
| 6 | Room/SQLCipher, sync queue, Go API |
| 7 | Test campaign and fixes |
| 8 | Demo, report and an optional spoof-resistant beacon |

**Minimum demo:** an ESP32-C3 on USB power, an Android phone that locks TikTok when carried more than ~3 m away during the window, and unlocks when you walk back to the Brick.
