#!/bin/bash
# Runs the tests on the phone that's connected and brings back the screenshots they take
set -u
app=io.github.eugeniusz_gienek.autko
runner=$app.test/androidx.test.runner.AndroidJUnitRunner
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -G 8M
mkdir -p pictures
./gradlew --no-daemon installDebug installDebugAndroidTest || exit 1

pictures() {
    adb pull /sdcard/Android/data/$app/files/pictures/. pictures/ > /dev/null 2>&1
    # The log can be read from everywhere, the pictures of a run can't
    for picture in pictures/*.webp; do [ -f "$picture" ] && echo "PICTURE $api-$(basename "$picture") $(base64 -w0 "$picture")"; done
}
errors() {
    echo "::group::Errors on the phone"; adb logcat -d -v time AndroidRuntime:E AutkoTest:V TestRunner:E System.err:W '*:S' | tail -n 300; echo "::endgroup::"
}
failed() {
    errors
    pictures
    echo "::error::$1"
    exit 1
}
test_class() {
    adb logcat -c
    adb shell am instrument -w -r -e class "$app.$1" $runner | tee result.txt | grep -vE '^INSTRUMENTATION_STATUS(_CODE)?:'
    grep -q '^OK (' result.txt
}

# Bluetooth gets its turn anyway, so that one run tells everything
screens=good
test_class ScreensTest || { errors; screens=bad; }

if [ "$api" -ge 33 ]; then
    # A real search over the emulator's Bluetooth, for an adapter that runs next to it
    adb shell svc bluetooth enable; sleep 3
    find / -name 'netsim*.ini' 2> /dev/null | while read -r ini; do echo "$ini"; cat "$ini"; done; echo "XDG_RUNTIME_DIR=${XDG_RUNTIME_DIR:-}"
    rm -f control; mkfifo control
    python3 -u tools/pretend-adapter/on_computer.py android-netsim misfire < control > adapter.txt 2>&1 &
    exec 3> control
    for try in $(seq 1 30); do grep -q '^ready' adapter.txt && break; sleep 1; done
    if ! grep -q '^ready' adapter.txt; then cat adapter.txt; failed "The adapter outside of the phone doesn't start"; fi
    # The test says what should happen with the car
    adb logcat -v raw -s AutkoCar:I | while read -r line; do echo "The test wants: $line"; echo "$line" | tr -d '\r' >&3; done &
    test_class BluetoothTest; good=$?
    echo "::group::What the adapter heard"; tail -n 60 adapter.txt; echo "::endgroup::"
    adb logcat -d -v brief -s AutkoTest:I | grep 'From opening\|Measured'
    [ $good = 0 ] || failed "Bluetooth doesn't work"
fi

# The release build is a shrunk one, so something could be missing there and only there
adb uninstall $app > /dev/null
adb install app/build/outputs/apk/release/app-release.apk || exit 1
adb logcat -c
if [ "$api" -ge 33 ]; then
    echo "several things" >&3
    for p in BLUETOOTH_SCAN BLUETOOTH_CONNECT; do adb shell pm grant $app android.permission.$p; done
    adb shell am start -W -n $app/.MainActivity | grep Status
    for try in $(seq 1 40); do
        sleep 1
        adb shell uiautomator dump /sdcard/window.xml > /dev/null 2>&1
        adb shell cat /sdcard/window.xml | grep -q "Have it checked soon" && found=yes && break
    done
    adb exec-out screencap -p > pictures/release.png
    [ "${found:-}" = yes ] || { tail -n 40 adapter.txt; failed "The release build doesn't get an answer"; }
    echo "The release build gets an answer over Bluetooth"
else
    adb shell am start -W -n $app/.MainActivity | grep Status
    sleep 5
fi
adb shell monkey -p $app -s 7 --throttle 120 --pct-syskeys 0 --pct-anyevent 0 --pct-appswitch 0 500 | tail -n 3
if adb logcat -d -v time AndroidRuntime:E '*:S' | grep -q "Process: $app"; then failed "The release build crashes"; fi
pictures
[ $screens = good ] || { echo "::error::The screens don't work, see above"; exit 1; }
