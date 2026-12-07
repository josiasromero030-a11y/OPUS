#!/usr/bin/env python3
"""Run selected checks against signed debug APKs on a CI emulator."""
import argparse
import base64
import json
import os
import re
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.mochyy.mochymusic.debug"
ACTIVITY = f"{PACKAGE}/com.mochyy.mochymusic.IconDefault"
FIXTURE = "/sdcard/Music/opus-qa.flac"


def adb(*args, timeout=45, **kwargs):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout, **kwargs).stdout


def seed(path, content):
    encoded = base64.b64encode(content).decode("ascii")
    command = shlex.quote(f"printf %s {encoded} | base64 -d > {shlex.quote(path)}")
    adb("shell", "run-as", PACKAGE, "sh", "-c", command)
    if adb("exec-out", "run-as", PACKAGE, "cat", path) != content:
        raise RuntimeError(f"La preferencia de prueba {path} no se guardó completa")


def save_log(directory, name, *args):
    (directory / name).write_bytes(adb(*args))


def capture(directory, name):
    save_log(directory, name + ".png", "exec-out", "screencap", "-p")


def launch(directory, label, *, settle=8, capture_evidence=True):
    startup = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c",
                  "android.intent.category.LAUNCHER", "-n", ACTIVITY, timeout=120)
    (directory / (label + "-startup.txt")).write_bytes(startup)
    if b"Status: ok" not in startup:
        save_log(directory, label + "-anr.txt", "shell", "dumpsys", "dropbox", "--print", "data_app_anr")
        raise RuntimeError(f"No arrancó {label}. Consultar el resultado de am start")
    time.sleep(settle)
    if capture_evidence:
        save_log(directory, label + "-frames.txt", "shell", "dumpsys", "gfxinfo", PACKAGE, "framestats")
        capture(directory, label)


def window(directory):
    for attempt in range(3):
        try:
            adb("shell", "rm", "-f", "/sdcard/opus-smoke.xml")
            adb("shell", "uiautomator", "dump", "/sdcard/opus-smoke.xml", timeout=15)
            xml = adb("exec-out", "cat", "/sdcard/opus-smoke.xml")
            parsed = ET.fromstring(xml)
            (directory / "last-window.xml").write_bytes(xml)
            return parsed
        except (ET.ParseError, subprocess.SubprocessError):
            if attempt == 2:
                raise
            time.sleep(1)


def click(labels, directory, *, long_press=False, attempts=4, widget_class=None):
    for _ in range(attempts):
        try:
            for element in window(directory).iter("node"):
                matches_class = widget_class is not None and element.get("class") == widget_class
                if not matches_class and labels.isdisjoint([element.get("text"), element.get("content-desc")]):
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


def has_text(labels, directory):
    return any(not labels.isdisjoint([node.get("text"), node.get("content-desc")])
               for node in window(directory).iter("node"))


def scroll(direction="down"):
    height = int(os.environ.get("OPUS_QA_HEIGHT", "1600"))
    x = str(round(height * 0.22))
    lower, upper = str(round(height * 0.725)), str(round(height * 0.30))
    start, end = (lower, upper) if direction == "down" else (upper, lower)
    adb("shell", "input", "swipe", x, start, x, end, "420")


def scroll_to(labels, directory, *, activate=False, swipes=3):
    for index in range(swipes + 1):
        if activate:
            if click(labels, directory, attempts=1):
                return True
        elif has_text(labels, directory):
            return True
        if index < swipes:
            scroll()
    return False


SETTINGS_GROUP = {"Playback and audio", "Reproducción y audio"}
SETTINGS_SCREENS = ("settings", "modules", "discord", "devices", "playback",
                    "network", "customisation", "storage", "providers")


def open_settings_from_profile(directory):
    open_settings = {"Open settings", "Abrir ajustes", "Abrir configuración"}
    if not click({"Profile", "Perfil"}, directory, attempts=2):
        click({"Settings", "Ajustes", "Configuración"}, directory, attempts=2)
    time.sleep(1)
    if scroll_to(open_settings, directory, activate=True):
        time.sleep(1)
    return has_text(SETTINGS_GROUP, directory)


