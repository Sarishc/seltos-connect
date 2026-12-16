"""Feed a recorded GPS track to the Android emulator's GPS in real time.

Usage: python3 geo_replay.py TRACK.csv [--first]
TRACK.csv has columns t_s, lat, lon, speed (km/h), as in ci/testdata/ved_trip_gps_obd.csv.
--first sends only the first fix (to give the phone a position before a trip starts).
Fixes closer than 1 s apart are merged, as a phone's GPS reports about once a second.
"""
import csv, subprocess, sys, time

rows = list(csv.DictReader(open(sys.argv[1])))
first_only = "--first" in sys.argv


def fix(r):
    knots = float(r["speed"] or 0) / 1.852
    # geo fix <longitude> <latitude> [<altitude> [<satellites> [<velocity knots>]]]
    subprocess.run(["adb", "emu", "geo", "fix", r["lon"], r["lat"], "260", "9", "%.2f" % knots],
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


if first_only:
    fix(rows[0]); sys.exit(0)

start = time.time(); t0 = float(rows[0]["t_s"]); last_sent = -10.0; sent = 0
for i, r in enumerate(rows):
    t = float(r["t_s"]) - t0
    if t - last_sent < 1.0 and i != len(rows) - 1:
        continue
    wait = start + t - time.time()
    if wait > 0:
        time.sleep(wait)
    fix(r); last_sent = t; sent += 1
print(f"geo_replay: sent {sent} fixes over {time.time() - start:.0f} s")
