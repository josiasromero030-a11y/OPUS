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


def verify_data():
    # Read the persisted QA-only values after the normal Android installer
    # completed. The preserved 1001 APK is not an instrumentation target.
    if version() != 1001:
        raise SystemExit("Expected installed QA 1001 before checking persisted data")
    adb("root")
    adb("wait-for-device")
    if adb("shell", "id", "-u").strip() != "0":
        raise SystemExit("The disposable QA emulator must allow readback of the test preferences")
    directory = f"/data/user/0/{PACKAGE}/shared_prefs"
    marker = XML.fromstring(adb("shell", "cat", f"{directory}/opus_update_qa.xml"))
    settings = XML.fromstring(adb("shell", "cat", f"{directory}/settings.xml"))
    if (marker.findtext("string[@name='library_marker']") != "opus-qa" or
            settings.find("boolean[@name='auto_update_check'][@value='false']") is None):
        raise SystemExit("QA 1001 did not preserve the seeded marker and update preference")
    print("QA 1001 preserved the data marker and disabled automatic update preference.")


def capture_screen(evidence, name, xml=None):
    if evidence is None:
        return
    if xml is not None:
        (evidence / f"{name}.xml").write_text(xml, encoding="utf-8")
    try:
        screenshot = subprocess.check_output(["adb", "exec-out", "screencap", "-p"], timeout=10)
        (evidence / f"{name}.png").write_bytes(screenshot)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        print(f"Could not capture the Android installer screen: {error}", flush=True)


def main():
    if sys.argv[1:] == ["--verify-data"]:
        verify_data()
        return
    evidence = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    deadline = time.monotonic() + 120
    if version() != 1000:
        raise SystemExit("Expected QA 1000 before confirming the installer")
    tapped = False
    last_xml = None
    last_error = None
    while time.monotonic() < deadline:
        if tapped and version() == 1001:
            print("Android installed the validated QA update through Package Installer.")
            return
        if not tapped:
            try:
                adb("shell", "uiautomator", "dump", "/sdcard/opus-updater.xml")
                xml = adb("shell", "cat", "/sdcard/opus-updater.xml")
                tree = XML.fromstring(xml)
                last_xml = xml
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired, XML.ParseError) as error:
                last_error = error
                time.sleep(2)
                continue
            for node in tree.iter("node"):
                if node.get("package") not in INSTALLERS or node.get("text", "").lower() not in {"update", "install"}:
                    continue
                left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
                capture_screen(evidence, "installer-confirmation", xml)
                adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                print(f"Confirmed the {node.get('text')} button in {node.get('package')}.", flush=True)
                tapped = True
                break
        time.sleep(2)
    capture_screen(evidence, "installer-unfinished", last_xml)
    if last_error is not None:
        print(f"Most recent UI inspection error: {last_error}", flush=True)
    print(f"Installer confirmation tapped={tapped}, installed version={version()}", flush=True)
    raise SystemExit("Android Package Installer did not complete the 1000 → 1001 update")


if __name__ == "__main__":
    main()
