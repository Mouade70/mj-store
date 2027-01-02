# Prism core bridge (JNI/UniFFI) — design and wiring

MJ Store downloads run on Prism's real Rust core (`prism-mobile`, UniFFI)
instead of only the clean-room Kotlin engine in `docs/PRISM_ENGINE.md`.
**Shipped since 5.2.0 (versionCode 12):** `libprism_mobile.so` for
arm64-v8a (37 MB), armeabi-v7a (25 MB) and x86_64 (42 MB) plus the generated
UniFFI bindings (`app/src/main/java/app/prism/mobile/core/ffi/prism_mobile.kt`)
are in the APK. The .so files live in `app/src/main/jniLibs/<abi>/` locally
and ship in GitHub Release APKs — never in git (`.gitignore`).

## Pieces

| Piece | Where | Notes |
|---|---|---|
| Bridge | `app/src/main/java/mj/store/prism/PrismBridge.kt` | All Prism access by reflection; no compile-time dependency on the bindings or the .so |
| Bindings | `app/src/main/java/app/prism/mobile/core/ffi/prism_mobile.kt` | UniFFI-generated (25,506 lines), copied verbatim from the core build; do not hand-edit |
| Native core | `app/src/main/jniLibs/<abi>/libprism_mobile.so` | Built from Prism `prism-mobile`; git-ignored, ships in Release APKs only |
| Runtime deps | `app/build.gradle.kts` | JNA 5.19.1 (aar) + rustls-platform-verifier 0.2.0, versions from Prism's `mobile/android` (see below) |
| JNI shim | `app/src/main/java/app/prism/mobile/PrismNative.kt` | Package/class name fixed by the native symbol `Java_app_prism_mobile_PrismNative_init` (TLS cert verifier needs the app Context). Mirrors Prism's own Android app |
| Wiring | `Downloads` in `com/orion/store/platform/DownloadService.kt` | `init` warms the core, `fetch` tries Prism first, `cancel` forwards |
| R8 rules | `app/proguard-rules.pro` | Keep `app.prism.mobile.**` and `mj.store.prism.**` (reflection + JNI names) |

## How a download flows

`Downloads.start(url, fileName, urgent)` keeps its exact contract: queue gate
(`maxDownloads`), wake lock, foreground service, `state: StateFlow<Map<String,
Dl>>`, finished file at `Downloads.dir()/fileName`. Inside `fetch`, before the
Kotlin retry loop:

