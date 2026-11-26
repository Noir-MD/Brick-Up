import hashlib
import io

import pytest

import brick_up_update as update


def release_payload(
    *,
    digest="a" * 64,
    executable_url="https://github.com/Noir-MD/Brick-Up/releases/download/v0.2.0/BrickUp.exe",
    assets=None,
):
    assets = assets or [
        {
            "name": "BrickUp.exe",
            "size": 12,
            "digest": f"sha256:{digest}" if digest is not None else None,
            "browser_download_url": executable_url,
        }
    ]
    return {
        "tag_name": "v0.2.0",
        "html_url": "https://github.com/Noir-MD/Brick-Up/releases/tag/v0.2.0",
        "assets": assets,
    }


class FakeResponse(io.BytesIO):
    def __init__(self, content, url):
        super().__init__(content)
        self.headers = {}
        self._url = url

    def geturl(self):
        return self._url


def test_release_payload_requires_a_valid_github_executable_and_digest():
    digest = "a" * 64
    release = update._release_from_payload(release_payload(digest=digest))

    assert release.version == "0.2.0"
    assert release.version_parts == (0, 2, 0)
    assert release.digest == digest


def test_check_for_update_compares_the_latest_version(monkeypatch):
    release = update.Release(
        version="0.2.0",
        version_parts=(0, 2, 0),
        page_url="https://github.com/Noir-MD/Brick-Up/releases/tag/v0.2.0",
        executable_url=(
            "https://github.com/Noir-MD/Brick-Up/releases/download/"
            "v0.2.0/BrickUp.exe"
        ),
        executable_size=12,
        digest="a" * 64,
        checksum_url=None,
    )
    monkeypatch.setattr(update, "_get_latest_release", lambda: release)
    monkeypatch.setattr(update.sys, "frozen", False, raising=False)

    status = update.check_for_update()

    assert status["current_version"] == update.APP_VERSION
    assert status["latest_version"] == "0.2.0"
    assert status["update_available"] is True
    assert status["can_install"] is False


def test_release_payload_rejects_non_github_download_urls():
    payload = release_payload(executable_url="https://example.com/BrickUp.exe")

    with pytest.raises(update.UpdateError, match="GitHub Releases"):
        update._release_from_payload(payload)


def test_release_payload_accepts_a_sha256_sidecar_when_api_digest_is_missing():
    checksum_url = (
        "https://github.com/Noir-MD/Brick-Up/releases/download/v0.2.0/"
        "BrickUp.exe.sha256"
    )
    payload = release_payload(
        digest=None,
        assets=[
            {
                "name": "BrickUp.exe",
                "size": 12,
                "digest": None,
                "browser_download_url": (
                    "https://github.com/Noir-MD/Brick-Up/releases/download/"
                    "v0.2.0/BrickUp.exe"
                ),
            },
            {"name": "BrickUp.exe.sha256", "browser_download_url": checksum_url},
        ],
    )

    release = update._release_from_payload(payload)

    assert release.digest is None
    assert release.checksum_url == checksum_url


def test_download_update_checks_sha256_and_stages_the_exe(tmp_path, monkeypatch):
    content = b"new Brick Up executable"
    digest = hashlib.sha256(content).hexdigest()
    release = update.Release(
        version="0.2.0",
        version_parts=(0, 2, 0),
        page_url="https://github.com/Noir-MD/Brick-Up/releases/tag/v0.2.0",
        executable_url=(
            "https://github.com/Noir-MD/Brick-Up/releases/download/"
            "v0.2.0/BrickUp.exe"
        ),
        executable_size=len(content),
        digest=digest,
        checksum_url=None,
    )
    monkeypatch.setattr(update, "_get_latest_release", lambda: release)
    monkeypatch.setattr(update, "default_data_dir", lambda: tmp_path)
    monkeypatch.setattr(
        update,
        "urlopen",
        lambda request, timeout: FakeResponse(content, release.executable_url),
    )

    path, downloaded_release = update.download_update()

    assert path.read_bytes() == content
    assert downloaded_release == release


def test_download_update_discards_an_exe_with_the_wrong_checksum(tmp_path, monkeypatch):
    content = b"untrusted update"
    release = update.Release(
        version="0.2.0",
        version_parts=(0, 2, 0),
        page_url="https://github.com/Noir-MD/Brick-Up/releases/tag/v0.2.0",
        executable_url=(
            "https://github.com/Noir-MD/Brick-Up/releases/download/"
            "v0.2.0/BrickUp.exe"
        ),
        executable_size=len(content),
        digest="0" * 64,
        checksum_url=None,
    )
    monkeypatch.setattr(update, "_get_latest_release", lambda: release)
    monkeypatch.setattr(update, "default_data_dir", lambda: tmp_path)
    monkeypatch.setattr(
        update,
        "urlopen",
        lambda request, timeout: FakeResponse(content, release.executable_url),
    )

    with pytest.raises(update.UpdateError, match="Checksum SHA-256"):
        update.download_update()

    assert not list((tmp_path / "updates").glob("*.exe"))
    assert not list((tmp_path / "updates").glob("*.part"))
