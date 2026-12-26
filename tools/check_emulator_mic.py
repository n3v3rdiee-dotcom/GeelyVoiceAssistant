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


def samples(names, leading_ms=2000):
    silence = bytes(64000)
    data = bytearray(leading_ms * 32)  # 16 kHz mono PCM16
    for name in names:
        with wave.open(str(CLIPS / (name + ".wav"))) as clip:
            if (clip.getframerate(), clip.getnchannels(), clip.getsampwidth()) != (16000, 1, 2):
                raise ValueError(name)
            data.extend(clip.readframes(clip.getnframes()))
            data.extend(silence)
    return data


def speech_end_ms(data):
    """Estimate end of the injected clip from relative energy in 20 ms blocks."""
    import struct
    energy = [sum(v*v for v in struct.unpack("<320h",data[i:i+640]))
              for i in range(0,len(data)-639,640)]
    threshold = max(energy,default=0) / 1000
    return 20 * max((i+1 for i,v in enumerate(energy) if v>threshold),default=0)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("avd", choices=["Geely_API_28", "Geely_API_30"])
    parser.add_argument("--verify-call", action="store_true",
                        help="Simulate a local modem call on Geely_API_30 before testing recovery")
    parser.add_argument("--verify-cues", action="store_true",
                        help="Render and inject all six app tones, then verify normal speech")
    parser.add_argument("--verify-spoken-retry", action="store_true",
                        help="Check retry after spoken errors on Geely_API_30 with TTS enabled")
    parser.add_argument("--verify-recovery", action="store_true",
                        help="Inject 35 s of digital zeros before testing speech and check capture recovery")
    parser.add_argument("--idle-seconds", type=int, default=0,
                        help="Leave the assistant running before the first wake phrase")
    parser.add_argument("--commands", type=int, default=3, choices=range(1, 101), metavar="1..100",
                        help="Cycle through all three recordings, validating each utterance")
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
        return run("logcat", "-d", "-v", "epoch", "-T", since, "--pid=" + pid,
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

    def inject(data, timeout=60):
        packets = (AudioPacket(format=fmt, audio=bytes(data[i:i+1600]))
                   for i in range(0, len(data), 1600))
        with grpc.insecure_channel("127.0.0.1:" + str(int(config["grpc.port"]))) as channel:
            stub = EmulatorControllerStub(channel)
            stub.injectAudio(packets, metadata=metadata, timeout=timeout)

    def signal_count(log):
        return re.findall(r"signalBuffers=(\d+)", log)

    if args.verify_call:
        if (args.avd != "Geely_API_30" or run("shell", "getprop", "ro.kernel.qemu") != "1"
                or run("emu", "gsm", "list").strip() != "OK"):
            raise SystemExit("Need an idle Geely_API_30 modem")
        number = "5550104"
        def wait_call(state):
            for _ in range(30):
                if "mCallState=" + str(state) in run("shell", "dumpsys telephony.registry"):
                    return
                time.sleep(0.25)
            raise SystemExit("Missing simulated call state " + str(state))

        wait_call(0)
        try:
            run("emu", "gsm", "call", number)
            wait_call(1)
            # The modem reports RINGING before Telecom registers the incoming call.
            # Answering too early leaves Telecom disconnected while the modem is off-hook.
            for _ in range(40):
                if "state=RINGING" in run("shell", "dumpsys telecom").split("Historical Calls")[0]:
                    break
                time.sleep(0.25)
            time.sleep(1)
            run("emu", "gsm", "accept", number)
            wait_call(2)
            time.sleep(1)
            since = run("shell", "date", "+%s.%N")
            inject(samples(["privet-dzhilli", "kakaya-temperatura"]))
            wait_call(2)
            if "session start source=wake" in logs(since):
                raise SystemExit("Wake active during call")
        finally:
            run("emu", "gsm", "cancel", number)
        wait_call(0)
        run("shell", "input keyevent HOME")
        time.sleep(3)
        print(args.avd, "simulated call suppression PASS", flush=True)

    if args.verify_cues:
        root = Path(__file__).resolve().parents[1]
        classes = root / "app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
        with tempfile.TemporaryDirectory() as target:
            subprocess.run(["javac", "-cp", str(classes), "-d", target,
                            str(root / "tools/fixtures/CueProbe.java")], check=True)
            pcm = subprocess.check_output(["java", "-cp", target + ":" + str(classes),
                                           "com.geely.voiceassistant.voice.CueProbe"])
        since = run("shell", "date", "+%s.%N")
        inject(pcm)
        time.sleep(1)
        report = logs(since)
        counts = signal_count(report)
        if len(counts) < 2 or counts[0] == counts[-1] or "session start source=" in report:
            raise SystemExit("Cue input missing or triggered a session")
        print(args.avd, "six cues PASS", flush=True)

    if args.verify_spoken_retry:
        if args.avd != "Geely_API_30" or run("shell", "getprop", "ro.kernel.qemu") != "1":
            raise SystemExit("Spoken retry test requires a dedicated Android 11 emulator")
        if run("shell", "getprop", "ro.build.version.sdk") != "30":
            raise SystemExit("Expected Android 11")
        for repeat in (False, True):
            since = run("shell", "date", "+%s.%N")
            run("shell", "su 0 am start-foreground-service -n " + PACKAGE
                + "/.AssistantService -a phrase --es phrase абракадабра")
            for _ in range(40):
                if "reply spoken" in logs(since):
                    break
                time.sleep(0.1)
            else:
                raise SystemExit("Enable spoken replies and a Russian TTS engine before testing")
            if repeat:
                # A second miss must not repeat the error or close the retry window.
                run("shell", "su 0 am start-foreground-service -n " + PACKAGE
                    + "/.AssistantService -a phrase --es phrase абракадабра")
                # Feed the real command without another wake phrase, just after speech ends.
                inject(samples(["kakaya-temperatura"], leading_ms=250))
            for _ in range(60):
                current = logs(since)
                if "other audio restored" in current:
                    break
                time.sleep(0.25)
            heard = re.findall(r"GvaVoice: heard: ([^\r\n]+)", current)
            expected = ["абракадабра"] + (["абракадабра", "какая температура"] if repeat else [])
            if (heard != expected or current.count("reply spoken") != (2 if repeat else 1)
                    or current.count("session start source=") != 1 or current.count("session end") != 1
                    or current.count("other audio restored") != 1 or run("shell", "pidof", PACKAGE) != pid):
                raise SystemExit("Spoken retry failed, repeat=" + str(repeat))
            print(args.avd, "spoken retry PASS", "with command" if repeat else "silence")
        return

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
    for index in range(args.commands):
        names, expected = cases[index % len(cases)]
        since = run("shell", "date", "+%s.%N")
        clip = samples(names)
        inject(clip)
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
            # Sherpa sometimes spells кондиционер phonetically. Require the same action.
            heard = re.findall(r"GvaVoice: heard: ([^\r\n]+)", current)
            if [s.replace("кандиционер", "кондиционер") for s in heard] != [expected]:
                raise SystemExit(f"{args.avd} did not recognize {expected}")
            if heard != [expected]:
                result = "Кондиционер выключен" if expected.startswith("выключи") else "Кондиционер включён"
                if current.count("GvaVoice: reply " + destinations[0] + ": " + result) != 1:
                    raise SystemExit("Unexpected climate action for phonetic spelling")
                print("Phonetic variant verified", flush=True)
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
        starts = re.findall(r"(?m)^\s*(\d+\.\d+) .*session start source=wake", current)
        ready = re.findall(r"(?m)^\s*(\d+\.\d+) .*wake feedback ready", current)
        if len(starts) != 1 or len(ready) != 1:
            raise SystemExit("Missing activation timestamps")
        elapsed = round(1000 * (float(ready[0]) - float(starts[0])))
        replies = re.findall(r"(?m)^\s*(\d+\.\d+) .*GvaVoice: reply (?:cloud|widget|notification): ",current)
        # Includes ADB/gRPC transport and the endpoint silence. Do not use as a frame budget.
        end = speech_end_ms(clip)
        lag = round((float(replies[0])-float(since))*1000)-end if end and replies else None
        print(args.avd, names, "PASS", "ready_ms", elapsed, "approx_end_to_reply_ms", lag, flush=True)


if __name__ == "__main__":
    main()