def audit_settings(directory, theme, requested):
    captures = []
    if not open_settings_from_profile(directory):
        return captures
    if "settings" in requested:
        capture(directory, f"modern-{theme}-settings")
        captures.append("settings")
    screens = (
        ("modules", {"Modules", "Módulos"}, {"Add module", "Add a module", "Añadir módulo", "Modules", "Módulos"}),
        ("discord", {"Integrations", "Integraciones"}, {"Discord", "Discord Integration", "Integración de Discord"}),
        ("devices", {"Device integration", "Integración de dispositivos"}, {"Add more devices here", "Añadir más dispositivos aquí"}),
        ("playback", {"Playback", "Reproducción"}, {"When a song won't play", "Cuando una canción no se reproduce"}),
        ("network", {"App behaviour", "Comportamiento de la app"}, {"Network & data", "Red y datos"}),
        ("customisation", {"Customisation", "Personalización"}, {"Customisation", "Personalización", "Customize", "Personalizar"}),
        ("storage", {"Storage", "Almacenamiento"}, {"Storage", "Almacenamiento"}),
    )
    for name, labels, expected in screens:
        if name not in requested:
            continue
        for _ in range(2):
            scroll("up")
        if not has_text(SETTINGS_GROUP, directory) and not open_settings_from_profile(directory):
            adb("shell", "input", "keyevent", "KEYCODE_BACK")
            if not has_text(SETTINGS_GROUP, directory) and not open_settings_from_profile(directory):
                continue
        if name == "devices":
            # Accessibility still reports this row when the floating tab bar covers it.
            scroll()
        if not scroll_to(labels, directory, activate=True):
            continue
        time.sleep(1)
        if name == "discord":
            if not scroll_to(expected, directory, activate=True):
                adb("shell", "input", "keyevent", "KEYCODE_BACK")
                continue
            time.sleep(1)
            expected = {"Discord"}
        if scroll_to(expected, directory):
            capture(directory, f"modern-{theme}-{name}")
            (directory / f"modern-{theme}-{name}.xml").write_bytes((directory / "last-window.xml").read_bytes())
            captures.append(name)
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
    if "providers" in requested:
        if any(name != "providers" for name in requested):
            # The Settings tab remembers its collapsed header between routes.
            adb("shell", "am", "force-stop", PACKAGE)
            launch(directory, f"modern-audit-{theme}-providers-start")
            if not open_settings_from_profile(directory):
                return captures
        # The placeholder is drawn separately and is absent from the UIAutomator tree.
        if not click(set(), directory, widget_class="android.widget.EditText"):
            return captures
        # Searching for "import" also exposes a Device integration result whose
        # secondary label is "Import & sync". Spotify matches the import entry.
        adb("shell", "input", "text", "spotify")
        import_sync = {"Import & sync", "Importar y sincronizar"}
        import_button = {"Import", "Importar"}
        provider_heading = {"Sign in and choose", "Iniciar sesión y elegir"}
        if not click(import_sync, directory):
            return captures
        print("Opened the Experimental settings result for the import query")
        if not scroll_to(import_sync, directory, activate=True):
            return captures
        print("Opened Import & sync from Experimental settings")
        if not scroll_to(import_button, directory, activate=True):
            return captures
        if scroll_to(provider_heading, directory):
            capture(directory, f"modern-{theme}-providers")
            (directory / f"modern-{theme}-providers.xml").write_bytes((directory / "last-window.xml").read_bytes())
            captures.append("providers")
    return captures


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


