#!/usr/bin/env bash
# Runs inside the emulator from android-emulator-runner.
# Seeds the 10 test images, grants both storage permissions, then records what the app
# actually does: gallery, folder picker and map. Everything lands in out/ for upload.
set -uo pipefail

API="$1"
PKG="de.k3b.android.androFotoFinder.debug"
OUT="$(pwd)/out/api$API"
mkdir -p "$OUT"

echo "== waiting for boot"
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done

echo "== seeding test images into DCIM/Camera and Pictures"
# 5 images per folder: 3 with real GPS, 2 without (the exif-less pair from the bug report)
for dir in /sdcard/DCIM/Camera /sdcard/Pictures; do
  adb shell mkdir -p "$dir"
  for f in testimages/*.jpg; do
    [ -e "$f" ] || continue
    adb push "$f" "$dir/" > /dev/null
  done
done
adb shell am broadcast -a android.intent.action.MEDIA_MOUNTED -d file:///sdcard > /dev/null 2>&1 || true
echo "   images on device: $(adb shell find /sdcard/DCIM/Camera /sdcard/Pictures -name '*.jpg' | wc -l)"

echo "== installing the app"
APK="$(ls app/build/outputs/apk/debug/*arm64-v8a-debug.apk app/build/outputs/apk/debug/*universal*.apk 2>/dev/null | head -1)"
adb install -r "$APK"

echo "== granting storage access (this is what the app asks for on a real phone)"
adb shell appops set --uid "$PKG" MANAGE_EXTERNAL_STORAGE allow || true
if [ "$API" -ge 33 ]; then
  adb shell pm grant "$PKG" android.permission.READ_MEDIA_IMAGES || true
  adb shell pm grant "$PKG" android.permission.READ_MEDIA_VIDEO || true
  [ "$API" -ge 34 ] && { adb shell pm grant "$PKG" android.permission.READ_MEDIA_VISUAL_USER_SELECTED || true; }
else
  adb shell pm grant "$PKG" android.permission.READ_EXTERNAL_STORAGE || true
  adb shell pm grant "$PKG" android.permission.WRITE_EXTERNAL_STORAGE || true
fi
adb shell cmd package set-home-activity > /dev/null 2>&1 || true

echo "== recording the session"
adb shell screenrecord --time-limit 60 --bit-rate 4000000 /sdcard/proof.mp4 &
REC=$!
sleep 2
adb shell am start -n "$PKG/de.k3b.android.androFotoFinder.FotoGalleryActivity" || true
sleep 8
adb exec-out screencap -p > "$OUT/01-gallery.png"
adb logcat -d -v time > "$OUT/logcat.txt"

# second from the right in the app bar is the folder button on this layout
adb shell input tap 640 120 || true
sleep 4
adb exec-out screencap -p > "$OUT/02-folder-picker.png"

adb shell input keyevent KEYCODE_BACK || true
sleep 1
adb shell am start -n "$PKG/de.k3b.android.androFotoFinder.locationmap.MapGeoPickerActivity" || true
sleep 6
adb exec-out screencap -p > "$OUT/03-map.png"
adb shell input keyevent KEYCODE_BACK || true

wait $REC 2>/dev/null || true
adb pull /sdcard/proof.mp4 "$OUT/proof.mp4" > /dev/null 2>&1 || true

echo "== collected"
ls -la "$OUT"
