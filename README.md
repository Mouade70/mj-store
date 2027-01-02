# MJ Store

<p align="center">
  <img src="assets/mj-icon-512.png" width="128" alt="MJ Store icon">
</p>

**An open-source Android app store with an iOS 26 editorial design — by MJ.**

MJ Store browses a public catalog of open-source apps, resolves releases
directly from their original sources (GitHub, GitLab, Codeberg), and installs
and updates them on-device. Every download shows where it comes from.

> **Status:** MJ Store 5.3.0 — real Prism Rust download core
> (arm64-v8a / armeabi-v7a / x86_64 split APKs, Kotlin engine fallback),
> artwork hero cards, Material Symbols icons and Lottie animation
> (licensed ready-made pieces, see [CREDITS.md](CREDITS.md)), and
> MJ Music featured inside the store.
> Download the APK for your device ABI (arm64-v8a for almost all phones)
> from [Releases](https://github.com/Mouade70/mj-store/releases).

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%207.0%2B-green.svg)](#requirements)

## The store

- **Today** — editorial hero pager, From MJ, Trending Now, then every
  division as its own section: Movies & Video, Music & Audio, Developer
  Tools, Customize Your Phone, TV Apps, Games, Anime, Privacy & Security,
  Social, Reading, Productivity, Education, Health & Fitness, Browsers,
  Media and Utilities. Sections map to real catalog categories; empty ones
  are hidden, never faked.
- **Apps / Games / TV** — division rows with real counts, category chips and
  numbered Top Charts. TV apps live on their own tab.
- **Search** — glass search field, trending searches, instant results.
- **Library** — downloads, updates with Update All, favorites, installed
  apps and MJ Store settings.
- **App pages** — artwork, stats, Preview screenshots, About, Information,
  similar apps, GET / OPEN / UPDATE with live download progress.
- **From MJ** — MJ's own apps inside the store, starting with
  [MJ Music](https://github.com/Mouade70/mj-music).

Design: light-first iOS 26 / App Store editorial language with MJ identity —
large titles that collapse on scroll, floating Liquid Glass tab bar, spring
tab/detail transitions, card press feedback, staggered list entrances.
Dark mode and RTL are supported. No purple, no emoji icons. See
[DESIGN.md](DESIGN.md) and the [Figma design file](https://www.figma.com/design/5bGPiiPDNlOYLVptpeM3Dq).

## Engine

- **Public catalog** — plain JSON with mirror fallbacks (GitHub, GitLab,
  jsDelivr, Codeberg), ETag/offline cache and an embedded snapshot.
- **Multi-source releases** — GitHub, GitLab and Codeberg, with device ABI
  detection and the right APK variant recommended.
- **Downloads & updates** — foreground download engine, persistent queue,
  batch updates, per-app ignore rules.
- **Install ladder** — system installer, Shizuku, Dhizuku, root and
  wireless ADB; local APK/XAPK/APKM/APKS files too.
- **Self-update (OTA)** — only from this repository's
  [Releases](https://github.com/Mouade70/mj-store/releases).
- **No ads, no trackers** — no ad SDK ships in MJ Store.

## Requirements

- Android 7.0 (API 24) or newer; target SDK 35.
- Architectures: `arm64-v8a`, `armeabi-v7a`, `x86_64`.
- To build: JDK 21+ and the Android SDK (compile SDK 37).

## Building

```bash
git clone https://github.com/Mouade70/mj-store.git
cd mj-store
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:assembleRelease      # release APK (minified, R8)
```

Release signing is read from a local `keystore.properties` in the project
root, which is **never committed**. Without it, release builds fall back to
the debug key — fine for local testing, never for distribution. Keep your
release keystore backed up: Android only accepts updates signed with the
same key.

## Documentation

- [DESIGN.md](DESIGN.md) — MJ design system, motion and sections.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — how the app is put together.
- [docs/TESTING.md](docs/TESTING.md) — test suites and results.
- [CHANGELOG.md](CHANGELOG.md) — MJ Store release history.

## Contributing

Issues and pull requests are welcome in this repository. By contributing you
agree that your work is licensed under GPL-3.0, the same license as the rest
of the project.

## Attribution

MJ Store's store engine (catalog, download, install, updates) is derived from
[Orion Store](https://github.com/RookieEnough/Orion-Store) by RookieEnough,
used under the **GNU General Public License v3.0**; the interface in
`mj.store.ui`, the icon and the MJ identity are original MJ work. Catalog
data comes from the public
[Orion-Data](https://github.com/RookieEnough/Orion-Data) feed — MJ Store does
not run its own catalog backend yet, and it self-updates only from this
repository. MJ Store is not affiliated with or endorsed by the upstream
project; please report MJ Store issues here, not upstream. Bundled-component
credits (Shizuku, Dhizuku and others) remain with their respective authors
under their own licenses.

## License

MJ Store is free software licensed under the **GNU General Public License
v3.0**. See [LICENSE](LICENSE). You may use, study, share and modify it; if
you distribute a modified version you must provide its source under the same
license and keep the attribution and license notices intact.
