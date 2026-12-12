#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bt="$ANDROID_HOME/build-tools/35.0.0"
sdk="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p build/test/{classes,dex,assets}
keytool -genkeypair -alias qa -keystore build/test/session.p12 -storepass changeit -keypass changeit -keyalg RSA -keysize 2048 -validity 3 -dname "CN=Ephemeral test device" >/dev/null
sign(){ "$bt/apksigner" sign --ks build/test/session.p12 --ks-pass pass:changeit --out "$2" "$1"; }
sign build/PALMA-TV-unsigned.apk build/test/app.apk
ffmpeg -nostdin -v error -f lavfi -i color=c=navy:s=320x180:r=12 -t 44 -c:v libx264 -profile:v baseline -pix_fmt yuv420p -movflags faststart -an -y build/test/assets/clip.mp4
"$bt/aapt2" link -I "$sdk" --manifest app/src/androidTest/AndroidManifest.xml --min-sdk-version 24 --target-sdk-version 35 -A build/test/assets -o build/test/test-unsigned.apk
javac -source 8 -target 8 -classpath "$sdk:build/classes" -d build/test/classes $(find app/src/androidTest/java -name '*.java')
"$bt/d8" --min-api 24 --lib "$sdk" --classpath build/classes --output build/test/dex $(find build/test/classes -name '*.class')
zip -jq build/test/test-unsigned.apk build/test/dex/classes.dex
"$bt/zipalign" -f 4 build/test/test-unsigned.apk build/test/test-aligned.apk
sign build/test/test-aligned.apk build/test/test.apk
adb shell wm size 1080x1920
adb shell wm density 240
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb install -r -t build/test/app.apk
adb install -r -t build/test/test.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_HOME
sleep 2
adb logcat -c
adb shell am instrument -w com.palma.vision.tv.test/com.palma.vision.tv.PalmaSmokeTest | tee build/test/result.txt
adb exec-out screencap -p > build/test/screen.png
adb logcat -d -s AndroidRuntime:E DEBUG:E libc:F chromium:E | cut -c1-185 | head -65 || true
grep -q 'PALMA_TV_PASS' build/test/result.txt
