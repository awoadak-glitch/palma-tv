#!/usr/bin/env bash
set -euo pipefail
if [[ ! -d "$ANDROID_HOME/platforms/android-35" || ! -d "$ANDROID_HOME/build-tools/35.0.0" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install 'platforms;android-35' 'build-tools;35.0.0'
fi
if [[ ! -d "$ANDROID_HOME/ndk/27.3.13750724" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install 'ndk;27.3.13750724'
fi
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.3.13750724"
bash scripts/native.sh
bash scripts/build.sh
