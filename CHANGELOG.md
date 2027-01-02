## 5.3.0

- Compact editorial masthead: status-bar inset read once in the root and
  capped, Today/Detail headers no longer stack insets or reserve a phantom
  bar; warm paper canvas, red-rule section headers, accent hero band with
  index numeral, Detail hero card with stats, red selected tab/chips
- Download percent fixed at the root: segment aggregation can no longer
  double-count past the file size, unknown totals no longer report -1,
  and the GET pill no longer multiplies a 0-100 percent by 100 ("5000%").
  All percent math lives in DownloadProgress, clamped 0-100, with tests
- Scroll perf: press feedback read in the draw phase, no per-row
  animations/shimmers/shadows/animateItem, hero pager offset deferred to
  graphicsLayer, quantized masthead collapse, smaller artwork/screenshot
  decode sizes, derived pill state, stable list keys
- Catalog sources are signature-verified: every F-Droid-format repo index
  must come with a signed `entry.jar` matching the pinned repo fingerprint
  and index bytes matching the SHA-256 pin inside it, or the source fails
  closed (cached apps stay visible). No unsigned fallback
- ABI-aware build selection for per-architecture repos: KDE and SimpleX
  are now safe to enable — only builds matching your phone's architecture
  and Android version are offered, newest version first
- OTA asset matching by whole architecture token (an x86 phone is never
  offered the x86_64 APK), universal fallback, and older matching release
  wins when the newest has no build for your architecture
- Prism download contract tests (local server: resume, cancel, stall and
  failure fallback) and a reproducible `.so` build script with pinned
  source/toolchain and a hash manifest (docs/PRISM_REPRODUCIBLE_BUILD.md)

## 5.2.0