def prepare_apk(apk, directory, dark_mode, *, username=None):
    directory.mkdir(parents=True, exist_ok=True)
    if PACKAGE.encode() in adb("shell", "pm", "list", "packages", PACKAGE):
        adb("uninstall", PACKAGE)
    adb("install", "-g", str(apk), timeout=180)
    adb("logcat", "-c")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files/datastore", "shared_prefs", "no_backup")
    adb("shell", "run-as", PACKAGE, "touch", "no_backup/setup_wizard_completed")
    seed("shared_prefs/podium_guide.xml", b'<map><int name="version" value="2"/><boolean name="seen" value="true"/></map>')
    if username is None:
        seed("shared_prefs/opus_vintage_device.xml",
             b'<map><string name="lyrics_theme">CONTINUOUS_LINE</string><boolean name="nostalgic_now_playing" value="false"/></map>')

    # AndroidX PreferenceMap, with short ASCII values for this test install.
    def string_preference(key, value):
        encoded = bytes([0x2A, len(value)]) + value
        entry = bytes([0x0A, len(key)]) + key + bytes([0x12, len(encoded)]) + encoded
        return bytes([0x0A, len(entry)]) + entry

    preferences = b"\x0a\x14\x0a\x0esetupCompleted\x12\x02\x08\x01" + string_preference(b"darkMode", dark_mode)
    if username is not None:
        preferences += string_preference(b"username", username)
    seed("files/datastore/settings.preferences_pb", preferences)


def exercise(directory, media):
    launch(directory, "modern-cold")
    if has_text({"Terms of Use", "Términos de uso"}, directory):
        raise RuntimeError("El arranque alcanzó la pantalla de términos. La prueba no registra consentimientos en nombre del usuario.")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    launch(directory, "modern-warm")
    adb("shell", "mkdir", "-p", "/sdcard/Music")
    adb("push", str(media), FIXTURE)
    save_log(directory, "import-intent.txt", "shell", "am", "start", "-W", "-n", ACTIVITY,
             "-a", "android.intent.action.SEND", "-t", "audio/flac",
             "--eu", "android.intent.extra.STREAM", "file://" + FIXTURE)
    time.sleep(4)
    adb("shell", "am", "force-stop", PACKAGE)
    seed("shared_prefs/opus_interface_mode.xml", b'<map><boolean name="vintage" value="true"/></map>')
    launch(directory, "vintage-cold")

    for labels in ({"Local Music"}, {"Songs"}, {"OPUS QA embedded"}):
        if not scroll_to(labels, directory, activate=True):
            raise RuntimeError(f"No se encontró la acción esperada {labels}")
        time.sleep(1)
    time.sleep(3)
    capture(directory, "vintage-now-playing")
    save_log(directory, "vintage-media-session.txt", "shell", "dumpsys", "media_session")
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
            if b"Find lyrics online?" in xml:
                raise RuntimeError("Letras abrió sin cierre, pero OPUS no encontró la letra embebida y pidió permiso para buscar en línea")
            raise RuntimeError("La jerarquía no confirmó ninguna de las letras embebidas de la pista")
        if not click({"Menu", "Menú"}, directory, attempts=1):
            adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)
    return "Letras abiertas dos veces"


def navigation(directory, startup_samples=1):
    for index in range(1, startup_samples + 1):
        adb("shell", "am", "force-stop", PACKAGE)
        launch(directory, f"modern-cold-{index}", capture_evidence=index == startup_samples)
        if index == 1 and has_text({"Terms of Use", "Términos de uso"}, directory):
            raise RuntimeError("El arranque alcanzó la pantalla de términos.")
        adb("shell", "input", "keyevent", "KEYCODE_HOME")
        launch(directory, f"modern-warm-{index}", settle=2, capture_evidence=index == startup_samples)
    save_log(directory, "launch-intro.txt", "logcat", "-d", "-s", "LaunchIntro:D")
    adb("shell", "dumpsys", "gfxinfo", PACKAGE, "reset")
    tabs = (
        ("search", {"Search", "Buscar"}),
        ("library", {"Your Library", "Tu biblioteca"}),
        ("home", {"Home", "Inicio"}),
        ("settings", {"Settings", "Ajustes", "Configuración"}),
    )
    for name, labels in tabs:
        if name == "settings":
            if not open_settings_from_profile(directory):
                raise RuntimeError("No se abrió Ajustes desde el perfil")
        elif not click(labels, directory):
            raise RuntimeError(f"No se pudo navegar a {name}")
        time.sleep(0.75)
        capture(directory, f"modern-tab-{name}")
        scroll()
    save_log(directory, "modern-navigation-frames.txt", "shell", "dumpsys", "gfxinfo", PACKAGE, "framestats")
    return "Inicio, Buscar, Biblioteca y Ajustes recorridos"


