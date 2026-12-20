"""Feed recorded Russian speech through a local Android Emulator microphone on macOS."""
import argparse
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import wave

import grpc
from grpc_tools import protoc

SDK = Path.home() / "Library/Android/sdk"
DISCOVERY = Path.home() / "Library/Caches/TemporaryItems/avd/running"
CLIPS = Path(__file__).resolve().parents[1] / "app/src/debug/assets/diag"
PACKAGE = "com.geely.voiceassistant"


def discover(name):
    for path in DISCOVERY.glob("pid_*.ini"):
        fields = dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)
        if fields.get("avd.name", "").replace(" ", "_") == name and fields.get("grpc.token"):
            return fields
    raise SystemExit("Start the AVD with -grpc PORT -grpc-use-token")


def samples(names):
    silence = bytes(64000)
    data = bytearray(silence)
    for name in names:
        with wave.open(str(CLIPS / (name + ".wav"))) as clip:
            if (clip.getframerate(), clip.getnchannels(), clip.getsampwidth()) != (16000, 1, 2):
                raise ValueError(name)
            data.extend(clip.readframes(clip.getnframes()))
            data.extend(silence)
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("avd", choices=["Geely_API_28", "Geely_API_30"])
    parser.add_argument("--verify-recovery", action="store_true",
                        help="Inject 35 s of digital zeros before testing speech and check capture recovery")
    parser.add_argument("--idle-seconds", type=int, default=0,
                        help="Leave the assistant running before the first wake phrase")
    parser.add_argument("--projection", choices=["com.autolink.carplay", "com.andrerinas.headunitrevived"])
    args = parser.parse_args()
    if args.idle_seconds < 0:
        parser.error("--idle-seconds must be non-negative")
    config = discover(args.avd)
    adb = [str(SDK / "platform-tools/adb"), "-s", "emulator-" + config["port.serial"]]

    def run(*parts):
        return subprocess.check_output(adb + list(parts), timeout=15, text=True).strip()

    if run("emu", "avd", "name").splitlines()[0] != args.avd:
        raise SystemExit("AVD identity changed")
    pid = run("shell", "pidof", PACKAGE)
    if not pid.isdigit():
        raise SystemExit("Open the assistant and enable wake listening first")

    def logs(since):
        # Bound each assertion to this run. Long idle periods can rotate older logcat entries.
        return run("logcat", "-d", "-T", since, "--pid=" + pid,
                   "GvaVoice:I", "GvaMic:I", "GvaSessionAudio:I", "*:S")

    with tempfile.TemporaryDirectory() as tmp:
        result = protoc.main(["protoc", "-I" + str(SDK / "emulator/lib"),
                              "-I" + str(Path(protoc.__file__).parent / "_proto"),
                              "--python_out=" + tmp, "--grpc_python_out=" + tmp,
                              "emulator_controller.proto"])
        if result:
            raise SystemExit(result)
        sys.path.insert(0, tmp)
        from emulator_controller_pb2 import AudioFormat, AudioPacket
        from emulator_controller_pb2_grpc import EmulatorControllerStub

    fmt = AudioFormat(samplingRate=16000, format=AudioFormat.AUD_FMT_S16)
    metadata = (("authorization", "Bearer " + config["grpc.token"]),)

    def inject(data, timeout=25):
        packets = (AudioPacket(format=fmt, audio=bytes(data[i:i+1600]))
                   for i in range(0, len(data), 1600))
        with grpc.insecure_channel("127.0.0.1:" + str(int(config["grpc.port"]))) as channel:
            stub = EmulatorControllerStub(channel)
            stub.injectAudio(packets, metadata=metadata, timeout=timeout)

    def signal_count(log):
        return re.findall(r"signalBuffers=(\d+)", log)

    if args.verify_recovery:
        since = run("shell", "date", "+%s.%N")
        inject(bytes(35 * 16000 * 2), timeout=55)
        after = logs(since)
        marker = "reopening idle microphone: ZERO_PCM"
        if after.count(marker) != 1 or "recording state=3" not in after.partition(marker)[2]:
            raise SystemExit("Expected one automatic microphone reopen during digital silence")
        if "session start source=" in after:
            raise SystemExit("Unexpected listening session during silence")
        if run("shell", "pidof", PACKAGE) != pid:
            raise SystemExit("Assistant restarted during recovery")
        print(args.avd, "digital silence recovery PASS", "pid", pid)
    if args.idle_seconds:
        print(args.avd, "idle seconds", args.idle_seconds, "pid", pid)
        time.sleep(args.idle_seconds)
    cases = [
        (("privet-dzhilli", "kakaya-temperatura"), "какая температура"),
        (("privet-dzhilli", "vyklyuchi-konditsioner"), "выключи кондиционер"),
        (("privet-i-konditsioner",), "включи кондиционер"),
    ]
    for names, expected in cases:
        since = run("shell", "date", "+%s.%N")
        inject(samples(names))
        for _ in range(20):
            time.sleep(0.25)
            current = logs(since)
            if "session end" in current and "other audio restored" in current:
                break
        destinations = re.findall(r"GvaVoice: reply (cloud|widget|notification): ", current)
        if len(destinations) != 1 or (args.projection and destinations != ["cloud"]):
            raise SystemExit(f"Unexpected reply destinations: {destinations}")
        for marker in ("session start source=wake", "session end",
                       "other audio restored"):
            if current.count(marker) != 1:
                signal = signal_count(current)
                if len(signal) > 1 and signal[0] == signal[-1]:
                    raise SystemExit(f"{args.avd} {names}: no nonzero microphone samples during injection")
                raise SystemExit(f"{args.avd} {names} failed at {marker}")
        if "wake heard:" in current:
            marker = "GvaVoice: heard: " + expected
            if current.count(marker) != 1:
                raise SystemExit(f"{args.avd} did not recognize {expected}")
        if run("shell", "pidof", PACKAGE) != pid:
            raise SystemExit("Assistant restarted during test")
        if args.projection:
            windows = run("shell", "dumpsys", "activity", "activities")
            if not any("mResumedActivity" in line and args.projection + "/" in line for line in windows.splitlines()):
                raise SystemExit("Projection no longer foreground after the command")
            if expected == "какая температура":
                reply = "В салоне"
            else:
                reply = "Кондиционер выключен" if expected.startswith("выключи") else "Кондиционер включён"
            if "reply cloud: " + reply not in current:
                raise SystemExit("Unexpected ECarX reply")
        print(args.avd, names, "PASS")


if __name__ == "__main__":
    main()
