# MJ Store architecture

MJ Store is a fork of [Orion Store](https://github.com/RookieEnough/Orion-Store)
by RookieEnough, redistributed under GPL-3.0. The architecture described here
is Orion Store's native Android architecture, inherited as-is; MJ Store's
fork-level changes are documented in [MIGRATION.md](MIGRATION.md). Upstream's
own architecture notes are kept at [`../ARCHITECTURE.md`](../ARCHITECTURE.md).

## Overview

- **Single-activity, native Android app** written in Kotlin with Jetpack
  Compose and Material 3 Expressive.
- **MVVM**: one `MainViewModel` orchestrates loading, downloads, installs,
  navigation state and overlays; screens are Compose functions reading that
  state.
- **Backend-light**: there is no MJ Store server. The catalog and remote
  configuration are public JSON from
  [Orion-Data](https://github.com/RookieEnough/Orion-Data), and app binaries
  are downloaded from each app's upstream release source (GitHub, GitLab or
  Codeberg).
- **Identity**: application ID `app.mjstore.android`, version `1.0.0`
  (versionCode 1) for the first MJ Store release. The internal Kotlin package
  remains `com.orion.store` from upstream — renaming it would be a huge,
  purely cosmetic diff against upstream and would make future upstream merges
  harder, so it is deliberately kept.

## Stack

| Layer | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose (Compose BOM 2026.09.00), Material 3 Expressive (`material3` 1.5.0-beta01, `MaterialExpressiveTheme`, expressive motion scheme) |
| Build | Gradle 9.7.0 wrapper, Android Gradle Plugin 9.4.1, Kotlin 2.4.20, JDK 21+ (verified JDK 25) |
| SDK levels | compileSdk 37, targetSdk 35, minSdk 24 (Android 7.0+) |
| ABIs | `arm64-v8a`, `armeabi-v7a`, `x86_64` |
| Network | OkHttp 5 (incl. DNS-over-HTTPS) + kotlinx-serialization JSON |
| Images | Coil 3 |
| Privileged install | Shizuku API, Dhizuku API (device owner), root, built-in wireless ADB (`libadb-android` via JitPack, with BouncyCastle/Conscrypt) |
| On-device AI | LiteRT-LM; the engine/model downloads on first use and is excluded from the APK |
| Ads (inherited) | Unity Ads, rewarded only, started on demand — see MIGRATION.md for its status in the fork |
| Tests | JUnit 4, Robolectric + Roborazzi screenshot harness (dev only) |

Versions above are taken from `app/build.gradle.kts` and the root
`build.gradle.kts` at fork time; those files are the source of truth.

## Repository layout

```
app/src/main/java/com/orion/store/
├── OrionActivity.kt        Single activity: splash, edge-to-edge, deep links,
│                           notification permission, refresh-rate handling
├── OrionApp.kt             Application class
├── AutoUpdate.kt           Self-update scheduling/checks
├── Lang.kt                 Language handling
├── data/                   Catalog, models, persistence, pure logic
├── platform/               Android/platform services: installs, downloads,
│                           package tracking, security tooling, AI engines
└── ui/                     Compose screens, theme, MainViewModel
app/src/test/               JVM unit tests (Robolectric where Android APIs are needed)
tools/                      Generators for Material Symbols icons and color schemes
assets/                     Upstream README/store artwork (inherited)
docs/                       MJ Store documentation (this folder)
```

## Runtime flow

```
OrionActivity
  └─ ui/Root.kt  (OrionRoot)
       theme, first-run/maintenance gate, navigation bar, tab host, overlay host
       ├─ navigation = MainViewModel state (current tab, selected app, overlays)
       ├─ CompositionLocals expose the view model, settings and data state
       └─ overlays are ModalBottomSheets with animated dismiss
ui/MainViewModel.kt
  ├─ data/Stores.kt        persisted settings + data state (AtomicFile JSON)
  ├─ data/Repository.kt    catalog/config fetching, mirrors, cache
  ├─ data/CatalogProcessor.kt  turning raw catalog JSON into store listings
  ├─ platform/AppTracker.kt    installed-package tracking, install/uninstall
  └─ platform/DownloadService.kt  foreground download engine + notifications
```

## Data layer (`data/`)

| File | Responsibility |
|---|---|
| `Models.kt` | Catalog/config data classes and `Defaults`: Orion-Data endpoint URLs (config, `apps.json`, `mirror.json`, `stars.json`) with GitHub raw → Codeberg → jsDelivr mirror fallbacks |
| `Repository.kt` | Fetching catalog and config, mirror/host fallback, caching |
| `CatalogProcessor.kt` | Processing raw catalog data into listings; per-app release shards (Orion-Data data contract) |
| `OrionDataPlane.kt` | Sharded index fetching matching Orion-Data's shard layout |
| `Logic.kt` | Pure logic: version comparison, release/asset selection, repo URL parsing, submission/bundle issue bodies, XP/levels |
| `Stores.kt` | Persisted settings and data state |
| `Orbit.kt` | Orbit: tracking apps from arbitrary release pages, Obtainium import |
| `RepoDetect.kt` | Detecting repository type/host from a URL |
| `MagiskRepo.kt` | Magisk Modules Alt Repo catalogs (json-v2 + json) |
| `ShizuRepo.kt` | awesome-shizuku catalog |
| `TokenVault.kt` | Storage for user-supplied API tokens/keys |
| `Failure.kt`, `IsoTime.kt` | Error modelling, ISO time parsing |

### Catalog data source

All catalog data comes from **Orion-Data**
(`github.com/RookieEnough/Orion-Data`), maintained by the Orion Store
project:

- `config.json` (main branch) — catalog configuration only. Its store-identity
  fields (versions, download URL, maintenance, announcements, socials,
  donations) describe Orion Store and are stripped on parse
  (`CatalogProcessor.sanitizeConfig`); MJ Store self-updates only from
  Mouade70/mj-store releases.
- `apps.json`, `stars.json`, per-repo release buckets and Sentinel shards
  (data branch) — listings, star counts and release metadata. `mirror.json`
  is optional and currently 404s upstream; its absence never fails a load.
- Config, apps and mirror each walk their own mirror list (GitHub, GitLab,
  jsDelivr, Codeberg), then the main-branch catalog, then the built-in
  snapshot, so a single blocked host or dead file does not empty the store.

MJ Store does not run its own catalog or mirror. If Orion-Data changes its
format or stops updating, MJ Store inherits that until the fork adapts.

## Platform layer (`platform/`)

| File | Responsibility |
|---|---|
| `AppTracker.kt` | Installed-package scanning, install/uninstall intents, update detection |
| `DownloadService.kt`, `DownloadGate.kt` | Foreground downloads, queue, notifications, gating rules |
| `SessionInstall.kt` | PackageInstaller session installs (incl. split/bundle APKs) |
| `WirelessAdb.kt` | Built-in wireless ADB pairing/install (shell-user installs) |
| `Dhizuku.kt` | Device-owner installs/uninstalls via Dhizuku |
| `ApkInsights.kt`, `OrbitApkProbe.kt` | Inspecting APK metadata before install |
| `Verifier.kt`, `VirusTotal.kt` | Signature/hash verification, VirusTotal lookups |
| `Bundles.kt` | App bundles (curated/custom) |
| `CacheJanitor.kt`, `CacheCleaner.kt`, `CacheCleanerOverlay.kt`, `Sweep.kt` | Cache/storage cleanup tooling |
| `OrionAi.kt`, `LocalLlm.kt` | AI assistant: bring-your-own-key cloud providers and on-device models |
| `WebMigration.kt` | Carrying over data from the Orion 1.x web/Capacitor app |
| `Perf.kt`, `Sounds.kt` | Performance helpers, UI sounds |

Install methods, in increasing privilege: system installer → chosen installer
app → Shizuku → Dhizuku (device owner) → root → built-in wireless ADB. Which
one is used is a user setting; none is required for basic use.

## UI layer (`ui/`)

Compose screens grouped by surface: `StoreScreen.kt` (storefront, lists,
filters), `Detail.kt` (app details), `MyApps.kt` (installed apps/updates),
`OrbitScreen.kt`, `MagiskScreen.kt`, `Settings.kt`, `About.kt`,
`Community.kt` (submissions, bundles, leaderboard), `AiChat.kt`,
`ApkInstall.kt` ("Install with MJ Store" sheet for local APK/bundle files),
`Gate.kt` (forced-update/maintenance gates), `Sheets.kt` (notices, FAQ,
release notes, VirusTotal and bundle sheets), `Xtra.kt` (Shizuku/Sentinel/
donation sheets), `Theme.kt` + `Palettes.kt` + `PaletteMaker.kt` (Material 3
Expressive theming: light/dark/dusk/OLED, Material You, custom palettes),
`Symbols.kt` (generated Material Symbols vectors), plus games and
personalization extras inherited from upstream (`Games.kt`, `Pixel.kt`,
`Wrapped.kt`, …).

Deep links: `mjstore://` is MJ Store's scheme; the upstream `orionstore://`
scheme and `obtainium://` import links are also accepted so existing links
keep working. The app also handles APK/bundle file intents and shared
repository/app URLs.

## Permissions

Declared in `AndroidManifest.xml`; the notable ones are `INTERNET`,
`QUERY_ALL_PACKAGES` and `PACKAGE_USAGE_STATS` (to know what is installed and
what has updates), `REQUEST_INSTALL_PACKAGES` / `REQUEST_DELETE_PACKAGES`,
foreground-service permissions for downloads, and storage access used by the
Sentinel scanner. Advertising-ID and ad-measurement permissions are explicitly
removed. See the manifest comments for the reasoning per permission.

## Self-update

The app checks its own releases from the MJ Store GitHub repository
(`Mouade70/mj-store`) rather than upstream's. Until that repository and its
first release exist, self-update has nothing to find; see MIGRATION.md.

## What MJ Store does not change

To stay mergeable with upstream and honest about authorship, the fork keeps
the internal package name, class names (including `Orion*` names), the
catalog endpoints and the overall architecture. User-visible branding,
application ID, versioning and release endpoints are what change. Details and
the exact checklist are in [MIGRATION.md](MIGRATION.md).
