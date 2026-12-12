#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -z "${PALMA_TOOLS:-}" ]]; then
  bt="$ANDROID_HOME/build-tools/35.0.0"
  platform="$ANDROID_HOME/platforms/android-35/android.jar"
  aapt="$bt/aapt2"
  align="$bt/zipalign"
  compiler=(javac)
  dex=("$bt/d8")
else
  platform="$PALMA_TOOLS/android-35.jar"
  aapt="$PALMA_TOOLS/aapt2"
  align="$PALMA_TOOLS/zipalign"
  compiler=(java com.sun.tools.javac.Main)
  dex=(java -cp "$PALMA_TOOLS/r8.jar" com.android.tools.r8.D8)
fi
python3 scripts/prepare.py
for f in build/assets/node/web/public/*.js build/assets/node/boot.mjs; do node --check "$f"; done
mkdir -p build/classes build/dex
name=$(node -p "require('./version.json').version")
code=$(node -p "require('./version.json').versionCode")
"$aapt" compile --dir app/src/main/res -o build/res.zip
"$aapt" link -I "$platform" --manifest app/src/main/AndroidManifest.xml --min-sdk-version 24 --target-sdk-version 35 --version-code "$code" --version-name "$name" -o build/base.apk build/res.zip
"${compiler[@]}" -encoding UTF-8 -source 8 -target 8 -classpath "$platform" -d build/classes $(find app/src/main/java build/generated -name '*.java')
"${dex[@]}" --release --min-api 24 --lib "$platform" --output build/dex $(find build/classes -name '*.class')
python3 scripts/assemble.py
"$align" -f 4 build/unaligned.apk build/PALMA-TV-unsigned.apk
"$aapt" dump badging build/PALMA-TV-unsigned.apk | grep -E 'package:|sdkVersion:|targetSdkVersion:|launchable-activity:|native-code:'
sha256sum build/PALMA-TV-unsigned.apk
