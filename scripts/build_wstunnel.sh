#!/usr/bin/env bash
set -euo pipefail

WSTUNNEL_VERSION="${WSTUNNEL_VERSION:-11.1.0}"
ANDROID_API="${ANDROID_API:-26}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JNI="$ROOT/app/src/main/jniLibs"
WORK="${WORK_DIR:-$HOME/.cache/volya-wstunnel}"
SRC="$WORK/wstunnel-$WSTUNNEL_VERSION"

die() { echo "ERROR: $*" >&2; exit 1; }
step() { echo; echo "==> $*"; }

step "Rust toolchain"
if ! command -v rustup >/dev/null; then
  [ -f "$HOME/.cargo/env" ] && . "$HOME/.cargo/env"
fi
if ! command -v rustup >/dev/null; then
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh -s -- -y --profile minimal --no-modify-path
  . "$HOME/.cargo/env"
fi
rustup toolchain install stable --profile minimal
rustup target add --toolchain stable aarch64-linux-android armv7-linux-androideabi
command -v cargo-ndk >/dev/null || cargo +stable install cargo-ndk --locked

step "Android NDK"
if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
  ANDROID_NDK_HOME="$(ls -d "$sdk"/ndk/*/ 2>/dev/null | sort -V | tail -n 1)"
  ANDROID_NDK_HOME="${ANDROID_NDK_HOME%/}"
fi
[ -n "$ANDROID_NDK_HOME" ] && [ -f "$ANDROID_NDK_HOME/source.properties" ] \
  || die "no NDK found — Android Studio → Settings → Android SDK → SDK Tools → 'NDK (Side by side)', or set ANDROID_NDK_HOME"
ndk_major="$(sed -n 's/^Pkg.Revision *= *\([0-9]*\).*/\1/p' "$ANDROID_NDK_HOME/source.properties")"
[ "${ndk_major:-0}" -ge 25 ] || die "NDK $ndk_major at $ANDROID_NDK_HOME is too old — install r25 or newer"
export ANDROID_NDK_HOME
READELF="$(ls "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-readelf 2>/dev/null | head -n 1)"
[ -x "$READELF" ] || die "llvm-readelf not found in $ANDROID_NDK_HOME"
echo "NDK r$ndk_major: $ANDROID_NDK_HOME"

step "wstunnel v$WSTUNNEL_VERSION source"
mkdir -p "$WORK"
if [ ! -d "$SRC/.git" ]; then
  git clone --depth 1 --branch "v$WSTUNNEL_VERSION" https://github.com/erebe/wstunnel "$SRC"
fi

step "Building (16 KB page-aligned, ring TLS)"
(
  cd "$SRC"
  RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
    cargo +stable ndk -t arm64-v8a -t armeabi-v7a -P "$ANDROID_API" \
    build --release -p wstunnel-cli --no-default-features --features ring
)

step "Installing into jniLibs"
install_abi() {
  local triple="$1" abi="$2" bin
  bin="$SRC/target/$triple/release/wstunnel"
  [ -f "$bin" ] || die "build output missing: $bin"
  mkdir -p "$JNI/$abi"
  cp "$bin" "$JNI/$abi/libwstunnel.so"
  chmod 755 "$JNI/$abi/libwstunnel.so"
}
install_abi aarch64-linux-android arm64-v8a
install_abi armv7-linux-androideabi armeabi-v7a

step "Verifying"
check_abi() {
  local abi="$1" linker="$2" so="$JNI/$1/libwstunnel.so" header program aligns
  header="$("$READELF" -hW "$so")"
  program="$("$READELF" -lW "$so")"
  case "$header" in *"DYN ("*) ;; *) die "$abi: not a PIE executable ($(awk '/Type:/' <<<"$header"))" ;; esac
  case "$program" in *"interpreter: $linker]"*) ;; *) die "$abi: interpreter is not $linker" ;; esac
  aligns="$(awk '$1 == "LOAD" { print $NF }' <<<"$program" | sort -u)"
  echo "$abi: LOAD align $aligns, $(du -h "$so" | cut -f1)"
  [ "$aligns" = "0x4000" ] || die "$abi: LOAD segments are not 16 KB aligned ($aligns)"
}
check_abi arm64-v8a /system/bin/linker64
check_abi armeabi-v7a /system/bin/linker

cat <<EOF

================================================================================
libwstunnel.so v$WSTUNNEL_VERSION is in app/src/main/jniLibs/{arm64-v8a,armeabi-v7a}.
Next: ./gradlew :app:assembleRelease
EOF
