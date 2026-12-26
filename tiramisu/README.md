<p align="center">
  <img src="assets/tiramisu.svg" width="320" alt="tiramisu">
</p>

# Tiramisu

**Standalone kernel root for Meta Quest 3 (eureka), 3S (panther),
2 (hollywood) and Pro (seacliff).**

Doesnt unlock your bootloader. No Magisk. No soft reboot.

Run it directly on the headset and the process is `uid=0` in the
**running** kernel within seconds (estimate of 2s) nothing is written to `boot.img`,
`vbmeta` or any locked bootloader partition. From it intsalls a SukiSU Nova LKM (KernelSU
fork) late loaded into the running kernel with `ksud` which installs
usual `/system/bin/su` without touching the read only system
image.

## Target

| | Quest 3S | Quest 3 | Quest 2 | Quest Pro |
|---|---|---|---|---|
| Codename | `panther` | `eureka` | `hollywood` | `seacliff` |
| SoC | Snapdragon XR2 Gen 2 | Snapdragon XR2 Gen 2 | Snapdragon XR2 | Snapdragon XR2+ |
| Kernel | `5.10.252-g3da587732ff5` | `5.10.252` | `4.19.325-cip132` | `4.19.325-cip132` |
| OS | Android 14 | Android 14 | Android 10 | Android 11 |

Quest 3 / 3S run the standard offset-profile engine. Quest 2 and Pro
run the self-contained `tiramisu-q2` engine (KGSL drawobj UAF), which
checks its compiled-in kernel offsets at run time and refuses cleanly
on firmware it does not cover. On those headsets the exploit only
opens the uid-0 channel used to bootstrap the same SukiSU Nova stage
as Quest 3 - root ends up as `/system/bin/su` with the manager, not a
raw root shell.

Per-OTA offset profiles are built in; unknown builds are refused rather
than guessed at.

## Build

```
aarch64-linux-gnu-gcc -O2 -pthread -Wall -Wextra -static \
    -o tiramisu engine/tiramisu.c
```

Zero errors, zero warnings. The binary is fully static — push it to
`/data/local/tmp/tiramisu`, `chmod 755`, and run.

The Android app builds everything it ships by itself: `gradle assembleRelease`
bundles the engine and su stage, compiles the q2 engine from the vendored
source in `engine/q2/` with a local NDK, and fetches the frida-inject binary
matching the bundled frida-server. No binaries are committed — both steps
are reproducible from the repo alone:

```
tools/build-q2.sh                  # q2 engine -> app/build/generated/jniLibs
powershell -File tools/fetch-frida-inject.ps1   # frida-inject -> same place
```


## License

See `LICENSE`.