- Real Prism core: `libprism_mobile.so` (Prism's Rust download engine, MIT)
  + generated UniFFI bindings ship in the APK for arm64-v8a, armeabi-v7a and
  x86_64; eligible downloads (API 29+, plain http(s), no auth token) run on
  Prism first, everything else — and any Prism failure — falls back to the
  Kotlin engine unchanged. See docs/PRISM_BRIDGE.md
- ABI split APKs instead of one universal APK (the native core is 25-42 MB
  per ABI): download the APK for your device, arm64-v8a for almost all
  phones. OTA now picks the release asset matching the device ABI
- JNA 5.19.1 + rustls-platform-verifier 0.2.0 runtime deps for the core

## 5.1.0

- Alternatives: YouTube/Spotify/Apple Music and 26 daily apps -> open-source alternatives, MJ Music first for music; search cards + Today section
- Prism-style download engine (clean-room, Prism is desktop Rust): 8-16 parallel segments, work-stealing, persistent resume, speed
- Official icons: Coil disk cache, shimmer/initial placeholders, no blank tiles

## 5.0.0

- Master rebuild: centralized design tokens/measurements, adaptive rail/grids/centered content, 48dp accessible targets with semantics, compact hero, computed tab-bar padding
- All 10 catalog sources wired into Settings with health status; heavy/per-ABI off by default; HTTPS-only source resolution
- Orphan background engine stopped (Orbit/Shizu/Verifier), dead code/assets/LiteRT removed, notifications toggle wired
- Button inventory and honest checklist in docs/MASTER_REBUILD_V5.md

## 3.2.0

- Canva MJ icon everywhere: all densities, adaptive/round/monochrome,
  alternate theme icons, splash and TV banner (old mark removed)
- Compact Google Play / Material layout: 16dp margins, 28sp title,
  20sp sections, 16dp card radius, 56dp artwork, 164dp hero
- SF Pro-style typography: Apple SF fonts may not be redistributed in
  an Android APK, so Inter Variable (SIL OFL 1.1) is bundled and tuned
  to SF metrics (tight display tracking, SF line heights)
- Real Settings screen: theme, dynamic color, language, Wi-Fi only,
  auto-update, OTA beta channel, install method, notifications,
  catalog sources, cache size/clear, about and update check
- Better filtering: sort (popular/rated/downloads/smallest/updated/
  name), hide installed, 1K+ stars, under 50 MB — in Apps and Search
- New catalog sources (F-Droid index-v2, merged + de-duplicated by
  package): Guardian Project and microG on by default, IzzyOnDroid
  (1,406 apps) opt-in in Settings
- Wishlist naming for saved apps

## 3.1.0

- Tab bar no longer shows content through it: near-opaque glass (95%),
  canvas scrim behind the bar, 140dp bottom content padding on every
  screen (detail included), tab bar measured 64dp high / 32dp radius /
  16dp margin with equal-width tabs
- Hero cards: artwork-only image, kicker/title/description below the
  image — the MJ Music player screenshot text no longer collides with
  FROM MJ / the title
- One measured spacing scale (390x844 reference): 20dp margins, 34sp
  title, 22sp sections, 22dp card radius, 58dp/14dp artwork, 32dp GET
- Light editorial stays the default; dark theme polished (layered
  blue-black surfaces, brighter secondary text, opaque glass)
- New Canva MJ icon (1024px) on all densities, adaptive
  foreground/background/monochrome, splash and repo assets
- Ready-made licensed pieces instead of hand-drawn: Material Symbols
  icons (Google, Apache-2.0) replace hand-drawn vectors, Airbnb Lottie
  (Apache-2.0) plays the MJ logo animation instead of Canvas strokes;
  Coil artwork crossfades. See CREDITS.md

## 2.2.0 — Real OTA

- Real self-update (OTA) from GitHub Releases of Mouade70/mj-store: auto-check on launch, manual check in Library, update banner with progress.
- Download verifies SHA-256 against the GitHub asset digest, plus package name and versionCode of the archive, before the system installer opens.
- Install-permission, download, verification and install errors are shown with retry; nothing silently opens the browser anymore.

- Organized divisions: Movies & Video, Music & Audio, Developer Tools,
  Customize Your Phone, TV (own tab), Games, Anime, Privacy, Social,
  Reading, Productivity, Education, Health, Browsers, Media, Utilities —
  mapped to real catalog categories with counts, empty sections hidden
- Smooth spring motion: directional tab transitions, detail scale/slide,
  hero pager with dots, card press feedback, staggered list entrances,
  collapsing large titles, GET progress morph
- Glass tab bar no longer overlaps content; duplicate category line,
  truncated date and cropped hero screenshots fixed
- New geometric icon inspired by App Store geometry (MJ bag + A/MJ
  monogram, blue gradient, red handle), all densities/splash/assets
- README/docs reorganized around MJ identity

## 2.1.0


## 2.0.0
- UI rebuilt from zero in `mj.store.ui`: Today editorial, Apps, Games, Search, Library, app detail
- All Orion UI screens deleted (28 files), plus CacheCleaner overlay and Orion AI; only catalog/download/install/update engine kept
- iOS 26 App Store pattern: floating Liquid Glass tab bar, large titles, hero cards, numbered charts, GET pills
- MJ Music featured inside MJ Store with real icon/screenshots; GET downloads its GitHub Release APK
- New MJ installer sheet; OTA only from Mouade70/mj-store

## 1.1.0
- iOS 26 / App Store-inspired redesign: Today/Library/About, glass search, large titles
- Catalog loading robustness, honest error/retry
- Removed legacy Orion navigation/links; OTA via Mouade70/mj-store
- New geometric MJ icon

# Changelog

All notable changes to **MJ Store** are documented here.

MJ Store is a fork of [Orion Store](https://github.com/RookieEnough/Orion-Store)
by RookieEnough (GPL-3.0). This changelog covers MJ Store's own releases only;
for everything before the fork, see Orion Store's release history. The format
is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and MJ
Store uses its own version numbers starting at 1.0.0.

## [Unreleased]

### Added

- Fork documentation: rewritten README with upstream attribution,
  `docs/ARCHITECTURE.md`, `docs/MIGRATION.md`, `docs/TESTING.md` and this
  changelog.

<!-- Maintainer: move items from Unreleased into the 1.0.0 section when the
     release is actually published, and set its date. Do not date a release
     that has not shipped. -->

## [1.0.0] — unreleased

First MJ Store release: a rebranded fork of Orion Store 3.5.9. No new store
features are claimed for this release; it exists to establish MJ Store's own
identity, signing key and release line on top of upstream's work.

### Changed

- Rebranded Orion Store → **MJ Store**: app name and user-visible strings.
- New application ID: `app.mjstore.android` (upstream: `com.orion.store`).
  MJ Store installs side by side with Orion Store and does not update it;
  see [docs/MIGRATION.md](docs/MIGRATION.md).
- Version reset to 1.0.0 (versionCode 1) for MJ Store's own release line.
- Self-update and release checks point at the MJ Store repository
  (`github.com/Mouade70/mj-store`, planned) instead of upstream's.
- Support contact updated to the MJ Store maintainer.
- Gradle root project renamed to `MJ-Store`.

### Added

- `mjstore://` deep-link scheme. The upstream `orionstore://` scheme and
  `obtainium://` import links continue to work.

### Kept from upstream (unchanged)

- The full Orion Store feature set: public Orion-Data catalog with mirrors,
  GitHub/GitLab/Codeberg release resolution, Orbit, update center, native /
  Shizuku / Dhizuku / root / wireless-ADB installers, local APK & bundle
  installs, Sentinel + VirusTotal checks, Guardian tools, Shizuku apps and
  Magisk modules sections, AI assistant, Material 3 Expressive theming.
- Catalog data source: [Orion-Data](https://github.com/RookieEnough/Orion-Data),
  maintained by the Orion Store project.
- Internal package name (`com.orion.store`) and class names, deliberately, to
  keep upstream merges mechanical and authorship clear.
- GPL-3.0 license and all upstream copyright/credit notices.

### Known limitations

- No data migration from Orion Store: settings, favorites, Orbit follows and
  profile/XP start fresh, because Android app data is per application ID.
- Self-update only works once the first release is published in the MJ Store
  repository.
- Catalog content is controlled upstream (Orion-Data); listings can change
  or disappear independently of MJ Store releases.

## 3.0.0
- MJ Design System: Liquid Glass chrome, dynamic theming, onboarding sheet,
  animated MJ logo loading/empty states, new geometric MJ icon + animated splash.
- Performance: Coil downsampled optimized images, ProfileInstaller.

## 4.0.0
- Complete product redesign & engineering overhaul: audit, design system, every screen, discovery (search history, typo-tolerant search, recently viewed), source trust info, expanded modular sources, security/perf/QA pass.
