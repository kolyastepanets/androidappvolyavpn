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
git clone --branch v11.1.0 --depth 1 https://github.com/erebe/wstunnel && cd wstunnel
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
  cargo ndk -t arm64-v8a -t armeabi-v7a build --release

# copy the outputs in, renamed to libwstunnel.so
cp target/aarch64-linux-android/release/wstunnel   \
   ../volya-android/app/src/main/jniLibs/arm64-v8a/libwstunnel.so
cp target/armv7-linux-androideabi/release/wstunnel \
   ../volya-android/app/src/main/jniLibs/armeabi-v7a/libwstunnel.so
```

Pin the wstunnel version to match the servers (current pin **v11.1.0**, see
`docs/WSTUNNEL.md` in the backend repo). Verify the binary is PIE and runs:
`adb shell <nativeLibraryDir>/libwstunnel.so --version`.

**16 KB pages (Play requirement).** Don't use the prebuilt
`wstunnel_<ver>_android_arm64.tar.gz` from GitHub releases: its LOAD segments are 4 KB
aligned and Play rejects the upload. After building, check the 64-bit binary:

```bash
$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/darwin-x86_64/bin/llvm-readelf -lW \
  app/src/main/jniLibs/arm64-v8a/libwstunnel.so | grep LOAD
```

The last column (Align) of every LOAD line must be `0x4000`.

`armeabi-v7a` is exempt from the 16 KB rule.

> The `.gitkeep` files hold the ABI folders in git; the binaries themselves are large and
> may be kept out of VCS (add to `.gitignore` and build in CI) or committed — team's call.
