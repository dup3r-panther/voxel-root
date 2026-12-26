#!/bin/bash
# Build the tiramisu-q2 engine (Meta Quest 2 / Quest Pro) from the vendored
# source in engine/q2/ (upstream: kugel, see engine/q2/README.md).
#
#   tools/build-q2.sh
#
# Output: app/build/generated/jniLibs/arm64-v8a/libtiramisu-q2.so
# The gradle build runs this automatically (app/build.gradle.kts), so the
# APK always carries a freshly compiled engine and no binaries are committed.
set -e
cd "$(dirname "$0")/.."

OUT=app/build/generated/jniLibs/arm64-v8a
SRC=engine/q2/kugel_q2_safe.c
mkdir -p "$OUT"

# locate an NDK toolchain wrapper (windows .cmd or posix binary)
CLANG=""
for pat in \
    "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd" \
    "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang" \
    "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/darwin-x86_64/bin/aarch64-linux-android30-clang" \
    /c/android-ndk/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd \
    "/c/Program Files/Android/"android-ndk-*/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd \
    "$LOCALAPPDATA/Android/Sdk/ndk/"*/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd \
    tools/android-sdk/ndk/*/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd
do
    for f in $pat; do
        if [ -f "$f" ]; then CLANG="$f"; break 2; fi
    done
done

if [ -z "$CLANG" ]; then
    echo "build-q2: no NDK found - set ANDROID_NDK_HOME to your NDK install" >&2
    exit 1
fi

echo "build-q2: $CLANG"
# shellcheck disable=SC2086
"$CLANG" -O2 -Wall -s -o "$OUT/libtiramisu-q2.so" "$SRC"
echo "build-q2: OK -> $OUT/libtiramisu-q2.so"
