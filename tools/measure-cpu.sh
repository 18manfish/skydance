#!/usr/bin/env bash
# Measures the CPU time of the Sky wallpaper process over a period (default one hour).
#
# Before you start:
#   1. Connect the phone with USB debugging on.
#   2. Set Sky as the live wallpaper and choose "Moving swirls" on or off in the app.
#   3. Set the screen timeout to the longest value, unplug the charger if you
#      also want battery numbers, go to the home screen and leave the phone
#      alone, screen on, for the whole period.
#
# Usage: tools/measure-cpu.sh [seconds]     (default 3600)
set -euo pipefail

PACKAGE=org.skydance.wallpaper
SECONDS_TO_RUN=${1:-3600}

pid=$(adb shell pidof "$PACKAGE" | tr -d '\r')
if [[ -z "$pid" ]]; then
  echo "The $PACKAGE process is not running. Is Sky the current live wallpaper?" >&2
  exit 1
fi

ticks() {
  # utime + stime (fields 14 and 15 of /proc/<pid>/stat), in clock ticks.
  adb shell cat "/proc/$pid/stat" | tr -d '\r' | sed 's/^.*) //' | awk '{print $12 + $13}'
}

hz=$(adb shell getconf CLK_TCK 2>/dev/null | tr -d '\r' || true)
hz=${hz:-100}

start=$(ticks)
echo "PID $pid, measuring for $SECONDS_TO_RUN s (clock ticks per second: $hz)..."
sleep "$SECONDS_TO_RUN"

now_pid=$(adb shell pidof "$PACKAGE" | tr -d '\r')
if [[ "$now_pid" != "$pid" ]]; then
  echo "The process restarted during the measurement. Run it again." >&2
  exit 1
fi
end=$(ticks)

awk -v s="$start" -v e="$end" -v hz="$hz" -v t="$SECONDS_TO_RUN" 'BEGIN {
  cpu = (e - s) / hz
  printf "CPU time: %.1f s in %d s (%.2f %% of one core)\n", cpu, t, 100 * cpu / t
}'
