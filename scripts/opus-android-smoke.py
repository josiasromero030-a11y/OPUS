#!/usr/bin/env python3
"""Run identical launcher and embedded-lyrics checks against signed debug APKs on a CI emulator."""
import argparse
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.mochyy.mochymusic.debug"
ACTIVITY = f"{PACKAGE}/com.mochyy.mochymusic.IconDefault"
FIXTURE = "/sdcard/Music/opus-qa.mp3"


def adb(*args, timeout=45, **kwargs):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout, **kwargs).stdout


def seed(path, content):
    adb("exec-in", "run-as", PACKAGE, "sh", "-c", f"'cat > {path}'", input=content)


def save_log(directory, name, *args):
    (directory / name).write_bytes(adb(*args))


def capture(directory, name):
    save_log(directory, name + ".png", "exec-out", "screencap", "-p")


def launch(directory, label):
    startup = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c",
                  "android.intent.category.LAUNCHER", "-n", ACTIVITY, timeout=120)
    (directory / (label + "-startup.txt")).write_bytes(startup)
    if b"Status: ok" not in startup:
        save_log(directory, label + "-anr.txt", "shell", "dumpsys", "dropbox", "--print", "data_app_anr")
        raise RuntimeError(f"No arrancó {label}. Consultar el resultado de am start")
    time.sleep(8)
    save_log(directory, label + "-frames.txt", "shell", "dumpsys", "gfxinfo", PACKAGE, "framestats")
    capture(directory, label)


def window(directory):
    adb("shell", "uiautomator", "dump", "/sdcard/opus-smoke.xml", timeout=15)
    xml = adb("exec-out", "cat", "/sdcard/opus-smoke.xml")
    (directory / "last-window.xml").write_bytes(xml)
    return ET.fromstring(xml)


