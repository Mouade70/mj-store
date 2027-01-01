# Testing MJ Store

How MJ Store is tested, and — honestly — what has actually been run. Results
sections are filled in by the maintainer after each verification pass; a
command listed here is not a claim that it passed.

> **Current status:** MJ Store 1.0.0 verification is in progress. The results
> table below is intentionally left as placeholders until the maintainer
> records real runs (date, commit, device, outcome). Do not treat any row as
> passed until it says so with a date.

## Requirements

- JDK 21+ (verified with JDK 25 on 2027-01-01) and the Android SDK (compile SDK 37). The JetBrains Runtime bundled
  with Android Studio works.
- Unit tests run on the JVM (Robolectric where Android APIs are needed); no
  device or emulator is required for them.
- The screenshot harness and any catalog-loading checks need network access,
  because they render against the live Orion-Data catalog.

## Commands

```bash
# Unit tests (all)
./gradlew :app:testDebugUnitTest

# A single test class
./gradlew :app:testDebugUnitTest --tests "com.orion.store.LogicTest"

# Debug APK (also verifies the app compiles and packages)
./gradlew :app:assembleDebug

# Release APK (minified + resource-shrunk; debug-signed unless
# keystore.properties is present — see README "Building")
./gradlew :app:assembleRelease

# Screenshot harness (dev only, needs network; renders the real app with the
# live catalog under Robolectric, PNGs land in app/build/shots)
./gradlew :app:testDebugUnitTest --tests "*ShotsTest*" -Pshots=all
./gradlew :app:testDebugUnitTest --tests "*ShotsTest*" -Pshots=tall
```

Note the test package is still `com.orion.store`, inherited from upstream —
see [MIGRATION.md](MIGRATION.md) for why internal names are kept.

## Test suites in the tree

Unit tests live in `app/src/test/java/com/orion/store/` and are inherited
from Orion Store. At fork time they include:

| Test class | Covers |
|---|---|
| `LogicTest` | Version comparison, image links, repo parsing, submission/bundle issue bodies, profanity filter, XP levels |
| `AiProviderTest` | AI provider configuration/requests |
| `BundlesTest` | App bundle handling |
| `CommunityBuildsLinkTest` | Community build links |
| `DetailDownloadTest` | Download selection from app detail |
| `DownloadGateTest`, `DownloadResumeTest` | Download gating and resume |
| `FlashModuleTest` | Magisk module flashing flow |
| `HapticsTest` | Haptic feedback mapping |
| `MicroGTest` | microG-related handling |
| `OrbitHandOffTest`, `OrbitItemCacheTest` | Orbit hand-off and item caching |
| `PerfTest` | Performance helpers |
| `PlayProtectBlockTest` | Play Protect block handling |
| `RecentFixesVerificationTest`, `Batch285Test` | Regression checks for upstream fix batches |
| `RelayClickTest` | Relay/click handling |
| `VerifierTest` | APK/signature verification |
| `WrappedTest` | Wrapped (year-in-review) logic |
| `ShotsTest` | Screenshot harness (dev only, network, not a pass/fail gate) |

This list describes what exists in the tree, not what has been run for MJ
Store. If a class is added or removed, update this table.

## Results — MJ Store 1.0.0

<!-- Maintainer: replace each placeholder with the real outcome, e.g.
     "✅ Pass — 2027-01-02, commit abc1234, 214 tests, 0 failures" or
     "❌ Fail — <what failed, link/issue>". Never backfill a pass that
     was not actually run. -->

| Check | Command / method | Result |
|---|---|---|
| Unit tests | `./gradlew :app:testDebugUnitTest` | 2027-01-01, JDK 25, compile SDK 37: 288 tests, 257 passed, 31 failed — 30 ShotsTest screenshot-harness failures (Robolectric native runtime / tmp space in the build environment) and 1 live-network test (`LogicTest.appGalleryFetch`). Non-screenshot tests: 257/258 passed. |
| Debug build | `./gradlew :app:assembleDebug` | _TODO: not recorded yet_ |
| Release build | `./gradlew :app:assembleRelease` | Pass 2027-01-01 (signed, minified; lintVital ran as part of assembleRelease, full `lint` task excluded). APK: `app.mjstore.android` 1.0.0 (1), label "MJ Store". |
| Install on a real device | `adb install` / Android Studio run | _TODO: device + Android version not recorded yet_ |
| First launch + catalog load | Manual, live Orion-Data catalog | _TODO: not recorded yet_ |
| Search + app detail | Manual | _TODO: not recorded yet_ |
| Download + install a catalog app | Manual | _TODO: app + result not recorded yet_ |
| Update check for installed apps | Manual | _TODO: not recorded yet_ |
| Orbit: follow a repo, install, update check | Manual | _TODO: not recorded yet_ |
| Local APK/bundle install ("Install with MJ Store") | Manual | _TODO: not recorded yet_ |
| Deep links (`mjstore://`, `orionstore://`, `obtainium://`) | Manual / `adb shell am start` | _TODO: not recorded yet_ |
| Side-by-side install with Orion Store | Manual | _TODO: not recorded yet_ |
| Self-update check against `Mouade70/mj-store` | Manual, after first release exists | _TODO: blocked until first release is published_ |
| Screenshot harness | `-Pshots=all` (dev only) | Not completed 2027-01-01: harness renders, but live catalog fetch failed in the restricted build network, so no publishable MJ Store screenshots yet. Do not reuse upstream screenshots. |

## Manual test notes

<!-- Maintainer: record device model, Android version, build variant and
     commit for each manual pass here. One dated entry per pass. -->

_No manual passes recorded yet._

## Known limitations of the current testing

- There are no instrumented (`androidTest`) tests in the tree; on-device
  behavior (installers, Shizuku/Dhizuku/wireless ADB, notifications) is only
  covered by manual testing.
- Catalog-dependent behavior is tested against the live Orion-Data catalog,
  so results can change when upstream data changes.
- Privileged install paths (Shizuku, Dhizuku, root, wireless ADB) each need
  their own manual pass on suitable hardware; a pass on the system installer
  says nothing about them.
