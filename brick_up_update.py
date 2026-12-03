"""Check public GitHub releases and safely replace the running Windows EXE."""

from __future__ import annotations

import ctypes
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import Request, urlopen

import psutil

from brick_up_core import default_data_dir


APP_VERSION = "0.1.1"
REPOSITORY = "Noir-MD/Brick-Up"
RELEASES_API_URL = f"https://api.github.com/repos/{REPOSITORY}/releases/latest"
MAX_UPDATE_BYTES = 250 * 1024 * 1024
MAX_METADATA_BYTES = 1024 * 1024
ALLOWED_DOWNLOAD_HOSTS = {
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
}


class UpdateError(RuntimeError):
    """A release could not be checked, downloaded, or verified."""


@dataclass(frozen=True)
class Release:
    version: str
    version_parts: tuple[int, int, int]
    page_url: str
    executable_url: str
    executable_size: int
    digest: str | None
    checksum_url: str | None


def _parse_version(value: object) -> tuple[str, tuple[int, int, int]]:
    if not isinstance(value, str):
        raise UpdateError("Tag rilis GitHub harus menggunakan versi x.y.z.")
    match = re.fullmatch(r"[vV]?(\d+)\.(\d+)\.(\d+)", value)
    if match is None:
        raise UpdateError("Tag rilis GitHub harus menggunakan versi x.y.z, misalnya v0.1.1.")
    return value.lstrip("vV"), (
        int(match.group(1)),
        int(match.group(2)),
        int(match.group(3)),
    )


def _request(url: str, *, api: bool = False) -> Request:
    headers = {"User-Agent": f"BrickUp/{APP_VERSION}"}
    if api:
        headers["Accept"] = "application/vnd.github+json"
        headers["X-GitHub-Api-Version"] = "2022-11-28"
    return Request(url, headers=headers)


def _validate_download_url(url: object) -> str:
    if not isinstance(url, str):
        raise UpdateError("Tautan file pembaruan tidak valid.")
    parsed = urlparse(url)
    try:
        port = parsed.port
    except ValueError as error:
        raise UpdateError("Port tautan file pembaruan tidak valid.") from error
    if (
        parsed.scheme != "https"
        or parsed.hostname not in ALLOWED_DOWNLOAD_HOSTS
        or port not in (None, 443)
        or parsed.username is not None
        or parsed.password is not None
    ):
        raise UpdateError("File pembaruan bukan berasal dari GitHub Releases yang aman.")
    return url


def _read_small_download(url: str, max_bytes: int) -> bytes:
    _validate_download_url(url)
    try:
        with urlopen(_request(url), timeout=30) as response:
            _validate_download_url(response.geturl())
            content = response.read(max_bytes + 1)
    except HTTPError as error:
        raise UpdateError(f"GitHub gagal mengirim file checksum (HTTP {error.code}).") from error
    except URLError as error:
        raise UpdateError(f"Tidak dapat menghubungi GitHub: {error.reason}") from error
    if len(content) > max_bytes:
        raise UpdateError("File checksum pembaruan terlalu besar.")
    return content


