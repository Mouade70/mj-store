# MJ Store

**An open-source Android app store for software published in the open.**

MJ Store is a native Android store client that browses a public JSON catalog,
resolves app releases directly from their upstream sources (GitHub, GitLab and
Codeberg), and installs and updates them on-device — with the source of every
download visible instead of hidden behind a private backend.

> **Status:** MJ Store 2.0.0 — the user interface was rebuilt from zero
> (`mj.store.ui`: Today, Apps, Games, Search, Library, app detail) and every
> Orion UI screen was deleted; only the catalog/download/install/update
> engine is kept from the fork. OTA updates come from this repository's
> [Releases](https://github.com/Mouade70/mj-store/releases). MJ Music is
> featured inside the store. Download the APK from Releases or build from
> source (see [Building](#building)).

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%207.0%2B-green.svg)](#requirements)

---

## Attribution — read this first

MJ Store is a **fork of [Orion Store](https://github.com/RookieEnough/Orion-Store)
by RookieEnough (RookieZ)**, used and redistributed under the
**GNU General Public License v3.0** (see [LICENSE](LICENSE)).

- The store engine (catalog, download, install, updates) comes from the
  Orion Store project. The entire user interface in `mj.store.ui` is new MJ
  code written for MJ Store 2.0.0; all Orion UI screens were deleted.
  Changes are tracked in [CHANGELOG.md](CHANGELOG.md) and
  [DESIGN.md](DESIGN.md).
- MJ Store is **not** Orion Store, is not affiliated with or endorsed by
  RookieEnough, and its builds are signed with a different key under a
  different application ID (`app.mjstore.android`). It installs alongside
  Orion Store rather than updating it.
- Catalog data comes from the public
  **[Orion-Data](https://github.com/RookieEnough/Orion-Data)** repository
  maintained by the Orion Store project. MJ Store does not operate its own
  catalog backend; see [Catalog data](#catalog-data).
- Upstream credits for bundled/integrated components (Shizuku, Dhizuku,
  Universal Android Debloater Next Generation, Magisk Modules Alt Repo,
  awesome-shizuku, Install with Options) are listed under
  [Credits](#credits) and remain the property of their respective authors
  under their own licenses.

If you want the original project, its releases, community and support
channels, go to [Orion Store](https://github.com/RookieEnough/Orion-Store).
Please do not report MJ Store issues to the Orion Store project, or vice versa.

## Features

Inherited from Orion Store and present in this codebase:

- **Public catalog** — app listings, configuration and notices are plain JSON
  fetched from Orion-Data, with mirror fallbacks (GitHub raw, Codeberg,
  jsDelivr) so the store keeps working when one host is unreachable.
- **Multi-source releases** — releases are resolved from GitHub, GitLab and
  Codeberg; the app detects device ABI, recommends the right APK variant and
  can lock a preferred variant.
- **Orbit** — follow any app from the page it is published on (a repository, a
  store page or a direct file link) and get installs and update checks for it,
  including importing Obtainium exports and `obtainium://` links. Orbit is
  MJ Store/Orion's own implementation; it does not include Obtainium code.
- **Update center** — foreground download engine with notifications, a
  persistent queue, batch updates and per-app ignore rules.
- **Native install flow** — system installer, a chosen installer app, Shizuku
  silent installs, Dhizuku device-owner installs, root, and a built-in
  wireless ADB installer.
- **Install local files** — open APK, XAPK, APKM, APKS or a zip of APKs from a
  file manager; bundles are reduced to the pieces the device needs.
- **Sentinel security tooling** — malware scans of installed apps and
  VirusTotal checks of an APK before installing it.
- **Guardian power tools** — permission review/revocation, APK extraction, and
  debloating system apps without root, rated with the Universal Android
  Debloater database.
- **Shizuku apps and Magisk modules** — dedicated sections browsed from the
  public awesome-shizuku catalog and the Magisk Modules Alt Repo JSON
  catalogs.
- **AI assistant** — find catalog apps by description or ask how a feature
  works, using your own Gemini / ChatGPT / Claude API key, or an on-device
  model that runs offline (downloaded on first use, not shipped in the APK).
- **Personalization** — Material 3 Expressive design with light, dark, dusk
  and OLED themes, Material You colors, custom palettes, layouts and tabs.
- **Community features** — app submissions, custom bundles and an XP/level
  system, inherited from upstream. The leaderboard and ad-watching quest are
  disabled until MJ Store has its own backend/ad account; no ad SDK ships.

## Catalog data

MJ Store is a client only. The catalog it displays — `apps.json`, remote
configuration, mirrors, star counts and release metadata — is maintained in
**[RookieEnough/Orion-Data](https://github.com/RookieEnough/Orion-Data)** and
fetched at runtime from its public endpoints (GitHub, GitLab, jsDelivr and
Codeberg mirrors, plus the main-branch catalog and a built-in snapshot as
fallbacks). Only the catalog fields of that config are trusted: its
store-version, maintenance, announcement, social and donation fields describe
Orion Store and are stripped on parse, and MJ Store self-updates only from
[Mouade70/mj-store](https://github.com/Mouade70/mj-store) releases. MJ Store
does not control the catalog data: listings can change or disappear upstream.

Downloads themselves come from each app's upstream release source. Always
check that a release really comes from the developer you expect before
installing it; MJ Store shows the source so you can.

## Requirements

- Android 7.0 (API 24) or newer; target SDK 35.
- Architectures: `arm64-v8a`, `armeabi-v7a`, `x86_64`.
- To build: JDK 21+ (verified with JDK 25) and the Android SDK (compile SDK 37). The JetBrains
  Runtime bundled with Android Studio works.

## Building

```bash
git clone https://github.com/Mouade70/mj-store.git
cd mj-store

./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # unit tests
```

The debug APK is written to `app/build/outputs/apk/debug/`.

Release builds are minified and resource-shrunk. Signing is read from a local
`keystore.properties` in the project root, which is **never committed**:

```properties
storeFile=/path/to/your.keystore
keyAlias=your-alias
storePassword=...
keyPassword=...
```

```bash
./gradlew :app:assembleRelease
```

Without `keystore.properties`, the release build falls back to the debug
signing key — fine for local testing, never for distribution. Keep your
release keystore backed up: Android only accepts updates signed with the same
key, so losing it means users must uninstall and reinstall.

You can also open the project folder in Android Studio and run the `app`
configuration on a device.

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — how the app is put together.
- [docs/MIGRATION.md](docs/MIGRATION.md) — what changed in the fork from
  Orion Store, and what installing MJ Store means for existing Orion users.
- [docs/TESTING.md](docs/TESTING.md) — test suites, commands and results.
- [CHANGELOG.md](CHANGELOG.md) — MJ Store release history.
- [ARCHITECTURE.md](ARCHITECTURE.md) — upstream's original architecture notes,
  kept as inherited.

## Contributing

Issues and pull requests for MJ Store are welcome in this repository,
including catalog listing problems (missing apps, wrong versions, broken
metadata); catalog data itself currently lives in Orion-Data (see above), so
some fixes are forwarded upstream.

By contributing you agree that your work is licensed under GPL-3.0, the same
license as the rest of the project.

## Credits

- **[Orion Store](https://github.com/RookieEnough/Orion-Store)** by
  RookieEnough (RookieZ) — the upstream project MJ Store is forked from,
  GPL-3.0.
- **[Orion-Data](https://github.com/RookieEnough/Orion-Data)** — the public
  catalog data MJ Store reads.
- **[Shizuku](https://github.com/RikkaApps/Shizuku)** by RikkaApps — silent
  installs and Guardian tools.
- **[Dhizuku](https://github.com/iamr0s/Dhizuku)** and the
  [Dhizuku API](https://github.com/iamr0s/Dhizuku-API) by iamr0s (MIT) —
  device-owner installs and uninstalls.
- **[Universal Android Debloater Next Generation](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation)**
  — package notes and removal ratings behind Debloat.
- **[Magisk Modules Alt Repo](https://github.com/Magisk-Modules-Alt-Repo/json)**
  — the public JSON catalog behind the Magisk modules section.
- **[awesome-shizuku](https://github.com/timschneeb/awesome-shizuku)** — the
  public JSON catalog behind the Shizuku apps section.
- **[Install with Options](https://github.com/zacharee/InstallWithOptions)**
  by Zachary Wander (MIT) — inspiration for the "Install with options" sheet;
  the implementation here is Orion's own, on top of `pm install`.
- **[Obtainium](https://github.com/ImranR98/Obtainium)** by Imran Remtulla —
  Orbit follows the same idea of tracking apps from their release pages and
  can import Obtainium exports/links; no Obtainium code is included.

## License

MJ Store is free software licensed under the **GNU General Public License
v3.0**. See [LICENSE](LICENSE) for the full text. In short: you may use,
study, share and modify it, and if you distribute a modified version you must
provide its source under the same license and keep the attribution and license
notices intact.