def click(labels, directory, *, long_press=False, attempts=4):
    for _ in range(attempts):
        try:
            for element in window(directory).iter("node"):
                if labels.isdisjoint([element.get("text"), element.get("content-desc")]):
                    continue
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", element.attrib["bounds"]))
                if x2 > x1 and y2 > y1:
                    point = str((x1 + x2) // 2), str((y1 + y2) // 2)
                    if long_press:
                        adb("shell", "input", "swipe", *point, *point, "900")
                    else:
                        adb("shell", "input", "tap", *point)
                    return True
        except (subprocess.SubprocessError, ET.ParseError):
            time.sleep(1)
    return False


def log_errors(directory):
    raw = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    (directory / "logcat-crash.txt").write_text(raw)
    report = subprocess.run(
        ["adb", "shell", "-T", "run-as", PACKAGE, "cat", "files/last_crash.txt"],
        capture_output=True, timeout=15,
    )
    has_report = report.returncode == 0 and b"crash report" in report.stdout.split(b"\n", 1)[0].lower()
    if has_report:
        (directory / "last-crash.txt").write_bytes(report.stdout)
    # OPUS's uncaught handler can exit before Android writes to the crash buffer.
    main = adb("logcat", "-d", "-s", "MochyCrash:E", "AndroidRuntime:E", "OpusVintageLyrics:E")
    (directory / "logcat-opus.txt").write_bytes(main)
    return has_report or bool(re.search(rf"Process: {re.escape(PACKAGE)}(?:,|\s)", raw))


def exercise(apk, directory, media):
    directory.mkdir(parents=True, exist_ok=True)
    if PACKAGE.encode() in adb("shell", "pm", "list", "packages", PACKAGE):
        adb("uninstall", PACKAGE)
    adb("install", "-g", str(apk), timeout=180)
    adb("logcat", "-c")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files/datastore", "shared_prefs", "no_backup")
    adb("shell", "run-as", PACKAGE, "touch", "no_backup/setup_wizard_completed")
    seed("shared_prefs/podium_guide.xml", b'<map><int name="version" value="2"/><boolean name="seen" value="true"/></map>')
    seed("shared_prefs/opus_vintage_device.xml",
         b'<map><string name="lyrics_theme">CONTINUOUS_LINE</string><boolean name="nostalgic_now_playing" value="false"/></map>')
    # AndroidX PreferenceMap, one boolean key. No account or consent is seeded.
    seed("files/datastore/settings.preferences_pb", b"\x0a\x14\x0a\x0esetupCompleted\x12\x02\x08\x01")

    launch(directory, "modern-cold")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    launch(directory, "modern-warm")

    adb("shell", "mkdir", "-p", "/sdcard/Music")
    adb("push", str(media), FIXTURE)
    save_log(directory, "import-intent.txt", "shell", "am", "start", "-W", "-n", ACTIVITY,
             "-a", "android.intent.action.SEND", "-t", "audio/mpeg",
             "--eu", "android.intent.extra.STREAM", "file://" + FIXTURE)
    time.sleep(4)
    adb("shell", "am", "force-stop", PACKAGE)
    # Preferences protobuf: field 1 contains a string key and a Value whose string is field 5.
    dark_mode_off = b"\x0a\x11\x0a\x08darkMode\x12\x05\x2a\x03OFF"
    seed("files/datastore/settings.preferences_pb", b"\x0a\x14\x0a\x0esetupCompleted\x12\x02\x08\x01" + dark_mode_off)
    launch(directory, "modern-light")
    if click({"Settings", "Configuración", "Ajustes"}, directory, attempts=2):
        time.sleep(2)
        capture(directory, "modern-settings-light")
    adb("shell", "am", "force-stop", PACKAGE)
    seed("shared_prefs/opus_interface_mode.xml", b'<map><boolean name="vintage" value="true"/></map>')
    launch(directory, "vintage-cold")

    for labels in ({"Local Music"}, {"Songs"}, {"OPUS QA embedded"}):
        if not click(labels, directory):
            raise RuntimeError(f"No se encontró la acción esperada {labels}")
        time.sleep(1)
    for index in range(2):
        if not click({"Lyrics", "Letras"}, directory, attempts=2):
            opened = click({"More", "More options"}, directory, attempts=2)
            if not opened:
                opened = click({"Center", "Select", "Centro"}, directory, long_press=True, attempts=2)
            if not opened or not click({"Lyrics", "Letras"}, directory):
                raise RuntimeError("Letras no estuvo disponible en la jerarquía de accesibilidad")
        time.sleep(2)
        capture(directory, f"vintage-lyrics-{index + 1}")
        if log_errors(directory):
            return "FATAL EXCEPTION"
        adb("shell", "uiautomator", "dump", "/sdcard/opus-smoke.xml")
        xml = adb("exec-out", "cat", "/sdcard/opus-smoke.xml")
        (directory / "lyrics-window.xml").write_bytes(xml)
        if not any(fragment.encode() in xml for fragment in ("Hola", "segunda línea")):
            raise RuntimeError("La jerarquía no confirmó ninguna de las letras embebidas de la pista")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)
    return "Letras abiertas dos veces"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("output", type=Path)
    options = parser.parse_args()
    options.output.mkdir(parents=True, exist_ok=True)
    media = options.output / "fixture.mp3"
    subprocess.run([
        "ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=330:duration=120",
        "-c:a", "libmp3lame", "-metadata", "title=OPUS QA embedded", "-metadata", "artist=OPUS QA",
        "-metadata", "lyrics=[00:00.00]<00:00.00>Hola <00:00.50>世界\n[00:04.00]Una segunda línea",
        str(media),
    ], check=True, timeout=40)
    outcomes = {}
    for label, apk in (("base", options.baseline), ("candidate", options.candidate)):
        directory = options.output / label
        try:
            outcomes[label] = exercise(apk, directory, media)
        except subprocess.CalledProcessError as failure:
            stderr = failure.stderr.decode(errors="replace") if failure.stderr else ""
            outcomes[label] = f"{failure}: {stderr.strip()[:500]}"
        except (RuntimeError, ValueError, subprocess.SubprocessError) as failure:
            outcomes[label] = str(failure)
        finally:
            if log_errors(directory):
                outcomes[label] = "FATAL EXCEPTION"
    (options.output / "outcomes.txt").write_text(json.dumps(outcomes, ensure_ascii=False, indent=2) + "\n")
    print(outcomes)
    media.unlink()
    if outcomes["candidate"] != "Letras abiertas dos veces":
        raise SystemExit("La validación Android no se completó. Consultar el artefacto de evidencia.")


if __name__ == "__main__":
    main()
