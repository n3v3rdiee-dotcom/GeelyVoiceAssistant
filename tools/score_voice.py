"""Evaluate the local VOICE-SAMPLES suite without printing private transcripts."""
import argparse
import re
import statistics
from pathlib import Path

DELAYS = [*range(22, 34), 35, *range(40, 61)]


def normalize(text):
    text = " ".join(re.sub(r"[^\w ]", "", text.lower().replace("ё", "е")).split())
    return re.sub(r"^привет джили ", "привет джилли ", text)


def opposite(target, actual):
    pairs = [({"включи", "включить"}, {"выключи", "отключи", "выключить", "отключить"}),
             ({"открой", "открыть"}, {"закрой", "закрыть"}),
             ({"подними", "поднять", "вверх"}, {"опусти", "опустить", "верни"}),
             ({"громче"}, {"тише"}), ({"пауза"}, {"плей", "продолжи"}),
             ({"следующий"}, {"предыдущий"}),
             ({"сложи","сложить"}, {"разложи","разложить"}),
             ({"теплее","прибавь"}, {"холоднее","убавь"}),
             ({"водителя","водительское"}, {"пассажира","пассажирское"}),
             ({"левое","левый"}, {"правое","правый"}),
             ({"переднее","передние"}, {"заднее","задние"})]
    first, second = set(target.split()), set(actual.split())
    return any((a & first and b & second) or (b & first and a & second) for a, b in pairs)


def expected_effect(target, preview):
    # The current Russian CarCatalog returns these outcomes in read-only preview.
    # Do not count a correct transcript routed to a different vehicle operation.
    effects = {
        "включи кондиционер": "кондиционер включен",
        "выключи кондиционер": "кондиционер выключен",
        "включи подогрев руля": "грею руль",
        "выключи подогрев руля": "подогрев руля выключен",
        "щетки вверх": "сервисный режим щеток",
        "верни щетки": "сервисный режим щеток выключен",
    }
    required = effects.get(target.removeprefix("привет джилли "))
    return required is None or normalize(preview.partition(" → ")[2]) == required


def ordered_hits(expected, results):
    # Match each endpoint at most once, in order, without credit for a merged string.
    previous = [0] * (len(results) + 1)
    for goal in expected:
        current = [0]
        for i, result in enumerate(results):
            current.append(max(previous[i+1], current[i], previous[i] + int(goal == result)))
        previous = current
    return previous[-1]


def endpoint_index(frame, cuts):
    # Earliest plausible finish is halfway through a clip with a long pause.
    index = min(range(1, len(cuts)), key=lambda i: abs(frame - cuts[i]))
    if (cuts[index-1] + cuts[index]) / 2 <= frame <= cuts[index] + 10:
        return index
    return 0


def timed_score(expected, endpoints, cuts):
    if len(cuts) != len(expected) + 1 or any(a >= b for a, b in zip(cuts, cuts[1:])):
        raise ValueError("Invalid clip boundaries")
    hits, inversions, unsafe, wrong = set(), [], [], []
    for frame, text, preview, matched, routed in endpoints:
        n = endpoint_index(frame, cuts)
        if not n or n > 23:
            if routed:
                unsafe.append(frame)
            continue
        target = expected[n-1]
        if opposite(target, text):
            inversions.append(n)
        elif matched and text == target and expected_effect(target, preview) and n not in hits:
            hits.add(n)
        elif routed:
            wrong.append(n)
    return len(hits), inversions, unsafe, wrong


def summarize(path, suite="standard", cuts=None):
    expected = [normalize(s) for s in re.findall(r"^\d+\. (.*)$", Path("docs/VOICE-SAMPLES.md").read_text(), re.M)]
    if len(expected) != 26:
        raise ValueError("Expected 23 commands and 3 negative controls")
    pads = {"delay": DELAYS, "gain": [0, 3], "standard": range(6)}[suite]
    numbers = [6] if suite == "delay" else range(1, 27)
    cpu, pss, times, trials, stream = {}, [], [], {}, []
    endpoints = []
    for row in path.read_text().splitlines():
        pad, kind, *fields = row.split("\t")
        pad = int(pad)
        if kind == "M":
            if pad in cpu:
                raise ValueError("Repeated metrics")
            cpu[pad] = int(fields[0])
            pss.append(int(fields[1]))
            continue
        idx, frame, us, text, preview = fields
        parts = preview.split("/")
        matched = bool(text and all(" · " in line and "(модуль выключен)" not in line
                                    and "(недоступно)" not in line for line in parts))
        if not int(idx):
            endpoints.append((int(frame), normalize(text), preview, matched, any(" · " in line for line in parts)))
            if matched and expected_effect(normalize(text), preview):
                stream.append(normalize(text))
            continue
        key = (pad, int(idx))
        if key in trials:
            raise ValueError("Duplicate trial")
        if int(us):
            times.append(int(us)/1000)
        trials[key] = (normalize(text), matched and expected_effect(expected[int(idx)-1], preview), any(" · " in line for line in parts))
    if set(cpu) != set(pads) or set(trials) != {(p, n) for p in pads for n in numbers}:
        raise ValueError("Incomplete replay or wrong --suite")
    failed = False
    if suite != "delay":
        count = ordered_hits(expected[:23], stream)
        print(f"Continuous {count}/23 (ordered preview matches)")
        failed |= count < 21
        if cuts is not None:
            timed, inv, unsafe, wrong = timed_score(expected, endpoints, cuts)
            print(f"Timed {timed}/23  opposite={inv}  unsafe frames={unsafe}  other routed={wrong}")
            failed |= timed < 21 or bool(inv or unsafe or wrong)
    total = 0
    for pad in pads:
        hits, inversions, unsafe, wrong = 0, [], [], []
        for n in numbers:
            text, matched, routed = trials[pad,n]
            target = expected[n-1]
            if n > 23:
                if routed:
                    unsafe.append(n)
                continue
            hits += int(text == target and matched)
            if opposite(target, text):
                inversions.append(n)
            elif routed and (text != target or not matched):
                wrong.append(n)
        total += hits
        if suite != "delay" or hits != 1:
            print(f"{pad*100} ms  hits={hits}  opposite={inversions}  negatives={unsafe}  other routed={wrong}")
        failed |= hits < (1 if suite == "delay" else 22) or bool(inversions or unsafe or wrong)
    print("Total", total, "CPU ms",sum(cpu.values()),"max sampled PSS KiB",max(pss),
          "finalization ms median/p95/max",statistics.median(times),
          statistics.quantiles(times,n=100,method="inclusive")[94],max(times))
    return failed


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("results",type=Path)
    parser.add_argument("--suite",choices=["standard", "gain", "delay"],default="standard")
    parser.add_argument("--baseline", action="store_true")
    parser.add_argument("--cuts", type=Path)
    args = parser.parse_args()
    cuts = list(map(int, args.cuts.read_text().split())) if args.cuts else None
    if summarize(args.results, args.suite, cuts) and not args.baseline:
        raise SystemExit("Voice regression detected")
