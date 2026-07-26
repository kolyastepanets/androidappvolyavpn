# jniLibs — native binaries bundled in the APK

## `libwstunnel.so` (the wstunnel client)

`WstunnelClient` execs this to wrap WireGuard in WebSocket-over-TLS (see
`docs/WSTUNNEL.md` in the backend repo). It must exist for **every ABI you ship**:

```
app/src/main/jniLibs/arm64-v8a/libwstunnel.so      # required (modern phones)
app/src/main/jniLibs/armeabi-v7a/libwstunnel.so    # older 32-bit devices
```

It is a normal executable, not a shared library — the `.so` name and the
`useLegacyPackaging = true` in `app/build.gradle.kts` are what make Android extract it to
`nativeLibraryDir` (the one app-writable path still allowed to exec on API 29+).

### Building it

wstunnel is Rust ([erebe/wstunnel](https://github.com/erebe/wstunnel)). Cross-compile for
Android with the NDK. Easiest via [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk):

```bash
git clone https://github.com/erebe/wstunnel && cd wstunnel
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cargo ndk -t arm64-v8a -t armeabi-v7a build --release

# copy the outputs in, renamed to libwstunnel.so
cp target/aarch64-linux-android/release/wstunnel   \
   ../volya-android/app/src/main/jniLibs/arm64-v8a/libwstunnel.so
cp target/armv7-linux-androideabi/release/wstunnel \
   ../volya-android/app/src/main/jniLibs/armeabi-v7a/libwstunnel.so
```

Pin the wstunnel version to match the server (`wstunnel server` on the USA box). Verify the
binary is PIE and runs: `adb shell <nativeLibraryDir>/libwstunnel.so --version`.

> The `.gitkeep` files hold the ABI folders in git; the binaries themselves are large and
> may be kept out of VCS (add to `.gitignore` and build in CI) or committed — team's call.
