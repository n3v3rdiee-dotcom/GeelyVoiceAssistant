"""Run only on a dedicated Geely_API_30 emulator. Never replace installed projection apps."""
import hashlib
import argparse
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

from check_emulator_mic import SDK, PACKAGE, discover

TOOLS = SDK / "build-tools/36.0.0"
ANDROID = SDK / "platforms/android-36/android.jar"
FIXTURES = Path(__file__).parent / "fixtures"
AVD = "Geely_API_30"
RADIO = "com.geely.service.oneosapi"
APPLE = "com.autolink.carplay"
AA = "com.andrerinas.headunitrevived"


def run(*args):
    return subprocess.check_output(args, text=True, timeout=90).strip()


def build(root, package):
    directory = root / package
    directory.mkdir()
    source = "radio.xml" if package == RADIO else "projection.xml"
    manifest = directory / "AndroidManifest.xml"
    manifest.write_text((FIXTURES / source).read_text().replace(AA, package))
    files = ["OneOSApiService.java"] if package == RADIO else ["Project.java", "Request.java"]
    run("javac", "--release", "11", "-cp", ANDROID, "-d", directory, *(FIXTURES / f for f in files))
    run(TOOLS / "d8", "--lib", ANDROID, "--min-api", "28", "--output", directory, *directory.rglob("*.class"))
    apk = directory / "test.apk"
    run(TOOLS / "aapt2", "link", "-I", ANDROID, "--manifest", manifest, "-o", apk)
    import zipfile
    with zipfile.ZipFile(apk, "a") as archive:
        archive.write(directory / "classes.dex", "classes.dex")
    run(TOOLS / "apksigner", "sign", "--ks", Path.home() / ".android/debug.keystore",
        "--ks-pass", "pass:android", apk)
    return apk


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--stress", action="store_true", help="Extended validation, one run per duck mode")
    stress = parser.parse_args().stress
    config = discover(AVD)
    def adb(*args):
        return run(SDK / "platform-tools/adb", "-s", "emulator-" + config["port.serial"], *args)

    def shell(*args):
        return adb("shell", *args)

    if (adb("emu", "avd", "name").splitlines()[0] != AVD or shell("getprop ro.kernel.qemu") != "1"
            or shell("getprop ro.build.version.sdk") != "30"):
        raise SystemExit("Expected Android 11 emulator Geely_API_30")
    installed = set(shell("pm list packages").splitlines())
    for app in [PACKAGE, "com.geely.atlaslauncher", "com.geely.ecarxemulator"]:
        if "package:" + app not in installed:
            raise SystemExit("Missing test prerequisite: " + app)
    for app in [RADIO, APPLE, AA]:
        if "package:" + app in installed:
            raise SystemExit("Existing package left untouched: " + app)

    def phrase(text):
        shell("su 0 am start-foreground-service -n " + PACKAGE + "/.AssistantService -a phrase --es phrase '" + text + "'")
        time.sleep(1)

    def level():
        found = re.search(r"(?m)^- STREAM_MUSIC:.*?streamVolume:(\d+)", shell("dumpsys audio"), re.S)
        if not found:
            raise SystemExit("Cannot read music volume")
        return int(found.group(1))

    created = []
    with tempfile.TemporaryDirectory() as tmp:
        try:
            for app in [RADIO, APPLE, AA]:
                apk = build(Path(tmp), app)
                if "Success" not in adb("install", "--no-incremental", str(apk)):
                    raise SystemExit("Could not install fixture " + app)
                created.append(app)
            if shell("run-as " + PACKAGE + " grep temporary shared_prefs/duck_recovery.xml 2>/dev/null || true"):
                raise SystemExit("Wait for audio restoration before updating")
            apk = Path("app/build/outputs/apk/debug/app-debug.apk")
            if "Success" not in adb("install", "-r", str(apk)):
                raise SystemExit("Debug installation failed")
            shell("am start -W -n " + PACKAGE + "/.MainActivity")
            time.sleep(3)
            shell("input keyevent HOME")
            time.sleep(1)
            if not any("mResumedActivity" in s and "com.geely.atlaslauncher/" in s
                       for s in shell("dumpsys activity activities").splitlines()):
                raise SystemExit("Atlas Launcher must be HOME")
            start = shell("date +%s.%N")
            initial = level()
            if initial < 2:
                raise SystemExit("Music volume too low to test ducking")
            prefs = shell("run-as " + PACKAGE + " cat shared_prefs/gva_settings.xml")
            experimental = 'name="experimental_duck" value="true"' in prefs
            cycles = 30 if stress else 3
            for cycle in range(cycles):
                shell("su 0 am start-foreground-service -n " + PACKAGE + "/.AssistantService -a listen")
                time.sleep(0.8)
                reduced = level()
                if experimental and not re.search(r"pack: " + re.escape(PACKAGE) + r" .*gain: GAIN_TRANSIENT ", shell("dumpsys audio")):
                    raise SystemExit("Missing transient audio focus")
                phrase("отмена")
                if (reduced != initial if experimental else not 0 < reduced < initial) or level() != initial:
                    raise SystemExit("Radio duck/restore failed on cycle " + str(cycle + 1))
                print("FM", initial, "->", reduced, "->", initial, flush=True)
            radio = adb("logcat", "-d", "-T", start, "-s", "GvaTestRadio:I")
            if "PAUSE" in radio or "PLAY" in radio:
                raise SystemExit("Duck mode changed radio playback")
            marker = "system duck" if experimental else "при проверке"
            if adb("logcat", "-d", "-T", start, "-s", "GvaSessionAudio:I").count(marker) < cycles:
                raise SystemExit("Missing volume checks")
            phrase("пауза")
            phrase("продолжи")
            logs = adb("logcat", "-d", "-T", start, "-s", "GvaTestRadio:I")
            if not re.search("PAUSE.*PLAY", logs, re.S):
                raise SystemExit("OneOS radio did not pause and resume")
            shell("su 0 am startservice -n " + RADIO + "/.OneOSApiService --ez session true")
            time.sleep(0.5)
            session_start = shell("date +%s.%N")
            pairs = 10 if stress else 1
            for _ in range(pairs):
                phrase("пауза")
                phrase("плей")
            events = adb("logcat", "-d", "-T", session_start, "-s", "GvaSessionTest:I", "GvaTestRadio:I")
            if re.findall(r"\b(PAUSE|PLAY)\b", events) != ["PAUSE", "PLAY"] * pairs or "GvaTestRadio" in events:
                raise SystemExit("Expected exactly one pause and play via MediaSession: " + events)
            print("Atlas, OneOS and MediaSession PASS", pairs, flush=True)
            service = "su 0 am startservice -n " + RADIO + "/.OneOSApiService"
            # The Android emulator shares a single STREAM_MUSIC level across mock sources.
            # A restore into projection would be a write to the wrong source.
            shell("su 0 am start-foreground-service -n " + PACKAGE + "/.AssistantService -a listen")
            time.sleep(0.65)
            temporary = level()
            try:
                shell(service + " --ei source 7")
                time.sleep(0.35)
                phrase("отмена")
                if level() != temporary or (not experimental and temporary >= initial):
                    raise SystemExit("Source switch changed the destination volume")
                print("FM -> projection PASS", flush=True)
            finally:
                if level() == temporary and temporary != initial:
                    shell("cmd media_session volume --stream 3 --set " + str(initial))
            if level() != initial:
                raise SystemExit("Test volume not restored")
            if stress:
                shell("input keyevent HOME")
                subprocess.run([sys.executable, "-B", "tools/check_emulator_mic.py", AVD,
                                "--commands", "30"], check=True, timeout=700)
            for projection, command in [(APPLE, "открой карплей"), (AA, "открой андроид авто")]:
                if projection == APPLE:
                    shell("am start -W -n " + APPLE + "/test.phone.Project")
                phrase(command)
                if projection == APPLE and "CarPlay screen 0" not in adb("logcat", "-d", "-T", start, "-s", "GvaTestPhone:I"):
                    raise SystemExit("Missing CarPlay UI request")
                # Fixture requests temporary focus while the assistant is listening.
                receiver = "am broadcast -n " + projection + "/test.phone.Request --ez testFocus "
                shell("su 0 am start-foreground-service -n " + PACKAGE + "/.AssistantService -a listen")
                time.sleep(0.6)
                try:
                    shell(receiver + "true")
                    time.sleep(0.25)
                    focus = shell("dumpsys audio")
                    if ("pack: " + projection + " -- client:" not in focus or not re.search(
                            r"pack: " + re.escape(PACKAGE) + r" .*loss: LOSS_TRANSIENT", focus)):
                        raise SystemExit("Missing transient focus handoff to " + projection)
                finally:
                    shell(receiver + "false")
                time.sleep(0.3)
                if not re.search(r"pack: " + re.escape(PACKAGE) + r" .*loss: none", shell("dumpsys audio")):
                    raise SystemExit("Assistant did not regain focus after " + projection)
                phrase("отмена")
                if level() != initial:
                    raise SystemExit("Volume not restored after focus loss")
                print("Transient focus PASS", projection, flush=True)
                subprocess.run([sys.executable, "-B", "tools/check_emulator_mic.py", AVD,
                                "--projection", projection, "--commands", "10" if stress else "3"],
                               check=True, timeout=300)
                if level() != initial:
                    raise SystemExit("Music volume changed after " + projection)
                print(projection, "PASS", flush=True)
            release = Path("app/build/outputs/apk/release/app-release.apk")
            run(TOOLS / "apksigner", "verify", release)
            print("Verified release APK SHA-256", hashlib.sha256(release.read_bytes()).hexdigest())
        finally:
            shell("input keyevent HOME")
            for app in reversed(created):
                adb("uninstall", app)


if __name__ == "__main__":
    main()