def _release_from_payload(payload: object) -> Release:
    if not isinstance(payload, dict):
        raise UpdateError("Respons GitHub Releases tidak valid.")
    version, version_parts = _parse_version(payload.get("tag_name"))

    page_url = payload.get("html_url")
    try:
        parsed_page_url = urlparse(page_url) if isinstance(page_url, str) else None
        page_port = parsed_page_url.port if parsed_page_url is not None else None
    except ValueError as error:
        raise UpdateError("Tautan halaman rilis GitHub tidak valid.") from error
    if (
        parsed_page_url is None
        or parsed_page_url.scheme != "https"
        or parsed_page_url.hostname != "github.com"
        or page_port not in (None, 443)
        or parsed_page_url.username is not None
        or parsed_page_url.password is not None
        or not parsed_page_url.path.startswith(f"/{REPOSITORY}/releases/")
    ):
        raise UpdateError("Tautan halaman rilis GitHub tidak valid.")

    assets = payload.get("assets")
    if not isinstance(assets, list):
        raise UpdateError("Rilis GitHub tidak memiliki daftar file yang valid.")
    executable = next(
        (
            asset
            for asset in assets
            if isinstance(asset, dict) and asset.get("name") == "BrickUp.exe"
        ),
        None,
    )
    checksum = next(
        (
            asset
            for asset in assets
            if isinstance(asset, dict) and asset.get("name") == "BrickUp.exe.sha256"
        ),
        None,
    )
    if executable is None:
        raise UpdateError("Rilis GitHub belum menyertakan file BrickUp.exe.")

    size = executable.get("size")
    if isinstance(size, bool) or not isinstance(size, int) or not 1 <= size <= MAX_UPDATE_BYTES:
        raise UpdateError("Ukuran file BrickUp.exe pada rilis tidak valid.")

    digest_value = executable.get("digest")
    digest = None
    if isinstance(digest_value, str):
        match = re.fullmatch(r"sha256:([a-fA-F0-9]{64})", digest_value)
        if match is None:
            raise UpdateError("Checksum SHA-256 file BrickUp.exe tidak valid.")
        digest = match.group(1).lower()

    checksum_url = None
    if digest is None and checksum is not None:
        checksum_url = _validate_download_url(checksum.get("browser_download_url"))
    if digest is None and checksum_url is None:
        raise UpdateError(
            "Rilis harus menyertakan digest SHA-256 GitHub atau file BrickUp.exe.sha256."
        )

    executable_url = _validate_download_url(executable.get("browser_download_url"))
    return Release(
        version=version,
        version_parts=version_parts,
        page_url=page_url,
        executable_url=executable_url,
        executable_size=size,
        digest=digest,
        checksum_url=checksum_url,
    )


