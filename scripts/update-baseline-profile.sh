#!/usr/bin/env bash
# Records which code runs at launch and on the main screens, so release builds ship it precompiled.
# Set ANDROID_SERIAL to an emulator or test device with Android 13 or later. This reinstalls Gimmy there.
set -euo pipefail
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the emulator or test device to use}"
cd "$(dirname "$0")/.."
bash ./gradlew --console=plain -q :app:assembleProfile :benchmark:assembleProfile
adb uninstall com.gimmy.player >/dev/null 2>&1 || true
adb install -r app/build/outputs/apk/profile/app-profile.apk
adb install -r benchmark/build/outputs/apk/profile/benchmark-profile.apk
output=$(adb shell am instrument -w -r -e class com.gimmy.benchmark.BaselineProfileGenerator \
    com.gimmy.benchmark/androidx.test.runner.AndroidJUnitRunner)
grep -q 'OK (2 tests)' <<<"$output" || { printf '%s\n' "$output"; exit 1; }
results=/sdcard/Android/media/com.gimmy.benchmark
target=app/src/main/baselineProfiles
mkdir -p "$target"
adb exec-out cat "$results/startup-startup-prof.txt" > "$target/startup-prof.txt"
adb exec-out cat "$results/screens-baseline-prof.txt" | sort -u - "$target/startup-prof.txt" > "$target/baseline-prof.txt"
for file in "$target"/*.txt; do
    grep -q 'com/gimmy/player' "$file" || { echo "$file has no Gimmy code in it"; exit 1; }
done
wc -l "$target"/*.txt
