#!/usr/bin/env bash
# Reproducible build of libprism_mobile.so (Prism Rust core) for MJ Store.
#
# Pins everything that decides the output bytes: Prism commit, Rust/NDK
# versions (checked, not assumed), --locked Cargo deps, SOURCE_DATE_EPOCH,
# path remapping, deterministic strip. Two runs on the same toolchain should
# produce identical SHA-256 per ABI; `--verify-only` checks the .so files
# currently in jniLibs against docs/PRISM_REPRODUCIBLE_BUILD.md's manifest.
#
# Usage:
#   tools/build-prism-core.sh [--verify-only] [--install] [--jobs N]
#   PRISM_SRC=~/workspace/prism-src tools/build-prism-core.sh --install
#
# Without PRISM_SRC the pinned commit is cloned from upstream. Without
# --install, outputs land in tools/prism-out/ and nothing in the app tree
# changes; with --install they replace app/src/main/jniLibs/<abi>/ and the
# generated bindings replace app/src/main/java/app/prism/mobile/core/ffi/.
set -euo pipefail

PRISM_REPO="https://github.com/FortoGraphy/prism-download-manager"
PRISM_COMMIT="911a48de80f593452aaf6667c741104162c8fdbe"   # prism-mobile 1.4.6
PRISM_VERSION="1.4.6"
RUSTC_VERSION="1.101.0"
NDK_VERSION="28.2.13676358"                              # NDK r28c
MIN_SDK=29
ABIS="arm64-v8a armeabi-v7a x86_64"

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
out_dir="$repo_root/tools/prism-out"
verify_only=0; install=0; jobs="${PRISM_JOBS:-2}"
while [ $# -gt 0 ]; do
  case "$1" in
    --verify-only) verify_only=1 ;;
    --install) install=1 ;;
    --jobs) jobs="$2"; shift ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
  shift
done

sha256() { sha256sum "$1" | awk '{print $1}'; }

verify_tree() {
  local base="$1" fail=0
  for abi in $ABIS; do
    local so="$base/$abi/libprism_mobile.so"
    if [ ! -f "$so" ]; then echo "MISSING $so" >&2; fail=1; continue; fi
    echo "$abi  $(sha256 "$so")  $(stat -c%s "$so") bytes"
  done
  return $fail
}

if [ "$verify_only" = 1 ]; then
  echo "jniLibs libprism_mobile.so (compare with docs/PRISM_REPRODUCIBLE_BUILD.md):"
  verify_tree "$repo_root/app/src/main/jniLibs"
  exit $?
fi

# ---- toolchain checks (fail loudly instead of building different bytes) ----
command -v cargo >/dev/null || { echo "cargo not found (rustup, $RUSTC_VERSION)" >&2; exit 2; }
rustc_version="$(rustc --version | awk '{print $2}')"
[ "$rustc_version" = "$RUSTC_VERSION" ] || {
  echo "rustc $rustc_version != pinned $RUSTC_VERSION; output would not be reproducible" >&2; exit 2; }
ndk="${ANDROID_NDK_HOME:-$HOME/workspace/android-toolchain/ndk}"
[ -d "$ndk" ] || { echo "NDK not found at $ndk (set ANDROID_NDK_HOME)" >&2; exit 2; }
ndk_version="$(sed -n 's/^Pkg.Revision *= *//p' "$ndk/source.properties" 2>/dev/null | tr -d '\r')"
[ "$ndk_version" = "$NDK_VERSION" ] || {
  echo "NDK $ndk_version != pinned $NDK_VERSION; output would not be reproducible" >&2; exit 2; }
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
[ -x "$bin/llvm-strip" ] || { echo "llvm-strip missing under $bin" >&2; exit 2; }

# ---- source at the pinned commit ----
src="${PRISM_SRC:-$out_dir/prism-src}"
if [ ! -d "$src/.git" ]; then
  mkdir -p "$out_dir"
  git clone --filter=blob:none "$PRISM_REPO" "$src"
fi
git -C "$src" fetch --quiet origin "$PRISM_COMMIT" 2>/dev/null || true
git -C "$src" checkout --quiet "$PRISM_COMMIT"
head="$(git -C "$src" rev-parse HEAD)"
[ "$head" = "$PRISM_COMMIT" ] || { echo "prism-src HEAD $head != pinned $PRISM_COMMIT" >&2; exit 2; }
if [ -n "$(git -C "$src" status --porcelain --untracked-files=no)" ]; then
  echo "prism-src has local modifications; refusing a non-reproducible build" >&2; exit 2
fi

