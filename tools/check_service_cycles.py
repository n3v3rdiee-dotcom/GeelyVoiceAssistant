"""Dedicated Android 11 emulator only. Run between projection checks, with wake enabled."""
import argparse
import re
import subprocess
import time

from check_emulator_mic import SDK, PACKAGE, discover


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--service-only", action="store_true")
    args = parser.parse_args()
    config = discover("Geely_API_30")
    device = "emulator-" + config["port.serial"]

    def adb(*args):
        return subprocess.check_output([SDK / "platform-tools/adb", "-s", device, *args],
                                       timeout=20, text=True).strip()

    def shell(command):
        return adb("shell", command)

    if (adb("emu", "avd", "name").splitlines()[0] != "Geely_API_30"
            or shell("getprop ro.kernel.qemu") != "1" or shell("getprop ro.build.version.sdk") != "30"
            or "DEBUGGABLE" not in shell("dumpsys package " + PACKAGE)
            or "mCallState=0" not in shell("dumpsys telephony.registry")):
        raise SystemExit("Expected idle Android 11 Geely_API_30 with debug installed")
    pid = shell("pidof " + PACKAGE)
    if not pid.isdigit():
        raise SystemExit("Assistant must be running")
    service = PACKAGE + "/.AssistantService"

    def volume():
        return re.search(r"(?ms)^- STREAM_MUSIC:.*?streamVolume:(\d+)", shell("dumpsys audio"))[1]

    def check():
        if shell("pidof " + PACKAGE) != pid:
            raise SystemExit("Process changed")
        workers = shell("su 0 sh -c 'cat /proc/" + pid + "/task/*/comm'").splitlines()
        # Native decoder threads inherit the creating thread name, including gva-mic.
        if workers.count("AudioRecord") != 1 or "gva-mic" not in workers:
            raise SystemExit("Unexpected recorder count: " + str(workers.count("AudioRecord")))
        print("threads", len(workers), "gva-mic group", workers.count("gva-mic"), "AudioRecord", workers.count("AudioRecord"))

    def start():
        shell("su 0 am start-foreground-service -n " + service)

    check()
    initial = volume()
    try:
        for i in range(0 if args.service_only else 30):
            shell("input keyevent 223")
            time.sleep(0.5)
            if "mWakefulness=Asleep" not in shell("dumpsys power"):
                raise SystemExit("Display did not sleep")
            shell("input keyevent 224")
            time.sleep(0.6)
            if "mWakefulness=Awake" not in shell("dumpsys power"):
                raise SystemExit("Display did not wake")
            if (i + 1) % 10 == 0:
                check()
                print("Display cycles PASS", i + 1, flush=True)
    finally:
        shell("input keyevent 224")
        shell("input keyevent HOME")

    for i in range(10):
        shell("su 0 am start-foreground-service -n " + service + " -a listen")
        time.sleep(0.7)
        if not re.search(r"pack: " + re.escape(PACKAGE) + r" .*gain: GAIN_TRANSIENT", shell("dumpsys audio")):
            raise SystemExit("Expected audio focus before service shutdown")
        try:
            # Android 11 am stop-service may exit with 255 even on "Service stopped".
            try:
                shell("su 0 am stop-service -n " + service)
            except subprocess.CalledProcessError as failure:
                if failure.returncode != 255:
                    raise
            time.sleep(0.7)
            if service in shell("dumpsys activity services " + PACKAGE):
                raise SystemExit("Service still running")
            if volume() != initial or "pack: " + PACKAGE + " -- client:" in shell("dumpsys audio"):
                raise SystemExit("Volume or focus leaked after service shutdown")
        finally:
            start()
        time.sleep(2)
        check()
        print("Service cycles PASS", i + 1, flush=True)
    subprocess.run(["python3", "-B", "tools/check_emulator_mic.py", "Geely_API_30"], check=True)


if __name__ == "__main__":
    main()
