"""BLE advertisement scanning and RSSI-based beacon proximity estimation."""

from __future__ import annotations

import asyncio
import math
import threading
import time
from collections import deque
from typing import Any, Callable


SIGNAL_TIMEOUT_SECONDS = 8
DEVICE_EXPIRY_SECONDS = 30
DISTANCE_HYSTERESIS_METERS = 0.3
RSSI_CONFIRM_SECONDS = 2
PATH_LOSS_EXPONENT = 2.0


class BleBeaconMonitor:
    """Scans BLE advertisements and estimates proximity to a selected beacon."""

    def __init__(self, clock: Callable[[], float] = time.monotonic) -> None:
        self._clock = clock
        self._lock = threading.RLock()
        self._stop_event = threading.Event()
        self._thread: threading.Thread | None = None
        self._devices: dict[str, dict[str, Any]] = {}
        self._selected_id: str | None = None
        self._radius = 3
        self._reference_rssi = -59
        self._samples: deque[int] = deque(maxlen=5)
        self._last_seen: float | None = None
        self._selected_at: float | None = None
        self._outside = False
        self._outside_candidate: bool | None = None
        self._outside_candidate_since: float | None = None
        self._scanning = False
        self._error: str | None = None

    def start(self) -> None:
        with self._lock:
            if self._thread is not None and self._thread.is_alive():
                return
            self._stop_event.clear()
            self._error = None
            self._thread = threading.Thread(
                target=self._run_scanner,
                name="brick-up-ble-scanner",
                daemon=True,
            )
            self._thread.start()

    def stop(self) -> None:
        self._stop_event.set()
        thread = self._thread
        if thread is not None:
            thread.join(timeout=3)

    def configure(
        self,
        device_id: str | None,
        radius: int | None = None,
        reference_rssi: int | None = None,
        calibration_distance_m: float | None = None,
    ) -> dict[str, Any]:
        if device_id is not None and (
            not isinstance(device_id, str) or not device_id or len(device_id) > 64
        ):
            raise ValueError("ID beacon BLE tidak valid.")
        if radius is not None and (
            isinstance(radius, bool) or not isinstance(radius, int) or not 2 <= radius <= 5
        ):
            raise ValueError("Radius beacon harus antara 2 dan 5 meter.")
        if reference_rssi is not None and (
            isinstance(reference_rssi, bool)
            or not isinstance(reference_rssi, int)
            or not -100 <= reference_rssi <= -20
        ):
            raise ValueError("RSSI kalibrasi harus antara -100 dan -20 dBm.")
        if calibration_distance_m is not None and (
            isinstance(calibration_distance_m, bool)
            or not isinstance(calibration_distance_m, (int, float))
            or not math.isfinite(calibration_distance_m)
            or not 2 <= calibration_distance_m <= 5
        ):
            raise ValueError("Jarak kalibrasi harus antara 2 dan 5 meter.")
        if calibration_distance_m is not None and reference_rssi is None:
            raise ValueError("RSSI diperlukan untuk menyimpan kalibrasi jarak.")

        with self._lock:
            target_radius = self._radius if radius is None else radius
            if (
                calibration_distance_m is not None
                and calibration_distance_m != target_radius
            ):
                raise ValueError(
                    "Kalibrasi harus dilakukan tepat pada radius deteksi yang dipilih."
                )
            calibrated_reference_rssi = reference_rssi
            if calibrated_reference_rssi is not None and calibration_distance_m is not None:
                calibrated_reference_rssi = round(
                    reference_rssi
                    + 10
                    * PATH_LOSS_EXPONENT
                    * math.log10(calibration_distance_m)
                )
                if not -100 <= calibrated_reference_rssi <= -20:
                    raise ValueError(
                        "Kalibrasi tidak valid. Letakkan beacon pada batas radius "
                        "yang dipilih, lalu coba lagi."
                    )
            if radius is not None:
                self._radius = radius
            if calibrated_reference_rssi is not None:
                self._reference_rssi = calibrated_reference_rssi
            if device_id != self._selected_id:
                self._selected_id = device_id
                self._samples.clear()
                self._last_seen = None
                self._selected_at = self._clock() if device_id else None
                self._outside = False
                self._outside_candidate = None
                self._outside_candidate_since = None
            return self._status_locked()

    def status(self) -> dict[str, Any]:
        with self._lock:
            now = self._clock()
            self._update_outside_locked(now)
            return self._status_locked(now)

    def _status_locked(self, now: float | None = None) -> dict[str, Any]:
        current_time = self._clock() if now is None else now
        devices = [
            {
                "id": device_id,
                "name": item["name"],
                "rssi": item["rssi"],
            }
            for device_id, item in self._devices.items()
            if current_time - item["last_seen"] <= DEVICE_EXPIRY_SECONDS
        ]
        devices.sort(key=lambda item: (item["name"].casefold(), item["id"]))
        selected = next(
            (device for device in devices if device["id"] == self._selected_id),
            None,
        )
        rssi = round(sum(self._samples) / len(self._samples)) if self._samples else None
        distance = self._estimate_distance(rssi) if rssi is not None else None
        signal_lost = (
            self._selected_id is not None
            and (
                current_time - self._last_seen > SIGNAL_TIMEOUT_SECONDS
                if self._last_seen is not None
                else self._selected_at is not None
                and current_time - self._selected_at > SIGNAL_TIMEOUT_SECONDS
            )
        )
        return {
            "scanning": self._scanning,
            "error": self._error,
            "devices": devices,
            "selected_id": self._selected_id,
            "selected_name": selected["name"] if selected else None,
            "radius": self._radius,
            "reference_rssi": self._reference_rssi,
            "rssi": rssi,
            "distance_m": round(distance, 1) if distance is not None else None,
            "outside": self._outside if self._selected_id is not None else None,
            "signal_lost": signal_lost,
        }

    def _estimate_distance(self, rssi: int) -> float:
        return 10 ** (
            (self._reference_rssi - rssi) / (10 * PATH_LOSS_EXPONENT)
        )

    def _record_advertisement(
        self, device_id: str, name: str, rssi: int
    ) -> None:
        now = self._clock()
        with self._lock:
            self._devices = {
                known_id: item
                for known_id, item in self._devices.items()
                if now - item["last_seen"] <= DEVICE_EXPIRY_SECONDS
            }
            self._devices[device_id] = {
                "name": name or "Beacon tanpa nama",
                "rssi": rssi,
                "last_seen": now,
            }
            if device_id == self._selected_id:
                self._samples.append(rssi)
                self._last_seen = now
                self._update_outside_locked(now)

    def _update_outside_locked(self, now: float) -> None:
        if self._selected_id is None:
            return
        signal_lost = (
            now - self._last_seen > SIGNAL_TIMEOUT_SECONDS
            if self._last_seen is not None
            else self._selected_at is not None
            and now - self._selected_at > SIGNAL_TIMEOUT_SECONDS
        )
        distance = (
            self._estimate_distance(sum(self._samples) / len(self._samples))
            if self._samples and not signal_lost
            else None
        )
        if signal_lost:
            candidate = True
        elif distance is None:
            return
        elif self._outside:
            candidate = distance > self._radius - DISTANCE_HYSTERESIS_METERS
        else:
            candidate = distance >= self._radius + DISTANCE_HYSTERESIS_METERS

        if candidate == self._outside:
            self._outside_candidate = None
            self._outside_candidate_since = None
        elif candidate != self._outside_candidate:
            self._outside_candidate = candidate
            self._outside_candidate_since = now
        elif (
            self._outside_candidate_since is not None
            and now - self._outside_candidate_since >= RSSI_CONFIRM_SECONDS
        ):
            self._outside = candidate
            self._outside_candidate = None
            self._outside_candidate_since = None

    def _run_scanner(self) -> None:
        try:
            asyncio.run(self._scan_loop())
        except ImportError as error:
            with self._lock:
                self._error = f"Dependensi BLE tidak tersedia: {error}"
                self._scanning = False
        except (OSError, RuntimeError) as error:
            with self._lock:
                self._error = f"Pemindaian BLE gagal: {error}"
                self._scanning = False

    async def _scan_loop(self) -> None:
        try:
            from bleak import BleakScanner
            from bleak.exc import BleakError
        except ImportError as error:
            raise ImportError(
                "pasang dependensi dengan `python -m pip install -r requirements.txt`"
            ) from error

        def on_advertisement(device: Any, advertisement: Any) -> None:
            rssi = getattr(advertisement, "rssi", None)
            device_id = getattr(device, "address", None)
            if not isinstance(device_id, str) or not isinstance(rssi, int):
                return
            name = getattr(advertisement, "local_name", None) or getattr(
                device, "name", None
            )
            self._record_advertisement(device_id, name or "", rssi)

        scanner = BleakScanner(detection_callback=on_advertisement)
        try:
            await scanner.start()
            with self._lock:
                self._scanning = True
            while not self._stop_event.is_set():
                await asyncio.sleep(0.2)
            await scanner.stop()
        except BleakError as error:
            raise RuntimeError(str(error)) from error
        finally:
            with self._lock:
                self._scanning = False
