#!/usr/bin/env python3
"""Approve the Android installer for the isolated OPUS updater QA package."""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as XML
from pathlib import Path

PACKAGE = "app.opus.music.updatertest"
INSTALLERS = {"com.google.android.packageinstaller", "com.android.packageinstaller",
              "com.google.android.permissioncontroller", "com.android.permissioncontroller"}


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=25)


def version():
    output = adb("shell", "dumpsys", "package", PACKAGE)
    match = re.search(r"\bversionCode=(\d+)", output)
    return int(match[1]) if match else None


def main():
    evidence = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    deadline = time.monotonic() + 120
    if version() != 1000:
        raise SystemExit("Expected QA 1000 before confirming the installer")
    tapped = False
    while time.monotonic() < deadline:
        if tapped and version() == 1001:
            print("Android installed the validated QA update through Package Installer.")
            return
        if not tapped:
            try:
                adb("shell", "uiautomator", "dump", "/sdcard/opus-updater.xml")
                xml = adb("shell", "cat", "/sdcard/opus-updater.xml")
                tree = XML.fromstring(xml)
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired, XML.ParseError):
                time.sleep(2)
                continue
            for node in tree.iter("node"):
                if node.get("package") not in INSTALLERS or node.get("text", "").lower() not in {"update", "install"}:
                    continue
                left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
                if evidence is not None:
                    (evidence / "installer-confirmation.xml").write_text(xml, encoding="utf-8")
                    screenshot = subprocess.check_output(["adb", "exec-out", "screencap", "-p"], timeout=25)
                    (evidence / "installer-confirmation.png").write_bytes(screenshot)
                adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                print(f"Confirmed the {node.get('text')} button in {node.get('package')}.", flush=True)
                tapped = True
                break
        time.sleep(2)
    raise SystemExit("Android Package Installer did not complete the 1000 → 1001 update")


if __name__ == "__main__":
    main()
