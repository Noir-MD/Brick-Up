import pytest

from brick_up_ble import BleBeaconMonitor


def make_monitor():
    now = [100.0]
    monitor = BleBeaconMonitor(clock=lambda: now[0])
    return monitor, now


def test_distance_estimate_uses_one_meter_calibration():
    monitor, _ = make_monitor()
    monitor.configure("esp32-c3", reference_rssi=-60)

    assert monitor._estimate_distance(-60) == pytest.approx(1)
    assert monitor._estimate_distance(-80) == pytest.approx(10)


def test_boundary_calibration_converts_rssi_at_radius_to_one_meter_reference():
    monitor, _ = make_monitor()
    status = monitor.configure(
        "esp32-c3",
        radius=3,
        reference_rssi=-50,
        calibration_distance_m=3,
    )

    assert status["reference_rssi"] == -40
    assert monitor._estimate_distance(-50) == pytest.approx(10 ** (10 / 20))


@pytest.mark.parametrize(
    "calibration_distance_m",
    [True, 1, 1.9, 5.1, float("nan")],
)
def test_invalid_calibration_distance_is_rejected(calibration_distance_m):
    monitor, _ = make_monitor()

    with pytest.raises(ValueError):
        monitor.configure(
            "esp32-c3",
            reference_rssi=-50,
            calibration_distance_m=calibration_distance_m,
        )


def test_boundary_calibration_rejects_rssi_from_beacon_near_laptop():
    monitor, _ = make_monitor()

    with pytest.raises(ValueError, match="batas radius"):
        monitor.configure(
            "esp32-c3",
            radius=3,
            reference_rssi=-26,
            calibration_distance_m=3,
        )


def test_rejected_boundary_calibration_does_not_change_configuration():
    monitor, _ = make_monitor()
    initial_status = monitor.configure("esp32-c3", radius=3, reference_rssi=-60)

    with pytest.raises(ValueError, match="batas radius"):
        monitor.configure(
            "esp32-c3",
            radius=4,
            reference_rssi=-26,
            calibration_distance_m=4,
        )

    status = monitor.status()
    assert status["radius"] == initial_status["radius"]
    assert status["reference_rssi"] == initial_status["reference_rssi"]


def test_adjusting_radius_changes_detected_proximity_after_confirmation():
    monitor, now = make_monitor()
    monitor.configure("esp32-c3", radius=3)
    monitor._scanning = True
    monitor._record_advertisement("esp32-c3", "ESP32-C3", -70)

    assert monitor.status()["outside"] is False
    now[0] += 2.1
    assert monitor.status()["outside"] is True
    monitor.configure("esp32-c3", radius=5)
    assert monitor.status()["outside"] is True
    now[0] += 2.1
    assert monitor.status()["outside"] is False


def test_lost_selected_beacon_is_reported_as_outside_after_timeout():
    monitor, now = make_monitor()
    monitor.configure("esp32-c3")
    monitor._scanning = True
    now[0] += 8.1

    assert monitor.status()["signal_lost"] is True
    assert monitor.status()["outside"] is False
    now[0] += 2.1
    assert monitor.status()["outside"] is True


def test_stopping_scan_does_not_make_a_stale_beacon_look_nearby():
    monitor, now = make_monitor()
    monitor.configure("esp32-c3")
    monitor._scanning = True
    monitor._record_advertisement("esp32-c3", "ESP32-C3", -50)
    monitor._scanning = False
    now[0] += 8.1

    assert monitor.status()["signal_lost"] is True
    now[0] += 2.1
    assert monitor.status()["outside"] is True


@pytest.mark.parametrize(
    ("device_id", "radius", "reference_rssi"),
    [
        ("", None, None),
        ("esp32-c3", True, None),
        ("esp32-c3", 6, None),
        ("esp32-c3", None, -101),
    ],
)
def test_invalid_beacon_configuration_is_rejected(device_id, radius, reference_rssi):
    monitor, _ = make_monitor()

    with pytest.raises(ValueError):
        monitor.configure(device_id, radius, reference_rssi)
