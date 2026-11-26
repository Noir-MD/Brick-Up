import json
import time

import pytest
from brick_up_core import BlockListStore, SessionManager


def make_session(tmp_path):
    published = []
    unlocked = []
    session = SessionManager(
        BlockListStore(tmp_path / "blocklist.json"),
        tmp_path / "session.json",
        lambda event, payload: published.append((event, payload)),
        lambda: unlocked.append(True),
    )
    return session, published, unlocked


def test_sleep_session_stops_and_unlocks(tmp_path):
    session, published, unlocked = make_session(tmp_path)
    try:
        session.start(720)

        assert session.is_blocking()
        assert session.stop()
        assert not session.is_blocking()
        assert unlocked == [True]
        assert published[-1] == ("state_changed", {"state": "unlocked"})
        assert not (tmp_path / "session.json").exists()
    finally:
        session.close()


def test_sleep_session_unlocks_when_schedule_expires(tmp_path):
    session, published, unlocked = make_session(tmp_path)
    try:
        session.start(15)
        session._ends_at = time.monotonic() - 1

        assert session.tick() == {"state": "unlocked", "remaining_seconds": 0}
        assert not session.is_blocking()
        assert unlocked == [True]
        assert published[-1] == ("state_changed", {"state": "unlocked"})
    finally:
        session.close()


def test_stop_does_nothing_when_session_is_idle(tmp_path):
    session, published, unlocked = make_session(tmp_path)
    try:
        assert not session.stop()
        assert unlocked == []
        assert published == []
    finally:
        session.close()


def test_sleep_session_rejects_duration_over_12_hours(tmp_path):
    session, _, _ = make_session(tmp_path)
    try:
        with pytest.raises(ValueError, match="1 dan 720 menit"):
            session.start(721)
        assert not session.is_blocking()
    finally:
        session.close()


def test_expired_sleep_session_is_unlocked_after_restart(tmp_path):
    session_path = tmp_path / "session.json"
    session_path.write_text(
        json.dumps({"state": "active", "ends_at": time.time() - 1, "duration_minutes": 15}),
        encoding="utf-8",
    )
    session, _, unlocked = make_session(tmp_path)
    try:
        assert session.state == "unlocked"
        assert not session.is_blocking()
        assert unlocked == []
        assert not session_path.exists()
    finally:
        session.close()
