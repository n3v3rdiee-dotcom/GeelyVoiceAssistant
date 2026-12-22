"""Offline API 30 comparison. Input and transcripts stay local. Requires numpy."""
import argparse
import math
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
import wave
import zipfile

from score_voice import normalize, expected_effect, opposite

MODEL = Path("app/src/main/assets/sherpa-ru")
MODES = [(1, 0), (2, 0), (4, 0)] + [(p, w) for p in (2, 4) for w in (1, 1.5)] + [(4, 2)]


def fields(data):
    # Read only the protobuf wire types used by SentencePiece ModelProto.
    it = iter(data)

    def number(b):
        result = b & 127
        shift = 7
        while b & 128:
            b = next(it)
            result |= (b & 127) << shift
            shift += 7
        return result

    for first in it:
        key = number(first)
        kind = key & 7
        if kind == 0:
            value = number(next(it))
        else:
            size = number(next(it)) if kind == 2 else {1: 8, 5: 4}[kind]
            value = bytes(next(it) for _ in range(size))
        yield key >> 3, value


def vocab():
    lines = []
    tokens = (MODEL / "tokens.txt").read_text().splitlines()
    for tag, raw in fields((MODEL / "bpe.model").read_bytes()):
        if tag != 1:
            continue
        piece = dict(fields(raw))
        word = piece[1].decode()
        score, = struct.unpack("<f", piece[2])
        if not math.isfinite(score) or tokens[len(lines)] != f"{word} {len(lines)}":
            raise ValueError("BPE piece/token mismatch")
        lines.append(f"{word}\t{score:.6f}\n")
    if not lines or tokens[len(lines):] != [f"#0 {len(lines)}", f"#1 {len(lines)+1}"]:
        raise ValueError("BPE size mismatch")
    return "".join(lines)


def mix(pcm, db, kind="white"):
    import numpy as np
    x = np.frombuffer(pcm, dtype="<i2").astype(float)
    noise = np.random.default_rng(85).standard_normal(len(x))
    if kind == "fan":
        noise = np.convolve(noise, np.ones(32), mode="same")
        noise += 4 * np.sin(np.arange(len(x)) * (2 * np.pi * 120 / 16000))
    rms = lambda v: np.sqrt(np.mean(v*v))
    y = x + noise * rms(x) / (10 ** (db / 20) * rms(noise))
    return np.clip(np.rint(y), -32768, 32767).astype("<i2").tobytes()


def compile_lab(dest, jar, build, classes):
    # Instrument a temporary copy only. No experimental switches or vocab in the APK.
    engine = Path("app/src/main/java/com/geely/voiceassistant/speech/SherpaEngine.java").read_text()
    def patch(source, old, new):
        if source.count(old) != 1:
            raise ValueError("Update lab hooks for " + old)
        return source.replace(old, new)
    engine = patch(engine, 'config.setDecodingMethod("greedy_search");', '''
            config.setDecodingMethod("greedy_search");
            if (Lab.paths > 1) {
                model.setBpeVocab("lab.vocab");
                config.setDecodingMethod("modified_beam_search");
                config.setMaxActivePaths(Lab.paths);
                config.setHotwordsScore(Lab.score);
            }''')
    engine = patch(engine, 'stream = recognizer.createStream("");',
                   'stream = recognizer.createStream(Lab.bias());')
    engine = patch(engine, 'private void releaseStream()', 'void stopStreamForLab() { releaseStream(); }\n    private void releaseStream()')
    (dest/"SherpaEngine.java").write_text(engine)
    with zipfile.ZipFile("app/libs/sherpa-onnx-2.0.4.aar") as aar:
        aar.extract("classes.jar", dest)
    with zipfile.ZipFile(dest/"words.zip","w") as archive:
        archive.writestr("assets/lab.vocab", vocab())
    subprocess.run(["javac","--release","17","-cp",f"{jar}:{classes}:{dest}/classes.jar","-d",dest,
                    "tools/fixtures/Lab.java",dest/"SherpaEngine.java"],check=True)
    subprocess.run([build/"d8","--lib",jar,"--min-api","28","--output",dest,*dest.rglob("*.class")],check=True)

