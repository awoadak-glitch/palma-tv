#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ndk="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to an installed NDK 27d}"
runtime="nodejs-mobile-android-lite-24.22.1-0.zip"
mkdir -p build app/libnode
if [[ ! -e build/$runtime ]]; then
  curl -fsSL --retry 3 -o "build/$runtime" "https://github.com/fogtape/nodejs-mobile/releases/download/v24.22.1-0/$runtime"
fi
echo "87ac319660b9dbff1c3a878d5dec2e15560a42f04d7660c8ddaf87c24627ac82  build/$runtime" | sha256sum -c -
unzip -oq "build/$runtime" -d app/libnode
tc="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
for abi in armeabi-v7a arm64-v8a x86_64; do
  case "$abi" in
    armeabi-v7a) compiler=armv7a-linux-androideabi24; triple=arm-linux-androideabi ;;
    arm64-v8a) compiler=aarch64-linux-android24; triple=aarch64-linux-android ;;
    x86_64) compiler=x86_64-linux-android24; triple=x86_64-linux-android ;;
  esac
  out="build/bridge/$abi"
  mkdir -p "$out"
  "$tc/bin/$compiler-clang++" -std=c++20 -O2 -fPIC -shared -Wl,-z,max-page-size=16384 -Wl,-z,defs -Wl,-soname,libpalma-runtime.so \
    app/src/main/cpp/palma-runtime.cpp -Iapp/libnode/include/node -L"app/libnode/bin/$abi" -lnode -llog -o "$out/libpalma-runtime.so"
  cp "$tc/sysroot/usr/lib/$triple/libc++_shared.so" "$out/"
  "$tc/bin/llvm-strip" --strip-unneeded "$out/"*.so
  "$tc/bin/llvm-readelf" -d "$out/libpalma-runtime.so" | grep NEEDED
done
cp "$ndk/sources/cxx-stl/llvm-libc++/NOTICE" build/bridge/NOTICE 2>/dev/null || cp "$ndk/NOTICE" build/bridge/NOTICE
cd build/bridge
sha256sum */*.so > SHA256SUMS
cat SHA256SUMS
