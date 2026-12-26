"""Replay a private 16 kHz mono WAV via adb stdin. Output contains transcripts; keep outside git."""
import argparse
import array
import random
import sys
import struct
import subprocess
import tempfile
import wave
import os
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("wav", type=Path)
parser.add_argument("cuts", type=Path, help="Space-separated boundaries, units of 100 ms")
parser.add_argument("--wake-count", type=int, default=4)
parser.add_argument("--legacy-apk", type=Path, help="Trusted local 0.8.4 debug APK for comparison")
parser.add_argument("--serial", default="emulator-5554")
parser.add_argument("--pads", default="0,1,2,3,4,5")
parser.add_argument("--apk",type=Path,help="Trusted 0.8.5 debug APK with finishReviewed")
parser.add_argument("--natural",action="store_true",help="Require live endpoint instead of forcing finalization")
parser.add_argument("--noise",type=int,default=0,help="Seeded uniform PCM noise amplitude in the prefix")
parser.add_argument("--gain",type=float,default=1.0)
parser.add_argument("--only",type=int,help="One numbered cut for delay tests")
parser.add_argument("--matrix", action="store_true", help="Aggregate 27 synthetic profiles without transcripts")
parser.add_argument("--filter-study",action="store_true",help="Evaluate offline spectral attenuation in the matrix")
parser.add_argument("--details",action="store_true",help="Write mismatched matrix routes to private stderr")
args = parser.parse_args()
if args.filter_study and not args.matrix:
    parser.error("Filter study requires --matrix")
if args.matrix and (args.only or args.legacy_apk or args.gain != 1 or args.noise or args.wake_count != 4):
    parser.error("Matrix requires original clips and the default wake count")
if args.apk and args.legacy_apk or not 0 <= args.noise <= 32767 or not 0 < args.gain <= 4:
    parser.error("Invalid replay options")
rng=random.Random(85)
sdk = Path(os.getenv("ANDROID_HOME", Path.home() / "Library/Android/sdk"))
build = sdk / "build-tools/36.0.0"
jar = sdk / "platforms/android-36/android.jar"
classes = Path("app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes")
apk = args.legacy_apk or args.apk or Path("app/build/outputs/apk/debug/app-debug.apk")

def adb(*params, data=None):
    return subprocess.check_output([sdk/"platform-tools/adb", "-s", args.serial, *params],
                                   input=data, timeout=240).decode().strip()

if adb("shell", "getprop ro.kernel.qemu") != "1" or adb("shell","getprop ro.build.version.sdk") != "30":
    raise SystemExit("Dedicated API 30 emulator required")
with wave.open(str(args.wav)) as audio:
    assert audio.getparams()[:3] == (1, 2, 16000)
    pcm = audio.readframes(audio.getnframes())
if sys.byteorder != "little":
    raise SystemExit("Little endian host required")
if args.gain != 1:
    pcm = array.array("h",(max(-32768,min(32767,round(x*args.gain))) for x in array.array("h",pcm))).tobytes()
cuts = list(map(int,args.cuts.read_text().split()))
assert len(cuts)>1 and 0<=cuts[0] and cuts[-1]*3200<=len(pcm)
assert all(a<b for a,b in zip(cuts,cuts[1:]))
assert 0 <= args.wake_count < len(cuts)
if args.only is not None and not 1 <= args.only < len(cuts):
    parser.error("Unknown command number")
remote = "/data/local/tmp/gva-replay-" + str(os.getpid())
with tempfile.TemporaryDirectory() as tmp:
    dest = Path(tmp)
    subprocess.run(["javac","--release","8","-cp",f"{jar}:{classes}","-d",tmp,
                    "tools/fixtures/Replay.java"],check=True)
    subprocess.run([build/"d8","--lib",jar,"--min-api","28","--output",tmp,
                    *dest.rglob("*.class")],check=True)
    subprocess.run(["unzip","-qj",apk,"lib/arm64-v8a/*.so","-d",tmp],check=True)
    adb("shell","mkdir",remote)
    try:
        adb("push",apk,remote+"/app-debug.apk")
        for path in [dest/"classes.dex",*dest.glob("*.so")]:
            adb("push",path,remote+"/")
        cmd = (f"env CLASSPATH={remote}/classes.dex:{remote}/app-debug.apk LD_LIBRARY_PATH={remote} "
               "app_process /system/bin com.geely.voiceassistant.speech.Replay "
               f"{args.wake_count} {cuts[args.wake_count]} {str(bool(args.legacy_apk)).lower()} {str(args.natural).lower()}")
        if args.matrix:
            import voice_matrix
            voice_matrix.run(pcm, cuts, lambda data: adb("shell","-T",cmd+" matrix",data=data),args.filter_study,args.details)
            sys.exit(0)
        for pad in map(int,args.pads.split(",")):
            assert 0 <= pad <= 180
            data = bytearray()
            if pad == 0 and args.only is None:
                frames = len(pcm)//3200+16
                data += struct.pack(">ii",frames,0) + pcm.ljust(frames*3200,b"\0")
            for i,(a,b) in enumerate(zip(cuts,cuts[1:]),1):
                if args.only is not None and i != args.only:
                    continue
                prefix = bytes(3200*pad)
                if args.noise:
                    prefix = array.array("h",(rng.randint(-args.noise,args.noise) for _ in range(1600*pad))).tobytes()
                data += struct.pack(">ii",b-a+pad+15,i)+prefix+pcm[a*3200:b*3200]+bytes(48000)
            out = adb("shell","-T",cmd,data=data+bytes(4))
            if "\nM\t" not in out:
                raise RuntimeError("Incomplete replay")
            for line in out.splitlines():
                if line.startswith(("R\t","M\t")):
                    print(pad,line,sep="\t",flush=True)
    finally:
        adb("shell","rm","-r",remote)
