"""Sample process counters on dedicated AOSP API 30. No logs, audio or command text."""
import argparse
import re
import statistics
import subprocess
import time
from check_emulator_mic import discover, SDK, PACKAGE


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--seconds",type=int,default=60)
    parser.add_argument("--interval",type=int,default=10)
    args = parser.parse_args()
    if args.interval < 2 or args.seconds < args.interval:
        parser.error("Use interval >= 2 s and at least one interval")
    serial = "emulator-" + discover("Geely_API_30")["port.serial"]
    def adb(*parts):
        return subprocess.check_output([SDK/"platform-tools/adb","-s",serial,*parts],timeout=20,text=True).strip()
    def shell(cmd):
        return adb("shell",cmd)
    if (adb("emu","avd","name").splitlines()[0] != "Geely_API_30" or shell("getprop ro.kernel.qemu") != "1"
            or shell("getprop ro.build.version.sdk") != "30"):
        raise SystemExit("Dedicated Android 11 emulator required")
    pid = shell("pidof "+PACKAGE)
    if not pid.isdigit():
        raise SystemExit("Assistant is not running")
    hz = int(shell("getconf CLK_TCK"))
    start = time.monotonic()
    values = []
    print("seconds,cpu_percent_single_core,threads,pss_kib,native_pss_kib",flush=True)
    for i in range(args.seconds//args.interval+1):
        time.sleep(max(0, start + args.interval*i - time.monotonic()))
        if shell("pidof "+PACKAGE) != pid:
            raise SystemExit("Process changed")
        stat = shell("su 0 cat /proc/"+pid+"/stat").rsplit(")",1)[1].split()
        now, ticks = time.monotonic(), int(stat[11])+int(stat[12])
        if i:
            mem = shell("dumpsys meminfo "+pid)
            total = int(re.search(r"TOTAL PSS:\s+(\d+)",mem)[1])
            native = int(re.search(r"Native Heap\s+(\d+)",mem)[1])
            usage = (ticks-last_ticks)*100/hz/(now-last_time)
            values.append((round(usage,2),int(stat[17]),total,native))
            print(round(now-start),*values[-1],sep=",",flush=True)
        last_ticks,last_time = ticks,now
    for name,series in zip(("cpu","threads","pss","native"),zip(*values)):
        data = sorted(series)
        print("#", name, "median/p95/max",statistics.median(data),data[(95*len(data)-1)//100],max(data))


if __name__ == "__main__":
    main()
