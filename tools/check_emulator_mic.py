"""Feed recorded Russian speech through a local Android Emulator microphone on macOS."""
import argparse
from pathlib import Path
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
    args = parser.parse_args()
    config = discover(args.avd)
    adb = [str(SDK / "platform-tools/adb"), "-s", "emulator-" + config["port.serial"]]

    def run(*parts):
        return subprocess.check_output(adb + list(parts), timeout=15, text=True).strip()

    if run("emu", "avd", "name").splitlines()[0] != args.avd:
        raise SystemExit("AVD identity changed")
    pid = run("shell", "pidof", PACKAGE)
    if not pid.isdigit():
        raise SystemExit("Open the assistant and enable wake listening first")

    def logs():
        return run("logcat", "-d", "--pid=" + pid, "GvaVoice:I", "GvaSessionAudio:I", "*:S")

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
    cases = [
        (("privet-dzhilli", "kakaya-temperatura"), "какая температура"),
        (("privet-dzhilli", "vyklyuchi-konditsioner"), "выключи кондиционер"),
        (("privet-i-konditsioner",), "включи кондиционер"),
    ]
    for names, expected in cases:
        before = logs()
        data = samples(names)
        packets = (AudioPacket(format=fmt, audio=bytes(data[i:i+1600]))
                   for i in range(0, len(data), 1600))
        with grpc.insecure_channel("127.0.0.1:" + str(int(config["grpc.port"]))) as channel:
            stub = EmulatorControllerStub(channel)
            stub.injectAudio(packets, metadata=metadata, timeout=25)
        for _ in range(20):
            time.sleep(0.25)
            current = logs()
            if current.count("session end") > before.count("session end"):
                break
        for marker in ("session start source=wake", "reply notification", "session end",
                       "other audio restored"):
            if current.count(marker) - before.count(marker) != 1:
                raise SystemExit(f"{args.avd} {names} failed at {marker}")
        if "wake heard:" in current:
            marker = "GvaVoice: heard: " + expected
            if current.count(marker) - before.count(marker) != 1:
                raise SystemExit(f"{args.avd} did not recognize {expected}")
        if run("shell", "pidof", PACKAGE) != pid:
            raise SystemExit("Assistant restarted during test")
        print(args.avd, names, "PASS")


if __name__ == "__main__":
    main()
