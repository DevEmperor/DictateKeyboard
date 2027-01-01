#!/usr/bin/env bash
#
# Builds libdictate_tinyasr.so — Telegram's TinyASR plus our JNI bridge — for on-device dictation
# (issue #549), and drops it into app/src/main/jniLibs/<abi>/.
#
# Like the sherpa-onnx and Bergamot libraries, the result is a reproducible build artifact and is not
# committed. Everything is fetched into tools/tinyasr/build/ (ignored): TinyASR's sources at one pinned
# commit, and, unless the Rust on this machine can already build for Android, the official toolchain,
# each archive checked against the sha256 below. Nothing is installed on the system.
#
# Usage:  tools/tinyasr/build-android.sh [abi ...]      (default: all three the app ships)
#         tools/tinyasr/build-android.sh --check        (tinyasr-check for this computer, see src/check.rs)
#
set -euo pipefail

# dkaraush/tinyasr, 2027-01-01. The first commit with the fix for words lost when a recording starts in the
# middle of speech (#107 there), which is how a dictation starts.
TINYASR_COMMIT="82df8aaa266baacd80f54f80459028dd24e55b31"
RUST_VERSION="1.100.1"
# From https://static.rust-lang.org/dist/<archive>.sha256, read 2027-01-01.
RUST_ARCHIVES=(
  "e8e8f0a79da23a7526aea34f2da59e96ea8f51e4ef5e5a3831f71f41e63a495e rustc-$RUST_VERSION-x86_64-unknown-linux-gnu"
  "f0a81f7ea2e3238e85fadb3b9f5bc03111ed368697a04dd350567f6ed836d638 cargo-$RUST_VERSION-x86_64-unknown-linux-gnu"
  "27c6ff8ce7d6a968dc98c74e0c214a92a1e7b61d7c2b027189040bc649a4bdc1 rust-std-$RUST_VERSION-x86_64-unknown-linux-gnu"
  "d9daf1a486f35c2fa586ec6404c523bdbb45fc5de4bb491a7e5f8c0f6b798e64 rust-std-$RUST_VERSION-aarch64-linux-android"
  "1353b48156d3e57226cf78a71dea9619c12977120f3f103a4659e4ca21e565c3 rust-std-$RUST_VERSION-armv7-linux-androideabi"
  "2d102317b894f02d8624bec3905b17d7b6025e689b1cd8f697fa1eaedd7e84b5 rust-std-$RUST_VERSION-x86_64-linux-android"
)
MIN_SDK=26
CHECK=false
if [ "${1:-}" = "--check" ]; then CHECK=true; shift; fi
if [ "$#" -gt 0 ]; then ABIS=("$@"); else ABIS=("arm64-v8a" "armeabi-v7a" "x86_64"); fi

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$HERE/../.." && pwd)"
WORK="$HERE/build"
SRC="$WORK/src"
mkdir -p "$WORK"

# Only the library: the repository also carries every model and the web demo, some 250 MB.
if [ ! -d "$SRC/.git" ]; then
  git init --quiet "$SRC"
  git -C "$SRC" remote add origin https://github.com/dkaraush/tinyasr.git
  git -C "$SRC" sparse-checkout set --no-cone /src /include /Cargo.toml /LICENSE
fi
if [ "$(git -C "$SRC" rev-parse --verify --quiet HEAD || true)" != "$TINYASR_COMMIT" ]; then
  git -C "$SRC" fetch --quiet --depth 1 --filter=blob:none origin "$TINYASR_COMMIT"
  git -C "$SRC" checkout --quiet "$TINYASR_COMMIT"
fi

# The Rust on the PATH, if it has the Android targets (rustup target add …); otherwise the official archives.
has_targets() {
  local root
  root="$("$1" --print sysroot 2>/dev/null)" || return 1
  for target in aarch64-linux-android armv7-linux-androideabi x86_64-linux-android; do
    [ -d "$root/lib/rustlib/$target" ] || return 1
  done
}
if has_targets rustc; then
  CARGO="$(command -v cargo)"
  export RUSTC="$(command -v rustc)"
