#!/usr/bin/env python3
"""Verify that all required Pro plugin hooks and build config remain intact."""

from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

CHECKS: dict[str, list[str]] = {
    "android/app/build.gradle": [
        "src/pro/java",
        "cn.crossdesk.mobile.pro",
    ],
    "android/native/xmake.lua": [
        "-Wl,--no-undefined",
        "cursor_image_decode.cpp",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/ProBridge.java": [
        "class ProBridge",
        "isPluginEnabled",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java": [
        "proSettingsPage()",
        "ProSettingsPlugin.renderPage",
        "BACK_GESTURE",
        "FORCE_LANDSCAPE",
        "toggleFillScreen",
        "promptFileBrowser",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/SessionControls.java": [
        "ProStatsHudPlugin",
        "ProSideBarPlugin",
        "ProClassicMousePlugin",
        "ProThumbSplitMousePlugin",
        "ProFileBrowserPlugin",
        "dismissPanelOnBack()",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/RemoteVideoView.java": [
        "proViewportGap",
        "proThumbMouseSink",
        "moveVirtualMouse",
        "LONG_PRESS_RIGHT_CLICK",
        "POINTER_ACCEL",
        "SHOW_LOCAL_CURSOR",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/RemoteKeyboard.java": [
        "proImeTab",
        "proCompTab",
        "proShortTab",
    ],
    "android/app/src/main/java/cn/crossdesk/mobile/RemoteViewport.java": [
        "fillScreen",
        "panForVirtualMouse",
    ],
}


def main() -> int:
    failures: list[str] = []
    for rel_path, tokens in CHECKS.items():
        file_path = ROOT / rel_path
        if not file_path.exists():
            failures.append(f"Missing file: {rel_path}")
            continue
        content = file_path.read_text(encoding="utf-8")
        for token in tokens:
            if token not in content:
                failures.append(f"{rel_path}: missing hook anchor '{token}'")

    if failures:
        print("Pro hook verification failed:", file=sys.stderr)
        for item in failures:
            print(f"  - {item}", file=sys.stderr)
        return 1

    print(f"All Pro hook checks passed ({len(CHECKS)} files verified).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