def check_update03(apk, directory):
    directory.mkdir(parents=True, exist_ok=True)
    media = directory / "appearance.flac"
    fixture_title = "U03 Glass"
    username = "OPUS QA"
    subprocess.run([
        "ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=330:duration=120",
        "-f", "lavfi", "-i", "color=c=red:s=128x128:r=1:d=1,drawbox=x=64:y=0:w=64:h=128:color=cyan:t=fill",
        "-map", "0:a", "-map", "1:v", "-c:a", "flac", "-c:v", "mjpeg",
        "-disposition:v", "attached_pic", "-metadata", f"title={fixture_title}", "-metadata", f"artist={username}",
        str(media),
    ], check=True, timeout=40)
    captures = []
    for theme, setting in (("light", b"OFF"), ("dark", b"ON")):
        evidence = directory / theme
        prepare_apk(apk, evidence, setting, username=username.encode())
        launch(evidence, "modern-home")
        if not click({"Profile", "Perfil"}, evidence):
            raise RuntimeError(f"No se abrió Perfil en el tema {theme}")
        time.sleep(2)
        capture(evidence, "profile-card")
        if not click({username}, evidence):
            raise RuntimeError(f"No se encontró la tarjeta de Perfil en el tema {theme}")
        time.sleep(2)
        if not scroll_to({"Total listens", "Escuchas totales"}, evidence):
            raise RuntimeError(f"No se abrió el detalle de Perfil en el tema {theme}")
        capture(evidence, "profile-detail")

        adb("shell", "am", "force-stop", PACKAGE)
        launch(evidence, "modern-relaunch")
        adb("shell", "mkdir", "-p", "/sdcard/Music")
        adb("push", str(media), FIXTURE)
        save_log(evidence, "import-intent.txt", "shell", "am", "start", "-W", "-n", ACTIVITY,
                 "-a", "android.intent.action.SEND", "-t", "audio/flac",
                 "--eu", "android.intent.extra.STREAM", "file://" + FIXTURE)
        time.sleep(5)
        if not click({"Your Library", "Tu biblioteca"}, evidence):
            raise RuntimeError(f"No se abrió Biblioteca para comprobar el minirreproductor ({theme})")
        time.sleep(1)
        if not scroll_to({"Songs", "Canciones"}, evidence, activate=True):
            raise RuntimeError(f"No se abrió la lista de canciones para comprobar el minirreproductor ({theme})")
        time.sleep(1)
        if not scroll_to({fixture_title}, evidence, activate=True):
            raise RuntimeError(f"No se encontró la pista de prueba en Biblioteca ({theme})")
        time.sleep(3)
        if not click({"Home", "Inicio"}, evidence):
            raise RuntimeError(f"La barra de navegación no está accesible ({theme})")
        time.sleep(2)
        if not has_text({fixture_title}, evidence):
            raise RuntimeError(f"No se encontró la pista en el minirreproductor ({theme})")
        capture(evidence, "home-glass-and-miniplayer")
        if log_errors(evidence):
            raise RuntimeError(f"Cierre inesperado durante la prueba de apariencia ({theme})")
        captures.append(theme)
    media.unlink()
    return captures