def _get_latest_release() -> Release:
    try:
        with urlopen(_request(RELEASES_API_URL, api=True), timeout=15) as response:
            raw_payload = response.read(MAX_METADATA_BYTES + 1)
    except HTTPError as error:
        if error.code == 404:
            raise UpdateError(
                f"Tidak ada rilis publik yang dapat diakses di {REPOSITORY}. "
                "Pastikan repositori publik dan sudah memiliki GitHub Release."
            ) from error
        raise UpdateError(f"Pemeriksaan GitHub Releases gagal (HTTP {error.code}).") from error
    except URLError as error:
        raise UpdateError(f"Tidak dapat menghubungi GitHub: {error.reason}") from error
    if len(raw_payload) > MAX_METADATA_BYTES:
        raise UpdateError("Metadata GitHub Release terlalu besar.")
    try:
        payload = json.loads(raw_payload.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise UpdateError("Respons GitHub Releases bukan JSON yang valid.") from error
    return _release_from_payload(payload)


def check_for_update() -> dict[str, object]:
    release = _get_latest_release()
    _, current_parts = _parse_version(APP_VERSION)
    return {
        "current_version": APP_VERSION,
        "latest_version": release.version,
        "update_available": release.version_parts > current_parts,
        "release_url": release.page_url,
        "can_install": bool(getattr(sys, "frozen", False)),
    }


def _sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _checksum_from_sidecar(url: str) -> str:
    try:
        text = _read_small_download(url, 2048).decode("ascii")
    except UnicodeDecodeError as error:
        raise UpdateError("File checksum harus berupa teks ASCII.") from error
    match = re.search(r"\b([a-fA-F0-9]{64})\b", text)
    if match is None:
        raise UpdateError("File BrickUp.exe.sha256 tidak berisi checksum SHA-256.")
    return match.group(1).lower()


def download_update() -> tuple[Path, Release]:
    release = _get_latest_release()
    _, current_parts = _parse_version(APP_VERSION)
    if release.version_parts <= current_parts:
        raise UpdateError("Brick Up sudah menggunakan versi terbaru.")

    expected_digest = release.digest
    if expected_digest is None and release.checksum_url is not None:
        expected_digest = _checksum_from_sidecar(release.checksum_url)

    update_dir = default_data_dir() / "updates"
    update_dir.mkdir(parents=True, exist_ok=True)
    target = update_dir / f"BrickUp-{release.version}.exe"
    temporary = target.with_suffix(".exe.part")
    digest = hashlib.sha256()
    downloaded = 0

    try:
        with urlopen(_request(release.executable_url), timeout=60) as response:
            _validate_download_url(response.geturl())
            content_length = response.headers.get("Content-Length")
            if content_length is not None:
                try:
                    declared_size = int(content_length)
                except ValueError as error:
                    raise UpdateError("Ukuran file pembaruan pada respons tidak valid.") from error
                if declared_size < 0 or declared_size > MAX_UPDATE_BYTES:
                    raise UpdateError("File pembaruan melebihi batas ukuran yang diizinkan.")
            with temporary.open("wb") as output:
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    downloaded += len(chunk)
                    if downloaded > MAX_UPDATE_BYTES:
                        raise UpdateError("File pembaruan melebihi batas ukuran yang diizinkan.")
                    digest.update(chunk)
                    output.write(chunk)
    except HTTPError as error:
        temporary.unlink(missing_ok=True)
        raise UpdateError(f"Unduhan pembaruan gagal (HTTP {error.code}).") from error
    except URLError as error:
        temporary.unlink(missing_ok=True)
        raise UpdateError(f"Tidak dapat mengunduh pembaruan dari GitHub: {error.reason}") from error
    except (OSError, UpdateError, ValueError):
        temporary.unlink(missing_ok=True)
        raise

    try:
        if downloaded != release.executable_size:
            raise UpdateError("Ukuran file unduhan tidak sama dengan metadata GitHub.")
        if digest.hexdigest() != expected_digest:
            raise UpdateError("Checksum SHA-256 file pembaruan tidak cocok.")
        os.replace(temporary, target)
    except (OSError, UpdateError):
        temporary.unlink(missing_ok=True)
        raise
    return target, release


def launch_update_helper(staged_executable: Path) -> None:
    if not getattr(sys, "frozen", False):
        raise UpdateError("Pembaruan otomatis hanya tersedia pada versi EXE.")
    current_executable = Path(sys.executable).resolve()
    if current_executable.name.casefold() != "brickup.exe":
        raise UpdateError("Jalankan pembaruan dari file BrickUp.exe.")
    staged_executable = staged_executable.resolve()
    if not staged_executable.is_file():
        raise UpdateError("File pembaruan yang sudah diunduh tidak ditemukan.")
    subprocess.Popen(
        [
            str(current_executable),
            "--apply-update",
            str(os.getpid()),
            str(current_executable),
            str(staged_executable),
            _sha256_file(staged_executable),
        ],
        cwd=str(current_executable.parent),
        stdin=subprocess.DEVNULL,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        creationflags=subprocess.CREATE_NO_WINDOW,
        close_fds=True,
    )


def _show_update_error(message: str) -> None:
    ctypes.windll.user32.MessageBoxW(None, message, "Brick Up updater", 0x10)


def apply_update(
    parent_pid: int,
    target_path: str,
    staged_path: str,
    expected_digest: str,
) -> int:
    if not getattr(sys, "frozen", False):
        return 2
    target = Path(target_path).resolve()
    staged = Path(staged_path).resolve()
    running_executable = Path(sys.executable).resolve()
    update_dir = (default_data_dir() / "updates").resolve()
    if (
        target != running_executable
        or target.name.casefold() != "brickup.exe"
        or parent_pid <= 0
        or not re.fullmatch(r"[a-fA-F0-9]{64}", expected_digest)
        or not staged.is_file()
        or staged.parent != update_dir
    ):
        _show_update_error("Argumen pembaruan tidak valid; Brick Up tidak diubah.")
        return 2

    try:
        try:
            psutil.Process(parent_pid).wait(timeout=60)
        except psutil.NoSuchProcess:
            pass
        except psutil.TimeoutExpired as error:
            raise UpdateError(
                "Brick Up belum tertutup. Tutup aplikasi lalu coba pembaruan lagi."
            ) from error

        if _sha256_file(staged) != expected_digest.lower():
            raise UpdateError("Checksum file pembaruan berubah; Brick Up tidak diubah.")

        temporary_target = target.with_name(f".{target.stem}-{os.getpid()}.tmp")
        try:
            shutil.copyfile(staged, temporary_target)
            if _sha256_file(temporary_target) != expected_digest.lower():
                raise UpdateError("Salinan pembaruan tidak lolos pemeriksaan checksum.")
            os.replace(temporary_target, target)
        finally:
            temporary_target.unlink(missing_ok=True)
        staged.unlink(missing_ok=True)
        subprocess.Popen([str(target)], cwd=str(target.parent), close_fds=True)
    except (OSError, psutil.Error, UpdateError) as error:
        _show_update_error(
            f"Pembaruan otomatis gagal: {error}\n\n"
            "Pastikan file BrickUp.exe berada di folder yang dapat ditulis."
        )
        return 1
    return 0
