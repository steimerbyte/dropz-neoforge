#!/bin/bash
# One measurement run of the fixed 60-item scenario. Prints METRIC lines on stdout.
# Temporary optimisation scaffolding: delete together with Probe.java.
#
# Prints:
#   METRIC alloc_kib_per_tick=...      mean of the steady-state PROBE lines
#   METRIC refresh_kib_per_s=...
#   METRIC terrain_kib_per_s=...
#   METRIC terrain_calls_per_s=...
#   METRIC valid=1|0
set -u
REPO=/home/pi/workspace/dropz-neoforge
OUT=/home/pi/scratch/opt-run/bench
DIM=overworld

mkdir -p "$OUT"
rm -f "$OUT/server.log" "$OUT/client.log"

stop_all() {
    python3 /tmp/rcon.py 'stop' >/dev/null 2>&1
    sleep 4
    pkill -f 'net.neoforged.devlaunch.Main' 2>/dev/null
    sleep 2
    pkill -x Xvfb 2>/dev/null
    sleep 1
}
trap stop_all EXIT

stop_all
pgrep -x Xvfb >/dev/null || setsid nohup Xvfb :99 -screen 0 1280x800x24 -nolisten tcp > "$OUT/xvfb.log" 2>&1 < /dev/null &
sleep 3

cd "$REPO" || exit 1
setsid nohup ./gradlew :dropz:runServer --console=plain > "$OUT/server.log" 2>&1 < /dev/null &

for _ in $(seq 1 150); do
  grep -q 'Done (' "$OUT/server.log" && break
  sleep 1
done
grep -q 'Done (' "$OUT/server.log" || { echo "METRIC valid=0"; echo "server did not start" >&2; exit 1; }

setsid nohup env DISPLAY=:99 LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :dropz:runClient --console=plain > "$OUT/client.log" 2>&1 < /dev/null &

for _ in $(seq 1 300); do
  grep -q 'Setting user' "$OUT/client.log" && break
  sleep 1
done
grep -q 'Setting user' "$OUT/client.log" || { echo "METRIC valid=0"; echo "client did not start" >&2; exit 1; }
sleep 8

export DISPLAY=:99
xdotool mousemove 640 411 click 1; sleep 5
xdotool mousemove 480 518 click 1; sleep 5
xdotool mousemove 640 551 click 1; sleep 4
xdotool key ctrl+a; xdotool key BackSpace
xdotool type --delay 60 '127.0.0.1'; sleep 1
xdotool key Return

JOINED=0
for _ in $(seq 1 90); do
  if python3 /tmp/rcon.py 'list' 2>/dev/null | grep -q 'Dev'; then JOINED=1; break; fi
  sleep 2
done
[ "$JOINED" = 1 ] || { echo "METRIC valid=0"; echo "client did not join" >&2; exit 1; }

MARK=$(wc -l < "$OUT/server.log")
python3 -u /home/pi/scratch/opt-run/scenario.py 62 > "$OUT/scenario.log" 2>&1
sleep 2

# Steady-state = lines of the dim while the scenario keeps all bodies awake.
tail -n +"$MARK" "$OUT/server.log" | grep "PROBE $DIM" | tail -60 > "$OUT/probe.log"
COUNT=$(wc -l < "$OUT/probe.log")

python3 - "$OUT/probe.log" "$COUNT" <<'PY'
import re, sys, statistics
path, count = sys.argv[1], int(sys.argv[2])
pat = re.compile(r'bodies=(\d+) refresh=[\d.]+ms/([\d.]+)KiB terrain=[\d.]+ms/([\d.]+)KiB \((\d+) calls\) pressure=[\d.]+ms/([\d.]+)KiB')
rows = []
for line in open(path):
    m = pat.search(line)
    if m:
        rows.append((int(m.group(1)), float(m.group(2)), float(m.group(3)), int(m.group(4))))
# Steady state: the most common body count, at least 3 lines.
valid = count >= 3 and len(rows) >= 3
if valid:
    mode = statistics.mode([r[0] for r in rows])
    rows = [r for r in rows if r[0] == mode and r[0] > 0]
    valid = len(rows) >= 3
if valid:
    print("METRIC alloc_kib_per_tick=%.2f" % statistics.mean([(r[1] + r[2]) / 20.0 for r in rows]))
    print("METRIC refresh_kib_per_s=%.2f" % statistics.mean([r[1] for r in rows]))
    print("METRIC terrain_kib_per_s=%.2f" % statistics.mean([r[2] for r in rows]))
    print("METRIC terrain_calls_per_s=%.2f" % statistics.mean([r[3] for r in rows]))
    print("METRIC samples=%d bodies=%d" % (len(rows), rows[0][0]))
    print("METRIC valid=1")
else:
    print("METRIC samples=%d" % len(rows))
    print("METRIC valid=0")
sys.exit(0 if valid else 1)
PY
