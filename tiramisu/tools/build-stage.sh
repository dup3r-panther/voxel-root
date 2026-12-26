#!/bin/bash
set -e
source "$HOME/.cargo/env" 2>/dev/null || true
cd /mnt/c/Users/void01x/tiramisu/tiramisu-rs
export ANDROID_NDK_HOME="$HOME/ndk-r29/toolchains/llvm/prebuilt/linux-x86_64"
export PATH="$ANDROID_NDK_HOME/bin:$PATH"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=aarch64-linux-android24-clang
cargo build --release --target aarch64-linux-android 2>&1 | tail -4
cp -f target/aarch64-linux-android/release/tiramisu-root \
  /mnt/c/Users/void01x/tiramisu/tiramisu-rs/tiramisu-root
ls -l /mnt/c/Users/void01x/tiramisu/tiramisu-rs/tiramisu-root
echo RUST_BUILD_DONE