else
  RUST="$WORK/rust-$RUST_VERSION"
  if ! has_targets "$RUST/bin/rustc"; then
    STAGE="$(mktemp -d)"
    trap 'rm -rf "$STAGE"' EXIT
    for entry in "${RUST_ARCHIVES[@]}"; do
      read -r sha name <<<"$entry"
      echo "Fetching $name …"
      curl -fsSL --retry 3 -o "$STAGE/$name.tar.xz" "https://static.rust-lang.org/dist/$name.tar.xz"
      echo "$sha  $STAGE/$name.tar.xz" | sha256sum --check --quiet
      tar -C "$STAGE" -xf "$STAGE/$name.tar.xz"
      (cd "$STAGE/$name" && ./install.sh --prefix="$RUST" --disable-ldconfig --without=rust-docs >/dev/null)
      rm -r "${STAGE:?}/$name" "$STAGE/$name.tar.xz"
    done
  fi
  CARGO="$RUST/bin/cargo"
  export RUSTC="$RUST/bin/rustc"
fi
export CARGO_TARGET_DIR="$WORK/target"
# A home of its own: this build needs nothing from, and leaves nothing in, the user's ~/.cargo.
export CARGO_HOME="$WORK/cargo-home"
cd "$HERE"

if $CHECK; then
  "$CARGO" test --release --offline --locked --lib
  "$CARGO" build --release --offline --locked --bin tinyasr-check
  echo "→ $CARGO_TARGET_DIR/release/tinyasr-check"
  exit 0
fi

SDK="${ANDROID_HOME:-$(grep '^sdk.dir=' "$REPO_ROOT/local.properties" | cut -d= -f2)}"
NDK_VERSION="$(grep '^ndk ' "$REPO_ROOT/gradle/tools.versions.toml" | sed -E 's/.*"(.*)".*/\1/')"
BIN="$SDK/ndk/$NDK_VERSION/toolchains/llvm/prebuilt/linux-x86_64/bin"
[ -x "$BIN/llvm-strip" ] || { echo "Missing NDK $NDK_VERSION — install it via the SDK manager." >&2; exit 1; }

for ABI in "${ABIS[@]}"; do
  case "$ABI" in
    arm64-v8a) TARGET=aarch64-linux-android CLANG="$BIN/aarch64-linux-android$MIN_SDK-clang" ;;
    armeabi-v7a) TARGET=armv7-linux-androideabi CLANG="$BIN/armv7a-linux-androideabi$MIN_SDK-clang" ;;
    x86_64) TARGET=x86_64-linux-android CLANG="$BIN/x86_64-linux-android$MIN_SDK-clang" ;;
    *) echo "No target for $ABI" >&2; exit 1 ;;
  esac
  # Rust's armv7 target leaves NEON out and TinyASR's kernels are written in it. The NDK itself has required NEON
  # of every 32-bit phone since r21, so nothing that runs this app is shut out.
  FLAGS=""
  if [ "$ABI" = armeabi-v7a ]; then FLAGS="-C target-feature=+neon"; fi
  RUSTFLAGS="$FLAGS" "$CARGO" build --release --offline --locked --lib --target "$TARGET"
  OUT="$WORK/out-$ABI"
  mkdir -p "$OUT"
  # Only the JNI functions are exported, so the linker can drop what nothing calls. 16 KB pages: Google Play
  # requires them, and a library without them does not load on such a phone.
  "$CLANG" -shared -O2 -fvisibility=hidden -Wall -Wextra -Wl,--gc-sections -Wl,--exclude-libs,ALL \
    -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,-soname,libdictate_tinyasr.so \
    -o "$OUT/libdictate_tinyasr.so" "$HERE/jni/dictate_tinyasr_jni.c" \
    "$CARGO_TARGET_DIR/$TARGET/release/libdictate_tinyasr.a" -lm -ldl -llog
  DEST="$REPO_ROOT/app/src/main/jniLibs/$ABI"
  mkdir -p "$DEST"
  "$BIN/llvm-strip" --strip-unneeded -o "$DEST/libdictate_tinyasr.so" "$OUT/libdictate_tinyasr.so"
  echo "→ $DEST/libdictate_tinyasr.so ($(du -h "$DEST/libdictate_tinyasr.so" | cut -f1))"
done
