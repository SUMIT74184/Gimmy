#!/usr/bin/env bash
set -euo pipefail
runner=com.gimmy.player.test/androidx.test.runner.AndroidJUnitRunner
for phase in save restore; do
    adb shell am force-stop com.gimmy.player
    output=$(adb shell am instrument -w -e class 'com.gimmy.player.PlaybackTest#checkpointAcrossProcesses' -e recoveryPhase "$phase" "$runner")
    printf '%s\n' "$output"
    grep -q 'OK (1 test)' <<<"$output"
done
