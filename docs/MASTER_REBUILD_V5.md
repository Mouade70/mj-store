# MJ Store 5.0.0 — Master Product Rebuild

Official guidance applied: Jetpack Compose, Material 3 as foundation (not generic template), adaptive window size classes (compact <600 bottom bar, medium 600-839 rail, expanded >=840 rail + centered max-width), accessibility 48dp touch targets/semantics, adaptive icon safe zones/monochrome, architecture UDF/ViewModel, Compose performance (lazy keys, Coil downsampling/cache, off-main catalog), testing.

## Button inventory (functional)
GET/UPDATE starts real download engine; OPEN opens installed package; UPDATE ALL processes eligible updates; Favorite persists wishlist; Search searches real catalog + history/typo ranking; Share uses Android share; Refresh reloads catalog+sources; Settings opens working settings; source toggles fetch/merge/drop immediately with health status; OTA banner downloads, SHA-256 verifies, installs. No placeholder buttons known.

## Sources
10 sources in Settings: Guardian, microG, Bitwarden, Briar, NewPipe, Molly on; KDE, SimpleX, IzzyOnDroid, F-Droid main off (heavy/per-ABI). HTTPS-only resolution, dedupe by package, cache fallback, Wi-Fi gate for large indexes, health status per source. Signed F-Droid index verification still pending — source is not a safety guarantee.

## Orphan removal
Background Orbit/Shizu/Verifier runs stopped; RepoDetect, TokenVault, VirusTotal, WebMigration, dino assets, LiteRT dep deleted. Orbit/Shizu/Magisk code remains compiled but unreachable from MJ UI — documented pending, not claimed deleted.

## Checklist
[x] Audit, design tokens/measurements (DESIGN_SYSTEM_V5.md), every screen, icon reviewed (Canva preserved), responsive, light/dark/dynamic/RTL code, real catalog, buttons audited, sources wired, security HTTPS, docs.
[ ] Phone screenshots inspected on Galaxy S10e, smoothness measured, signed index verification, full orphan code deletion, UI tests on device.
Build/test results recorded in CHANGELOG after verification.
