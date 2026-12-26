"""Synthetic stress variants for the private 26-phrase suite; never dispatch actions."""
import math
import re
import struct
from pathlib import Path
import numpy as np

from asr_lab import mix, packet
from score_voice import normalize, opposite, expected_effect

PROFILES = (["clean"] + [f"gain{p}" for p in (25,50,65,75,85,130,150)] +
            ["slow","fast"] + [f"pause{ms}" for ms in (100,300,500,800,1000,1500)] +
            [f"white{snr}" for snr in (25,20,15,10,5,0)] +
            ["fan","road","rain","tones","speech"])


def pcm16(x):
    return np.rint(x).clip(-32768,32767).astype("<i2").tobytes()


def pause_position(x):
    # Lowest-energy 20 ms block near the middle of the active part. Not forced alignment.
    rms = np.sqrt(np.mean(x.reshape(-1,320)**2,axis=1))
    active = np.flatnonzero(rms > max(30,rms.max()*.1))
    if len(active)<5:
        return len(x)//2
    lo,hi = active[0],active[-1]
    a,b = lo+(hi-lo)//3,hi-(hi-lo)//3
    return (a+int(np.argmin(rms[a:b])))*320+160


def variant(profile, clip, background, index):
    x = np.frombuffer(clip,dtype="<i2").astype(float)
    if profile == "clean":
        return clip
    if profile.startswith("gain"):
        return pcm16(x*int(profile[4:])/100)
    if profile.startswith("pause"):
        i = 2*pause_position(x)
        return clip[:i]+bytes(32*int(profile[5:]))+clip[i:]
    if profile in ("slow","fast"):
        # Resampling changes pitch as well as speed.
        speed = .9 if profile=="slow" else 1.1
        y = pcm16(np.interp(np.arange(0,len(x),speed),np.arange(len(x)),x))
        return y.ljust(math.ceil(len(y)/3200)*3200,b"\0")
    if profile.startswith("white"):
        return mix(clip,int(profile[5:]))
    if profile=="fan":
        return mix(clip,10,"fan")
    rng = np.random.default_rng(86+index)
    t = np.arange(len(x))/16000
    if profile=="speech":
        # Avoid target phrases and greetings in the interference track.
        noise = np.resize(np.frombuffer(background,dtype="<i2").astype(float),len(x))
    elif profile=="road":
        noise = np.convolve(rng.standard_normal(len(x)),np.ones(64),mode="same")
        noise += 4*np.sin(2*np.pi*70*t)
    elif profile=="rain":
        noise = np.diff(rng.standard_normal(len(x)+1))
    elif profile=="tones":
        freq = np.array([247,330,294,392,370])[(t*3).astype(int)%5]
        noise = np.sin(np.cumsum(freq)*2*np.pi/16000)
    else:
        raise ValueError(profile)
    ratio = np.sqrt(np.mean(x*x)/max(1e-12,np.mean(noise*noise)))
    return pcm16(x + noise*ratio/np.sqrt(10))


def spectral_trial(pcm):
    """Offline candidate only. Estimate stationary noise from the quietest frames."""
    x = np.frombuffer(pcm,dtype="<i2").astype(float)
    size, hop = 512,128
    padded = np.pad(x,(size,size))
    frames = np.lib.stride_tricks.sliding_window_view(padded,size)[::hop]
    taper = np.hanning(size)
    spectrum = np.fft.rfft(frames*taper)
    power = abs(spectrum)**2
    quiet = np.mean(power[4:-4],axis=1)
    if np.percentile(quiet,20) < 1e3 or np.percentile(quiet,90)<np.percentile(quiet,20)*2:
        return pcm
    noise = power[4:-4][quiet <= np.percentile(quiet,25)].mean(axis=0)
    # Smooth across adjacent time bins, attenuate at most 20 dB.
    smooth = (np.roll(power,1,axis=0)+2*power+np.roll(power,-1,axis=0))/4
    weights = np.maximum(.1,1 - 1.6*noise/np.maximum(smooth,1e-9))
    blocks = np.fft.irfft(spectrum*weights)*taper
    out = np.zeros_like(padded)
    norm = np.zeros_like(padded)
    for i,block in enumerate(blocks):
        start = i*hop
        out[start:start+size] += block
        norm[start:start+size] += taper*taper
    return pcm16(out[size:-size]/norm[size:-size])


def run(pcm,cuts,invoke,study=False,details=False):
    goals = [normalize(s) for s in re.findall(r"^\d+\. (.*)$",Path("docs/VOICE-SAMPLES.md").read_text(),re.M)]
    clips = [pcm[a*3200:b*3200] for a,b in zip(cuts,cuts[1:])]
    if len(clips)!=26 or len(goals)!=26:
        raise ValueError("Provide the complete 26-phrase suite")
    print("profile,exact,intent,inversions,negative_routes,other_routes,missing_endpoint,cpu_ms,pss_kib,p50_finish_ms,p95_finish_ms,max_finish_ms")
    transform = spectral_trial if study else lambda x: x
    for name in PROFILES:
        if study and name not in ("clean","gain75","white20","white10","white5","fan","road","rain","speech"):
            continue
        body = b"".join(packet(i,transform(variant(name,x,clips[12+(i+2)%7],i)))
                        for i,x in enumerate(clips,1))
        lines = invoke(body+bytes(4)).splitlines()
        rows = [s.split("\t") for s in lines if s.startswith("R\t")]
        if [int(row[1]) for row in rows] != list(range(1,27)):
            raise ValueError("Incomplete trial")
        _,cpu,mem = next(s.split("\t") for s in lines if s.startswith("M\t"))
        hits = intents = inversions = negative = other = misses = 0
        times = []
        for (_,idx,frame,us,heard,preview,wake),goal in zip(rows,goals):
            n = int(idx)
            if int(us):
                times.append(int(us)/1000)
            else:
                misses += 1
            routed = " · " in preview and all(s not in preview for s in ("недоступно","модуль выключен","/"))
            if n>23:
                negative += int(" · " in preview)
                continue
            text = normalize(heard)
            if opposite(goal,text):
                import sys
                print("Opposite", name, n, "routed" if routed else "unmatched",file=sys.stderr)
                inversions += 1
            if not routed or (n<=4 and wake!="true"):
                continue
            exact = text == goal and expected_effect(goal,preview)
            hits += int(exact)
            effect = normalize(preview.partition(" → ")[2])
            wanted = {9:"воздух на ноги",10:"воздух в лицо и на ноги"}.get(n)
            correct = exact or (n in (2,4,5,6,7,8,11,12) and expected_effect(goal,preview))
            correct |= bool(wanted and effect==wanted)
            if n in (1,3):
                correct |= normalize(preview.partition(" · ")[2])=="какая температура"
            intents += int(correct)
            if details and not correct:
                import sys
                print(name, n, goal, text, preview, sep="\t",file=sys.stderr)
            other += int(not correct)
        delays = np.percentile(times or [0],[50,95,100]).round(3)
        print(name,hits,intents,inversions,negative,other,misses,cpu,mem,*delays,sep=",",flush=True)
