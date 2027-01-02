<p align="center">
  <img src="docs/banner.svg" alt="MJ Store" width="100%">
</p>

<p align="center">
  <strong>An independent, open-source Android app store with editorial discovery, verified sources, free alternatives, and the real Prism download core.</strong>
</p>

<p align="center">
  <a href="https://github.com/Mouade70/mj-store/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Mouade70/mj-store?label=release&color=e31b23"></a>
  <a href="https://github.com/Mouade70/mj-store/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Mouade70/mj-store/total?color=111113"></a>
  <img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B-3ddc84">
  <a href="LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-0071e3"></a>
</p>

---

**MJ Store** helps you discover open-source Android apps, see exactly where each download comes from, and install or update it on your device. It combines an App Store-style editorial interface with multiple public catalogs, signature-verified F-Droid-format repositories, free alternatives to everyday apps, and fast segmented downloads.

No ads. No trackers. No fake listings.

## Download

Choose the APK that matches your device architecture. **Almost all modern phones use `arm64-v8a`.**

| Device | Download | Typical use |
|---|---|---|
| **ARM64** | [mj-store-5.3.0-arm64-v8a.apk](https://github.com/Mouade70/mj-store/releases/download/v5.3.0/mj-store-5.3.0-arm64-v8a.apk) | Modern Android phones and tablets |
| **ARMv7** | [mj-store-5.3.0-armeabi-v7a.apk](https://github.com/Mouade70/mj-store/releases/download/v5.3.0/mj-store-5.3.0-armeabi-v7a.apk) | Older 32-bit ARM devices |
| **x86_64** | [mj-store-5.3.0-x86_64.apk](https://github.com/Mouade70/mj-store/releases/download/v5.3.0/mj-store-5.3.0-x86_64.apk) | Emulators and x86_64 devices |

All current builds are on the [Releases page](https://github.com/Mouade70/mj-store/releases/latest). MJ Store also updates itself only from this repository, selecting the asset that matches your device ABI and verifying its size and SHA-256 digest before installation.

### Install

1. Download the APK for your architecture.
2. Open it and allow installation from your browser or file manager if Android asks.
3. Install MJ Store, open **Today**, and start discovering apps.

> Android 7.0 (API 24) or newer is required. The Prism native core is used on Android 10 (API 29) and newer; older devices automatically use the built-in Kotlin download engine.

## Preview

<p align="center">
  <img src="assets/mj-icon-512.png" width="144" alt="MJ Store icon">
</p>

<p align="center">
  <img src="docs/screenshots/v53-preview-mock.png" width="520" alt="MJ Store v5.3 design preview">
</p>

<p align="center"><sub>Design preview of the v5.3 editorial interface. Real-device captures will replace this preview as the visual QA set is finalized.</sub></p>

## Why MJ Store?

| Need | MJ Store approach |
|---|---|
| Discover good open-source apps | Editorial **Today**, numbered charts, and dedicated divisions for apps, games, TV, movies, music, developer tools, customization, privacy, and more |
| Know where an APK comes from | Source labels on app pages, HTTPS-only downloads, and signature-verified repository indexes |
| Replace everyday proprietary apps | Curated **Alternatives** for 26 daily apps, shown in Search and on Today |
| Download large apps reliably | Real Prism Rust core with segmented transfers, resume, progress, speed, and a Kotlin fallback |
| Keep apps current | Installed-app detection, update lists, Update All, ignore rules, and ABI-aware self-update |
| Use a store that feels native | Light-first editorial design, dark mode, RTL support, adaptive layouts, and spring motion |

## Features

### Discovery

- **Today** — editorial hero, **From MJ**, Trending Now, Alternatives, and separate sections for Movies & Video, Music & Audio, Developer Tools, Customize Your Phone, TV Apps, Games, Anime, Privacy & Security, Social, Reading, Productivity, Education, Health & Fitness, Browsers, Media, and Utilities.
- **Apps / Games / TV** — division rows with real counts, category chips, filters, sorting, and numbered Top Charts. TV apps have their own tab.
- **Search** — instant ranked results, typo tolerance, recent searches, trending searches, category shortcuts, and alternative-app cards.
- **App pages** — official artwork, stars, downloads, version, size, Preview screenshots, About, Information, source, similar apps, and live GET / OPEN / UPDATE progress.
- **From MJ** — MJ's own apps inside the store, starting with [MJ Music](https://github.com/Mouade70/mj-music).

### Free alternatives

Search for a familiar daily app and MJ Store can suggest a free or open-source replacement before the regular results:

- **YouTube** → NewPipe, LibreTube, PipePipe
- **Spotify / Apple Music / YouTube Music** → **MJ Music first**
- Instagram, TikTok, X, WhatsApp, Telegram, Chrome, Gmail, Maps, Drive, Photos, Netflix, and more are covered by the curated alternatives map.

Where an alternative uses a different network or account system, MJ Store says so instead of pretending it is a drop-in clone.

### Downloads and installation

- **Real Prism core** — MJ Store ships Prism's Rust `prism-mobile` native library for `arm64-v8a`, `armeabi-v7a`, and `x86_64`, connected through UniFFI/JNI.
- Segmented downloads with live percentage, downloaded size, speed, connection count, cancellation, and resume support.
- Automatic fallback to MJ Store's Kotlin engine if the native core is unavailable, a download stalls, or a request needs scoped authentication headers.
- Persistent download queue and foreground operation.
- Install through the system installer, Shizuku, Dhizuku, root, or wireless ADB.
- Local APK, XAPK, APKM, and APKS installation.
- Batch updates, per-app ignore rules, favorites, installed apps, and download history in **Library**.

### Design

- Independent MJ identity with a geometric MJ mark.
- Light-first editorial layout inspired by modern iOS and App Store presentation, without copying Apple assets.
- Floating Liquid Glass navigation on phones, navigation rail on larger screens, and adaptive grids.
- Dark mode, dynamic color, RTL layouts, large touch targets, and accessibility semantics.
- Inter Variable typography tuned for an SF-style reading rhythm; Arabic uses the system font fallback.
- Material Symbols icons and Lottie animation from licensed ready-made components.

## Sources

MJ Store merges public catalogs and deduplicates apps by package. Every source can be enabled or disabled in **Settings → Catalog Sources**, with live health status.

| Source group | Default | Notes |
|---|---:|---|
| Public app catalog | On | Mirror fallbacks, ETag/offline cache, embedded snapshot |
| Guardian Project | On | Signature-verified F-Droid-format repository |
| microG | On | Signature-verified F-Droid-format repository |
| Bitwarden | On | Official F-Droid-format repository |
| Briar | On | Official F-Droid-format repository |
| NewPipe | On | Official F-Droid-format repository |
| Molly | On | Official F-Droid-format repository |
| KDE | Off | ABI-aware build selection |
| SimpleX | Off | Beta channel, ABI-aware build selection |
| IzzyOnDroid | Off | Large index; Wi-Fi-only setting can apply |
| F-Droid main | Off | Very large index; enable when you want the full catalog |

Since v5.3.0, F-Droid-format indexes are verified before parsing:

1. The signed repository entry must match the pinned SHA-256 signing-key fingerprint.
2. The signed entry pins the index by SHA-256, size, timestamp, and maximum age.
3. The downloaded index must match that pin exactly.

Verification fails closed. A source is never presented as a safety guarantee; Android still checks the APK signature during installation. See [docs/SOURCES.md](docs/SOURCES.md).

## Architecture

```mermaid
flowchart TD
    UI["MJ interface<br/>Today · Apps · Games · TV · Search · Library"]
    VM["Store state and discovery<br/>ranking · alternatives · filters"]
    Catalog["Catalog layer<br/>public catalog · verified repositories"]
    Releases["Release resolution<br/>GitHub · GitLab · Codeberg"]
    Prism["Prism Rust core<br/>segmented download and resume"]
    Kotlin["Kotlin fallback engine"]
    Install["Install ladder<br/>system · Shizuku · Dhizuku · root · ADB"]
    OTA["MJ Store OTA<br/>ABI match · SHA-256 verification"]

    UI --> VM
    VM --> Catalog
    Catalog --> Releases
    Releases --> Prism
    Prism -. fallback .-> Kotlin
    Prism --> Install
    Kotlin --> Install
    OTA --> Install
```

The interface, MJ identity, alternatives, source verification, Prism bridge, and OTA selection are MJ Store work. The underlying store engine retains its GPL attribution below.

More detail:

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — application structure
- [DESIGN.md](DESIGN.md) — MJ design system and motion
- [docs/DESIGN_SYSTEM_V5.md](docs/DESIGN_SYSTEM_V5.md) — design tokens and adaptive layout
- [docs/SOURCES.md](docs/SOURCES.md) — catalog sources and index verification
- [docs/PRISM_BRIDGE.md](docs/PRISM_BRIDGE.md) — Prism integration and fallback behavior
- [docs/PRISM_REPRODUCIBLE_BUILD.md](docs/PRISM_REPRODUCIBLE_BUILD.md) — rebuilding the native core
- [docs/TESTING.md](docs/TESTING.md) — tests and verification notes
- [CHANGELOG.md](CHANGELOG.md) — release history

## Building from source

### Requirements

- JDK 21 or newer
- Android SDK with compile SDK 37
- Android 7.0 (API 24) or newer to run the app

```bash
git clone https://github.com/Mouade70/mj-store.git
cd mj-store
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Release builds produce ABI split APKs. Signing is read from a local `keystore.properties` file that is never committed. Without it, release builds use the debug key for local testing only.

The Prism `.so` binaries are not stored in Git; they ship inside the GitHub Release APKs. A fresh clone therefore uses the Kotlin fallback until the native core is rebuilt by following [docs/PRISM_REPRODUCIBLE_BUILD.md](docs/PRISM_REPRODUCIBLE_BUILD.md).

## Privacy and safety

- No advertising SDK.
- No analytics or tracking SDK.
- Downloads use HTTPS.
- Repository indexes are signature-verified and fail closed.
- Self-update assets must come from this repository and match the device ABI.
- Source labels show where an app came from; they do not claim that a source makes an app safe.

## Contributing

Issues and pull requests are welcome. Please include your Android version, device architecture, MJ Store version, and clear reproduction steps for bugs. Screenshots are especially useful for layout problems.

By contributing, you agree that your contribution is licensed under GPL-3.0.

## Credits

MJ Store uses licensed ready-made components instead of reinventing every piece:

- **Prism** download core — MIT License
- **Material Symbols** icons — Apache License 2.0
- **Jetpack Compose and Material 3** — Apache License 2.0
- **Coil** image loading — Apache License 2.0
- **Lottie for Android** — Apache License 2.0
- **OkHttp** — Apache License 2.0
- **Inter Variable** — SIL Open Font License 1.1
- Catalog and repository metadata remain the property of their respective projects and authors.

Full notices are in [CREDITS.md](CREDITS.md).

## Attribution

MJ Store's underlying store engine is derived from Orion Store by RookieEnough and is used under the GNU General Public License v3.0. The MJ interface, icon, identity, alternatives, source-verification work, Prism bridge, and product direction are original MJ work. MJ Store is independent and is not affiliated with or endorsed by the upstream project; please report MJ Store issues in this repository.

## License

MJ Store is free software licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

You may use, study, share, and modify it. If you distribute a modified version, you must provide its source under the same license and keep the attribution and license notices intact.