def packet(i, data):
    if len(data) % 3200:
        raise ValueError("Unaligned audio")
    return struct.pack(">ii", len(data)//3200+15, i) + data + bytes(48000)


def long_background(clips):
    # Five minutes without the greeting. Mix non-wake speech with synthetic tonal and fan noise.
    import numpy as np
    frames = 300 * 16000
    speech = np.resize(np.frombuffer(b"".join(clips), dtype="<i2"), frames).astype(float)
    t = np.arange(frames) / 16000
    freq = np.array([220, 330, 440, 294, 370, 247])[(t*2).astype(int) % 6]
    melody = np.sin(np.cumsum(freq) * (2*np.pi / 16000))
    rms = np.sqrt(np.mean(speech**2))
    sound = np.rint(speech + rms * .4 * melody).clip(-32768, 32767).astype("<i2")
    return mix(sound.tobytes(), 10, "fan")


def samples(wav, cuts, extended=False):
    with wave.open(str(wav)) as f:
        if f.getparams()[:3] != (1, 2, 16000):
            raise ValueError("16 kHz mono PCM16 required")
        pcm = f.readframes(f.getnframes())
    c = [int(v)*3200 for v in cuts.read_text().split()]
    if len(c) != 27 or c[0] < 0 or c[-1] > len(pcm) or any(a >= b for a,b in zip(c,c[1:])):
        raise ValueError("Invalid cuts")
    clips = [pcm[a:b] for a,b in zip(c,c[1:])]
    sets = {}
    for name,db in [("clean",None),("20",20),("15",15),("10",10),("5",5),("0",0),("fan",10)]:
        sets[name] = b"".join(packet(i, x if db is None else mix(x,db,name))
                               for i,x in enumerate(clips,1))
    sets["background"] = b"".join(packet(i+27,part) for i,x in enumerate(clips[4:])
                                   for part in (x, mix(x,5)))
    if extended:
        import numpy as np
        sets["gain075"] = b"".join(packet(i, np.rint(np.frombuffer(x, dtype="<i2") * .75)
                                       .astype("<i2").tobytes()) for i,x in enumerate(clips,1))
        sets["long"] = packet(100, long_background(clips[4:]))
    return sets


def report(lines, expected, label, details=False):
    rows = [line.split("\t") for line in lines if line.startswith("L\t")]
    if len(rows) != len(expected):
        raise ValueError("Incomplete trial")
    hit = opposite_count = negative = preview_wakes = wakes = wrong = used = elapsed = 0
    times = []
    for row, goal in zip(rows,expected):
        _,i,frames,ns,finish,partial,wake,text,preview = row
        used += int(frames)
        elapsed += int(ns)
        if int(finish):
            times.append(int(finish)/1e6)
        preview_wakes += partial == "true"
        wakes += wake == "true"
        if label == "background":
            continue
        text = normalize(text)
        routed = " · " in preview
        if details and routed and (text != goal or not expected_effect(goal, preview)):
            import sys
            print(label, i, text, preview, file=sys.stderr)
        if int(i) > 23:
            negative += routed
        elif text == goal and routed and expected_effect(goal,preview) and (int(i)>4 or wake=="true"):
            hit += 1
        else:
            opposite_count += int(opposite(goal,text))
            wrong += routed
    return [hit, opposite_count, negative, wrong, preview_wakes, wakes, round(elapsed/(used*1e8),4),
            round(max(times,default=0),1)]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("wav",type=Path)
    parser.add_argument("cuts",type=Path)
    parser.add_argument("--extended", action="store_true", help="Also test gain 0.75 and 300 s without greeting")
    parser.add_argument("--details", action="store_true", help="Write mismatched previews to local stderr")
    parser.add_argument("--modes",default="0,1,2,3,4,5,6,7")
    parser.add_argument("--serial",default="emulator-5554")
    parser.add_argument("--apk",type=Path,default=Path("app/build/outputs/apk/debug/app-debug.apk"))
    args = parser.parse_args()
    sdk = Path(os.getenv("ANDROID_HOME", Path.home()/"Library/Android/sdk"))
    build = sdk/"build-tools/36.0.0"
    classes = Path("app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes")
    def adb(*params,data=None):
        return subprocess.check_output([sdk/"platform-tools/adb","-s",args.serial,*params],
                                       input=data,timeout=420).decode().strip()
    if (adb("emu","avd","name").splitlines()[0] != "Geely_API_30" or
            adb("shell","getprop ro.build.version.sdk") != "30"):
        raise SystemExit("Use Geely_API_30 only")
    goals = [normalize(s) for s in re.findall(r"^\d+\. (.*)$",Path("docs/VOICE-SAMPLES.md").read_text(),re.M)]
    sets = samples(args.wav,args.cuts,args.extended)
    remote = f"/data/local/tmp/gva-lab-{os.getpid()}"
    with tempfile.TemporaryDirectory() as tmp:
        dest = Path(tmp)
        compile_lab(dest, sdk/"platforms/android-36/android.jar",build,classes)
        subprocess.run(["unzip","-qj",args.apk,"lib/arm64-v8a/*.so","-d",dest],check=True)
        adb("shell","mkdir",remote)
        try:
            adb("push",args.apk,remote+"/app.apk")
            for p in [dest/"words.zip",dest/"classes.dex",*dest.glob("*.so")]:
                adb("push",p,remote+"/")
            print("mode,paths,weight,series,hits,inversions,negatives,other_routed,partial_wake,wake,rtf,max_finish_ms,cpu_ms,pss_kib")
            for mode in map(int,args.modes.split(",")):
                paths,weight = MODES[mode]
                cmd = (f"env CLASSPATH={remote}/classes.dex:{remote}/app.apk LD_LIBRARY_PATH={remote} "
                       f"app_process /system/bin com.geely.voiceassistant.speech.Lab {paths} {weight} {remote}/words.zip")
                lines = adb("shell","-T",cmd,data=b"".join(sets.values())+bytes(4)).splitlines()
                metrics = next(line.split("\t")[1:] for line in lines if line.startswith("M\t"))
                rows = [line for line in lines if line.startswith("L\t")]
                for name in sets:
                    if name == "long":
                        _, frames, partial, final = next(line.split("\t") for line in lines if line.startswith("B\t"))
                        if int(frames) != 3015:
                            raise ValueError("Incomplete background")
                        print(mode,paths,weight,name,0,0,0,0,partial,final,"","",*metrics,sep=",",flush=True)
                        continue
                    expected = goals if name != "background" else [""]*44
                    result = report(rows[:len(expected)],expected,name,args.details)
                    rows = rows[len(expected):]
                    print(mode,paths,weight,name,*result,*metrics,sep=",",flush=True)
                if rows:
                    raise ValueError("Extra trials")
        finally:
            adb("shell","rm","-r",remote)


if __name__ == "__main__":
    main()
