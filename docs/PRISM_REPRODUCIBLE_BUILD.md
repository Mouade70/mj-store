# Prism core (.so) — reproducible build

`libprism_mobile.so` is Prism's Rust download core (`prism-mobile`, MIT).
The binaries ship in GitHub Release APKs, never in git (`.gitignore`), so
this document + `tools/build-prism-core.sh` are how anyone rebuilds the
exact core MJ Store ships and checks it byte for byte.

## Pinned inputs

| Input | Pin |
|---|---|
| Prism source | https://github.com/FortoGraphy/prism-download-manager @ `911a48de80f593452aaf6667c741104162c8fdbe` (prism-mobile 1.4.6) |
| Rust | rustc/cargo 1.101.0, targets `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android` |
| Android NDK | r28c (`28.2.13676358`), clang per ABI at minSdk 29 |
| Cargo deps | `cargo build --locked` (Prism's `Cargo.lock`, incl. UniFFI 0.33) |
| Link flags | 16 KB max page size, `--build-id=sha1`, static `c++_static`/`c++abi`, `--no-undefined` (Prism's `mobile/tools/core-android.sh`, extended to armeabi-v7a) |
| Determinism | `SOURCE_DATE_EPOCH` = pinned commit time, `CARGO_INCREMENTAL=0`, `ZERO_AR_DATE=1`, `--remap-path-prefix` for source/cargo/target, `debuginfo=0`, `llvm-strip --strip-unneeded` on the shipped copy |

The script refuses to build when rustc/NDK versions differ from the pins or
the Prism checkout is dirty / off-pin: a different toolchain produces a
different binary, and silently shipping that is worse than failing.

## Build

```bash
# verify the .so files currently in jniLibs against the manifest below
tools/build-prism-core.sh --verify-only

# rebuild into tools/prism-out/ (clones the pinned commit if PRISM_SRC unset)
PRISM_SRC=~/workspace/prism-src tools/build-prism-core.sh

# rebuild and install into app/src/main/jniLibs + generated bindings
PRISM_SRC=~/workspace/prism-src tools/build-prism-core.sh --install
```

Each ABI build is checked before it counts: LOAD segments aligned for
16 KB pages and `Java_app_prism_mobile_PrismNative_init` exported.
UniFFI Kotlin bindings are regenerated from the finished arm64 library
(`mobile/android/uniffi.toml`), so bindings and .so always match.

## Hash manifest (shipped since 5.2.0, still current in 5.3.0)

```
arm64-v8a    4ea427643ecc439f3bbebc1a117dafeb6868d4284f8c9753f90d76b5613e76c8  37464016 bytes
armeabi-v7a  667b8aba3e467ce2579a01f3e01e5dd790db7fe42198d973b9d4b2023383ae14  24695916 bytes
x86_64       a27a8289c09b5ab12c1e3b2764ce2f3ddd3fcc77e9cb587ea55676d1567a4b73  41851208 bytes
```

Honest status: these three binaries were built 2027-01-02 with the same
pins/flags the script now encodes, but *before* the script existed (arm64
and x86_64 via Prism's `core-android.sh`, armeabi-v7a via a local variant
of it), and without the path-remapping/`SOURCE_DATE_EPOCH` determinism
flags. A clean rebuild with the script may therefore differ in bytes even
though the source and toolchain are identical. Bit-for-bit reproduction is
**not yet verified**: the next core rebuild must run the script twice from
clean target dirs, compare hashes, and update this manifest with the
script-produced hashes. Until then `--verify-only` proves the shipped
files are the ones recorded here, not that the script reproduces them.

## Updating the core

1. Bump `PRISM_COMMIT`/`PRISM_VERSION` (and toolchain pins if they changed)
   in `tools/build-prism-core.sh` and the table above, together.
2. `tools/build-prism-core.sh --install`, then re-verify the reflective
   surface in `docs/PRISM_BRIDGE.md` against the regenerated bindings
   (record field order/count, getter names) before releasing.
3. Update the hash manifest from the script output.
4. Phone-test (docs/PRISM_BRIDGE.md checklist): the JVM tests fake the
   core, they cannot load the Android .so.
