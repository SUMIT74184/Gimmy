#!/usr/bin/env bash
set -euo pipefail
package=com.gimmy.player
component="$package/.ui.MainActivity"
adb shell getprop ro.product.model
adb shell getprop ro.build.fingerprint
adb shell dumpsys package "$package" | grep -m1 versionName
for run in {1..10}; do
    adb shell am force-stop "$package"
    adb shell am start -W -n "$component" | grep -E 'LaunchState|TotalTime|WaitTime'
done
echo 'Waiting 60 seconds for idle PSS'
sleep 60
adb shell dumpsys meminfo "$package"