# ---- deterministic environment ----
export SOURCE_DATE_EPOCH="$(git -C "$src" log -1 --format=%ct)"
export CARGO_INCREMENTAL=0
export CARGO_TERM_COLOR=never
export CARGO_NET_RETRY=10
export ZERO_AR_DATE=1
export ANDROID_NDK_HOME="$ndk" ANDROID_NDK_ROOT="$ndk" ANDROID_NDK="$ndk"
export CARGO_TARGET_DIR="${PRISM_TARGET:-$out_dir/target}"
export CARGO_PROFILE_RELEASE_STRIP=none   # bindings need symbols; we strip the copy
# No absolute build paths in the binary: remap source, cargo home and target.
export RUSTFLAGS="--remap-path-prefix=$src=/prism-src --remap-path-prefix=$HOME/.cargo=/cargo --remap-path-prefix=$CARGO_TARGET_DIR=/target -C debuginfo=0"
stubs="$CARGO_TARGET_DIR/stubs"; mkdir -p "$stubs" "$out_dir/lib"
[ -f "$stubs/libpthread.a" ] || "$bin/llvm-ar" crs "$stubs/libpthread.a"

build_abi() {
  local abi="$1" triple="$2" clang_name="$3"
  local low="${triple//-/_}" up
  up="$(echo "$low" | tr 'a-z' 'A-Z')"
  local clang="$bin/$clang_name"
  [ -x "$clang" ] || { echo "clang missing: $clang" >&2; exit 2; }
  export "CC_$low=$clang" "CXX_$low=$clang++"
  export "AR_$low=$bin/llvm-ar" "RANLIB_$low=$bin/llvm-ranlib"
  export "CARGO_TARGET_${up}_LINKER=$clang"
  export "CARGO_TARGET_${up}_AR=$bin/llvm-ar"
  # 16 KB page alignment (Android 15+), content build-id, static C++ (RAR),
  # no undefined symbols: same flags as Prism's mobile/tools/core-android.sh,
  # extended to armeabi-v7a which upstream does not build.
  export "CARGO_TARGET_${up}_RUSTFLAGS=$RUSTFLAGS -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,--build-id=sha1 -L native=$stubs -C link-arg=-lc++_static -C link-arg=-lc++abi -C link-arg=-Wl,--no-undefined"
  export "BINDGEN_EXTRA_CLANG_ARGS_$low=--sysroot=$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot --target=$clang_name"
  echo "== $abi ($triple, minSdk $MIN_SDK)"
  (cd "$src" && cargo build --locked -p prism-mobile --lib --target "$triple" --profile release -j "$jobs")
  local so="$CARGO_TARGET_DIR/$triple/release/libprism_mobile.so"
  mkdir -p "$out_dir/lib/$abi"
  "$bin/llvm-strip" --strip-unneeded -o "$out_dir/lib/$abi/libprism_mobile.so" "$so"
  # Fail here, not on the phone: alignment + JNI entry point.
  "$bin/llvm-readelf" -lW "$out_dir/lib/$abi/libprism_mobile.so" \
    | awk '$1=="LOAD" && $NF!="0x4000" && $NF!="0x10000" {bad=1} END {exit bad}' \
    || { echo "$abi: not aligned for 16 KB pages" >&2; exit 1; }
  "$bin/llvm-nm" -D --defined-only "$out_dir/lib/$abi/libprism_mobile.so" \
    | grep -q Java_app_prism_mobile_PrismNative_init \
    || { echo "$abi: PrismNative_init missing" >&2; exit 1; }
}

build_abi arm64-v8a   aarch64-linux-android   "aarch64-linux-android$MIN_SDK-clang"
build_abi armeabi-v7a armv7-linux-androideabi "armv7a-linux-androideabi$MIN_SDK-clang"
build_abi x86_64      x86_64-linux-android    "x86_64-linux-android$MIN_SDK-clang"

# ---- UniFFI Kotlin bindings from the finished arm64 library ----
uniffi_version="$(grep -A1 '^name = "uniffi"$' "$src/Cargo.lock" | sed -n 's/^version = "\(.*\)"$/\1/p')"
generator="$CARGO_TARGET_DIR/uniffi-bindgen-$uniffi_version"
if [ ! -x "$generator" ]; then
  (cd "$src" && cargo build --locked -p prism-mobile --features bindgen --bin uniffi-bindgen -j "$jobs")
  cp "$CARGO_TARGET_DIR/debug/uniffi-bindgen" "$generator"
fi
mkdir -p "$out_dir/bindings"
"$generator" generate --language kotlin --no-format \
  --config "$src/mobile/android/uniffi.toml" --out-dir "$out_dir/bindings" \
  "$CARGO_TARGET_DIR/aarch64-linux-android/release/libprism_mobile.so"

echo "== built (prism $PRISM_VERSION @ $PRISM_COMMIT, rustc $RUSTC_VERSION, NDK $NDK_VERSION)"
verify_tree "$out_dir/lib"

if [ "$install" = 1 ]; then
  for abi in $ABIS; do
    mkdir -p "$repo_root/app/src/main/jniLibs/$abi"
    cp "$out_dir/lib/$abi/libprism_mobile.so" "$repo_root/app/src/main/jniLibs/$abi/"
  done
  cp "$out_dir/bindings/app/prism/mobile/core/ffi/prism_mobile.kt" \
     "$repo_root/app/src/main/java/app/prism/mobile/core/ffi/prism_mobile.kt"
  echo "installed into jniLibs + bindings; update the hash manifest in docs/PRISM_REPRODUCIBLE_BUILD.md"
fi