def check_update04(apk, directory):
    directory.mkdir(parents=True, exist_ok=True)
    media = directory / "u04-cover.flac"
    title, artist, album = "U04 Contrast", "OPUS QA Artist", "U04 Album"
    subprocess.run([
        "ffmpeg", "-loglevel", "error", "-y",
        "-f", "lavfi", "-i", "sine=frequency=330:duration=240",
        "-f", "lavfi", "-i", "color=c=red:s=128x128:r=1:d=1,drawbox=x=64:y=0:w=64:h=128:color=cyan:t=fill",
        "-map", "0:a", "-map", "1:v", "-c:a", "flac", "-c:v", "mjpeg", "-disposition:v", "attached_pic",
        "-metadata", f"title={title}", "-metadata", f"artist={artist}",
        "-metadata", f"album={album}", "-metadata", f"album_artist={artist}", str(media),
    ], check=True, timeout=45)

    def open_label(labels, evidence, screen):
        if not scroll_to(set(labels), evidence, activate=True):
            raise RuntimeError(f"No se abrió {screen}")

    captures = {}
    for theme, mode in (("light", b"OFF"), ("dark", b"ON")):
        evidence = directory / theme
        prepare_apk(apk, evidence, mode, username=b"OPUS QA")
        launch(evidence, "modern-home")
        adb("shell", "mkdir", "-p", "/sdcard/Music")
        adb("push", str(media), FIXTURE)
        save_log(evidence, "import-intent.txt", "shell", "am", "start", "-W", "-n", ACTIVITY,
                 "-a", "android.intent.action.SEND", "-t", "audio/flac",
                 "--eu", "android.intent.extra.STREAM", "file://" + FIXTURE)
        time.sleep(5)

        open_label(["Your Library", "Tu biblioteca"], evidence, "Biblioteca")
        open_label(["Albums", "Álbumes"], evidence, "Álbumes")
        open_label([album], evidence, "álbum de prueba")
        time.sleep(2)
        if not scroll_to({title}, evidence):
            raise RuntimeError(f"El álbum de prueba no contiene la pista ({theme})")
        capture(evidence, "album")
        if not click({title}, evidence):
            raise RuntimeError(f"No se pudo reproducir el álbum ({theme})")
        time.sleep(3)
        liked = click({"Like", "Me gusta"}, evidence, attempts=1)

        open_label(["Home", "Inicio"], evidence, "Inicio")
        time.sleep(1)
        if not has_text({title}, evidence) or not has_text({artist}, evidence):
            raise RuntimeError(f"El minirreproductor no muestra título y artista ({theme})")
        if has_text({f"{artist} — {album}"}, evidence):
            raise RuntimeError(f"El minirreproductor aún muestra el álbum ({theme})")
        capture(evidence, "mini-player")
        if not click({title}, evidence):
            raise RuntimeError(f"No se abrió el reproductor desde el minirreproductor ({theme})")
        time.sleep(2)
        capture(evidence, "now-playing")
        captures[theme] = ["album", "mini-player", "now-playing"]

        if click({title}, evidence, attempts=1) and click({"Stream info", "Formato e información"}, evidence, attempts=1):
            time.sleep(1)
            if scroll_to({"Decoder", "Decodificador"}, evidence):
                capture(evidence, "stream-info")
                captures[theme].append("stream-info")
            for _ in range(2):
                adb("shell", "input", "keyevent", "KEYCODE_BACK")
                time.sleep(0.6)
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1)

        if liked and click({"Liked", "Me gusta"}, evidence, attempts=2):
            time.sleep(1)
            if (has_text({"Your likes", "Tus me gusta"}, evidence)
                    and scroll_to({"END OF YOUR FAVORITES", "FIN DE TUS FAVORITOS"}, evidence)):
                capture(evidence, "favorites")
                captures[theme].append("favorites")

        if click({"Your Library", "Tu biblioteca"}, evidence, attempts=2):
            local = {"Local & downloaded", "Local y descargas"}
            for _ in range(3):
                if click(local, evidence, attempts=1):
                    time.sleep(1)
                    if (scroll_to({"Songs", "Canciones"}, evidence, activate=True)
                            and scroll_to({"END OF PLAYLIST", "FIN DE PLAYLIST"}, evidence)):
                        capture(evidence, "local-playlist")
                        captures[theme].append("local-playlist")
                    break
                adb("shell", "input", "keyevent", "KEYCODE_BACK")
                time.sleep(0.75)
        (evidence / "checks.txt").write_text("\n".join(captures[theme]) + "\n")
        if log_errors(evidence):
            raise RuntimeError(f"Cierre inesperado durante la prueba de apariencia ({theme})")
    media.unlink()
    return captures


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("variant", choices=("base", "candidate"))
    parser.add_argument("scenario", choices=("lyrics", "navigation", "light", "dark", "u03-appearance", "u04-appearance"))
    parser.add_argument("--startup-samples", type=int, choices=range(1, 6), default=1)
    parser.add_argument("--settings-screens", nargs="+", choices=SETTINGS_SCREENS, default=SETTINGS_SCREENS)
    options = parser.parse_args()
    options.output.mkdir(parents=True, exist_ok=True)
    directory = options.output / options.variant
    scenario = options.scenario
    outcomes = {}
    try:
        if scenario not in {"u03-appearance", "u04-appearance"}:
            prepare_apk(options.apk, directory, b"OFF" if scenario == "light" else b"ON")
        if scenario == "u04-appearance":
            outcomes[scenario] = check_update04(options.apk, directory)
        elif scenario == "u03-appearance":
            outcomes[scenario] = check_update03(options.apk, directory)
        elif scenario == "lyrics":
            media = options.output / "fixture.flac"
            subprocess.run([
                "ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=330:duration=120",
                "-c:a", "flac", "-metadata", "title=OPUS QA embedded", "-metadata", "artist=OPUS QA",
                "-metadata", "lyrics=[00:00.00]{agent:v1}<00:00.00>Hola <00:00.50>世界\n[00:04.00]Una segunda línea",
                str(media),
            ], check=True, timeout=40)
            outcomes[scenario] = exercise(directory, media)
            media.unlink()
        elif scenario == "navigation":
            outcomes[scenario] = navigation(directory, options.startup_samples)
        else:
            launch(directory, f"modern-audit-{scenario}")
            outcomes[scenario] = audit_settings(directory, scenario, options.settings_screens)
    except subprocess.CalledProcessError as failure:
        stderr = failure.stderr.decode(errors="replace") if failure.stderr else ""
        outcomes[scenario] = f"{failure}: {stderr.strip()[:500]}"
    except (ET.ParseError, RuntimeError, ValueError, OSError, subprocess.SubprocessError) as failure:
        outcomes[scenario] = str(failure)
    try:
        if log_errors(directory):
            outcomes["app"] = "FATAL EXCEPTION"
    except subprocess.SubprocessError as failure:
        outcomes["diagnostics"] = str(failure)
    outcome_text = json.dumps(outcomes, ensure_ascii=False, indent=2) + "\n"
    (options.output / "outcomes.txt").write_text(outcome_text)
    (directory / "outcomes.txt").write_text(outcome_text)
    print(outcomes)
    if scenario == "lyrics":
        completed = outcomes[scenario] == "Letras abiertas dos veces"
    elif scenario == "navigation":
        completed = outcomes[scenario] == "Inicio, Buscar, Biblioteca y Ajustes recorridos"
    elif scenario == "u04-appearance":
        captured = outcomes[scenario]
        completed = isinstance(captured, dict) and all(
            {"album", "mini-player", "now-playing"}.issubset(captured.get(theme, []))
            for theme in ("light", "dark")
        )
    elif scenario == "u03-appearance":
        completed = outcomes[scenario] == ["light", "dark"]
    else:
        expected = set(options.settings_screens)
        captured = outcomes[scenario]
        completed = isinstance(captured, list) and expected.issubset(captured)
    if not completed or "diagnostics" in outcomes or "app" in outcomes:
        raise SystemExit("La validación Android no se completó. Consultar el artefacto de evidencia.")


if __name__ == "__main__":
    main()