1. Eligibility (`PrismBridge.ineligibleReason`): Prism is skipped when
   - the kill switch `PrismBridge.enabled` is off,
   - SDK < 29 (Prism's Android build is `min_sdk=29`),
   - no supported ABI (`arm64-v8a`, `armeabi-v7a` or `x86_64` — all three
     ship a .so since 5.2.0; the API 29 gate above still applies),
   - the URL needs MJ's scoped auth headers (`AssetAuth`): Prism's
     `WebSession` carries cookies/UA/referer only, no `Authorization`, so
     token downloads would fail there,
   - the URL is not http(s),
   - or the download is `urgent` (self-update never depends on Prism).
2. `awaitReady(5s)`: core starts once per process off the main thread
   (`PrismNative.load` → `startPrism(StartConfig, Listener)` →
   `setConnection(online, unmetered)`; MJ has no metered gate, the tap is the
   yes, and `MobileDataQuestion` events for our ids are answered yes).
   `StartConfig`: data `filesDir/prism-core`, cache `cacheDir/prism-core`,
   download dir = `Downloads.dir()`, tools dir = native library dir.
3. Add download: `captureOpen(url, WebSession(referer = MJ's #fragment))`;
   non-`HTTP` captures are cancelled and fall back (video/torrent need
   yt-dlp/ffmpeg, which MJ does not ship). Then
   `captureConfirm(CaptureAnswer(fileName, saveDir = Downloads.dir(),
   start = Start.Now, conflict = OVERWRITE, wifiOnly = false,
   extract = false, overMobile = true))` → `Item.id`.
4. Progress: `Listener.onEvent` `Progress`/`ItemsChanged` map to
   `Dl(progress %, downloadedBytes, totalBytes, speedBytesPerSec,
   segments = connections)`. A 2 s `details(id)` poller is the safety net for
   missed events and the stall watchdog (3 min without byte progress →
   fall back).
5. Complete: `Completed` event / `details` status `COMPLETED` → `Item.path`
   is moved to the exact `dir()/fileName` if Prism renamed it, verified
   non-empty, Prism's list entry deleted with `deleteFiles = false`.
   `Downloads` then publishes `SUCCESSFUL` exactly as before.
6. Cancel: `Downloads.cancel` → `pauseItems([id])` +
   `deleteItems([id], deleteFiles = true, permanent = true)`; the caller's
   cancelled set prevents any fallback restart.
7. Failure/stall/exception at any point: Prism's partial file is deleted
   (`deleteItems(deleteFiles = true)`, awaited, 10 s cap) **before** the
   Kotlin engine writes the same name, then the existing 3-retry Kotlin loop
   runs unchanged. Worst case is a re-download, never a corrupt mix.

## Fallback when the .so (or bindings) fail

- `System.loadLibrary("prism_mobile")` throws `UnsatisfiedLinkError`, or
  `Class.forName("app.prism.mobile.core.ffi.…")` throws
  `ClassNotFoundException`, or `startPrism` throws: caught as `Throwable`,
  `availability = Unavailable(reason)`, terminal for the process
  (`startPrism` is once-per-process), every download uses the Kotlin engine.
  This is also the state on API < 29 devices and in builds made without the
  jniLibs .so files (e.g. a fresh git clone): behaviour identical to before
  the bridge.
- A core that starts but fails a download falls back per-download (above);
  the core stays ready for the next one.

## API surface used (UniFFI → Rust)

From `crates/prism-mobile/src/{lib,downloads,types,network}.rs`, package
`app.prism.mobile.core.ffi` (`mobile/android/uniffi.toml`,
`cdylib_name = "prism_mobile"`):

- `startPrism(StartConfig, Listener): Prism`, `Prism.setConnection(Connection)`
- `Prism.captureOpen(String, WebSession?): Capture`
- `Prism.captureConfirm(CaptureAnswer): Item` (suspend, invoked reflectively
  with a `Continuation`)
- `Prism.captureCancel(String)`, `Prism.pauseItems(List<String>)`
- `Prism.deleteItems(List<String>, Boolean, Boolean): Boolean` (suspend)
- `Prism.details(String): Details?`, `Prism.answerMobileData(List<String>, Boolean)`
- `Listener.onEvent(Event)` via `java.lang.reflect.Proxy`; consumed variants:
  `Progress`, `Completed`, `Failed`, `ItemsChanged`, `MobileDataQuestion`
- Records constructed positionally in Rust field order: `StartConfig` (12),
  `CaptureAnswer` (13), `WebSession` (4), `Connection` (4); enums `Os.ANDROID`,
  `Conflict.OVERWRITE`, sealed `Start.Now`; getters on `Capture`/`Item`/
  `Progress`/`Details`. `record()` asserts the field count, so an upstream API
  change fails loudly into the Kotlin fallback instead of corrupting a call.

## ABI splits (5.2.0 decision)

The core is 25-42 MB per ABI; a universal APK would carry ~104 MB of native
code for one device. MJ Store therefore ships **ABI split APKs**
(`splits.abi` in `app/build.gradle.kts`, no universal APK):
`mj-store-5.2.0-arm64-v8a.apk` (primary, almost all phones),
`mj-store-5.2.0-armeabi-v7a.apk`, `mj-store-5.2.0-x86_64.apk`. All splits
keep the same versionCode. OTA (`MjOta.parseUpdate`) picks the release
asset matching the device ABI by whole ABI token (never substring: an
x86-only device is not offered the x86_64 asset), in device preference
order, with an untagged universal asset as fallback; a release with no
matching asset is skipped in favour of an older matching one. Callers
without ABI info (pre-5.2.0 installs) get the arm64-v8a asset wherever it
sits in the asset list, so upload order no longer matters. Covered by
`MjOtaTest` (arm64/v7a/x86/x86_64, missing ABI, universal, old caller).

## Versions and repositories

- JNA `net.java.dev.jna:jna:5.19.1` (aar) — Prism's
  `mobile/android/gradle/libs.versions.toml`.
- rustls-platform-verifier `org.rustls:rustls-platform-verifier:0.2.0` —
  matches the `rustls-platform-verifier-android` crate in Prism's
  `Cargo.lock`; not on Maven Central, resolved from the rustls project's
  maven archive via `exclusiveContent` in `settings.gradle.kts` (same as
  Prism's own app), or pre-fetched in the local-maven environment.
- The rustls AAR's `network_security_config` (CRL cleartext exceptions) is
  merged into MJ Store's own config, which overrides the library resource
  of the same name.
- R8 keeps: `app.prism.mobile.**`, `mj.store.prism.**`, `com.sun.jna.**`,
  `org.rustls.platformverifier.**` (Prism's own rules).

## Verified against the generated bindings (5.2.0)

Compiled `prism_mobile.kt` + `PrismNative` + `PrismBridge` + `MjOta` with
kotlinc 2.4.20 (android-37, JNA 5.19.1, coroutines 1.11.0) and checked the
bridge's reflective surface against the compiled classes. Mismatches found
and fixed in the bridge:

1. Records with default fields get a synthetic default-args constructor
   (mask + marker) longer than the primary — excluded in `record()`.
2. `Connection`'s primary constructor is **private** (ULong `link` field);
   `record()` uses declared constructors with `setAccessible`, or the
   fields+marker synthetic constructor.
3. Unsigned getters are name-mangled (`Progress.getDownloaded-s-VKNKU`,
   `getSize-6VbMDqA`, `getConnections-pVg5ArA`) — `getter()` matches the
   mangled suffix; without this progress never fires and the stall watchdog
   would kill every Prism download at 3 minutes.
4. Nullable `ULong?` (`Progress.size`) boxes as `kotlin.ULong`, not
   `Number` — unwrapped in `emitProgress`.

Confirmed as-is: facade `Prism_mobileKt.startPrism(StartConfig, Listener)`,
record field order/count (StartConfig 12, CaptureAnswer 13, WebSession 4,
Connection 4), `Os.ANDROID`, `Conflict.OVERWRITE`, `Start.Now` object,
`ItemKind.HTTP`, `Status.COMPLETED/FAILED`, Prism method arities
(captureConfirm/deleteItems suspend = +Continuation), Event variant getters.
Unit tests: PrismBridgeTest + MjOtaTest. Since 5.3.0 also
`PrismDownloadTest` (fake reflective core + local HTTP server: exact-bytes
download, Range resume after a dropped connection, renamed-file move,
cancel pause+delete, stall/failure fallback deleting the partial,
non-HTTP/exception fallback, duplicate-name refusal) and
`PrismFallbackTest` (core missing/disabled → Kotlin engine completes
byte-exact). The fake core tests MJ Store's side of the contract; the real
.so still needs the phone test below.

## Rebuilding the .so

`tools/build-prism-core.sh` rebuilds all three ABIs + bindings from the
pinned Prism commit/toolchain; see `docs/PRISM_REPRODUCIBLE_BUILD.md`
(pins, hash manifest, and the honest not-yet-bit-verified status).

## Building the release

```bash
export JAVA_HOME=~/workspace/android-toolchain/jdk25
export GRADLE_USER_HOME=~/workspace/.gradle-mjstore
~/workspace/android-toolchain/gradle-9.8.2/bin/gradle :app:assembleRelease
# -> app/build/outputs/apk/release/app-{arm64-v8a,armeabi-v7a,x86_64}-release.apk
unzip -l app/build/outputs/apk/release/app-arm64-v8a-release.apk | grep libprism
```

Signing comes from the local `keystore.properties` (never committed).
Rename outputs to `mj-store-<version>-<abi>.apk` for the GitHub Release.

## Still unverified (needs a real phone)

Phone-test on arm64 (API 29+): plain APK download through Prism,
progress/speed/segments in UI, cancel mid-download, kill-app resume,
fallback by removing the .so, token-repo download still on Kotlin,
self-update urgent path untouched, armeabi-v7a device if available.
Licence: Prism is MIT (see `CREDITS.md`); Prism's `THIRD_PARTY.md` /
`mobile/licences.json` carry the notices for crates compiled into the .so
(incl. the UnRAR paragraph if the `rar` feature stays on).
