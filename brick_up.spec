# -*- mode: python ; coding: utf-8 -*-

from pathlib import Path

from PyInstaller.utils.hooks import collect_submodules


project_dir = Path(SPECPATH)
assets = ["brick_up.html", "brick_up.css", "brick_up.js"]

analysis = Analysis(
    [str(project_dir / "brick_up_server.py")],
    pathex=[str(project_dir)],
    binaries=[],
    datas=[(str(project_dir / asset), ".") for asset in assets],
    hiddenimports=collect_submodules("bleak.backends.winrt"),
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=[],
    noarchive=False,
)
pyz = PYZ(analysis.pure)
exe = EXE(
    pyz,
    analysis.scripts,
    analysis.binaries,
    analysis.datas,
    [],
    name="BrickUp",
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=False,
    console=True,
    disable_windowed_traceback=False,
)
