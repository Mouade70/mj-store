# MJ Store — v4 overhaul audit

Audit date: 2027-01-01. Baseline: `HEAD` = `0dc5324` (MJ Store 3.2.0,
`app/build.gradle.kts`: versionName 3.2.0 / versionCode 8, applicationId
`app.mjstore.android`, minSdk 24, targetSdk 35, compileSdk 37).

> **Working-tree warning.** While this audit ran, uncommitted v4 work was
> landing in the same tree (modified `app/build.gradle.kts`,
> `mj/store/ui/MjDetail.kt`, `mj/store/ui/MjScreens.kt`; new
> `mj/store/ui/MjDiscovery.kt`, `mj/store/data/MjExtraSources.kt`,
> `mj/store/data/MjForgeReleases.kt`,
> `app/src/test/java/mj/store/data/MjExtraSourcesTest.kt`). Everything below
> describes the committed 3.2.0 baseline, not that WIP. Line numbers are
> HEAD line numbers unless a file was untouched, in which case they match
> the tree. No code was changed by this audit; this file is its only output.
> Nothing was built or run on a device for this audit — it is a static
> source/docs audit, so runtime claims are marked as code-reading, not
> measurements.

## Verdict in one paragraph

MJ Store 3.2.0 is a small, original MJ interface (14 files, 3,070 lines in
`mj.store.*`) bolted onto a much larger inherited Orion engine (34 files,
17,833 lines in `com.orion.store.*`, of which one file —
`ui/MainViewModel.kt`, 4,190 lines — is the whole orchestration layer).
The MJ UI only touches 28 distinct `vm.*` members; the engine still carries
whole subsystems the UI deleted in v2.0.0 (Orbit, Magisk, Shizuku-apps,
VirusTotal, Sentinel/Sweep, Verifier popups, AI settings, leaderboard/XP,
Wrapped, dino game assets, 3,235 strings × 14 locales) and still *runs*
parts of them in the background on every launch. That — not the screens —
is the v4 problem: decide per subsystem "surface it properly or delete it",
shrink `MainViewModel` to the contract the MJ UI actually uses, fix the
dead Settings toggle and the unsigned-source trust model, and rewrite the
docs that still describe the deleted Orion UI. The catalog/download/install
core itself is genuinely strong (mirrors, ETag cache, resumable split
downloads, install ladder, verified OTA) and should be kept.

## Inventory (HEAD)

| Area | Files | Lines | Notes |
|---|---|---|---|
| `mj.store.ui` | 12 | 2,620 | All screens + theme + design system |
| `mj.store.data` + `mj.store.ota` | 2 | 450 | F-Droid sources, OTA parsing |
| `com.orion.store` (root) | 4 | 792 | `OrionActivity` 147, `OrionApp` 53, `AutoUpdate` 342, `Lang` 91 |
| `com.orion.store.data` | 13 | ~8,100 | `Logic.kt` 2,697, `Orbit.kt` 2,210, `CatalogProcessor.kt` 927, `ShizuRepo.kt` 741, `Stores.kt` 657, `Repository.kt` 600, `MagiskRepo.kt` 575 |
| `com.orion.store.platform` | 16 | ~4,750 | `AppTracker.kt` 753, `Sweep.kt` 471, `DownloadService.kt` 455, `WirelessAdb.kt` 415 |
| `com.orion.store.ui` | 1 | 4,190 | `MainViewModel.kt` only — every Orion screen was deleted, the state holder was not |
| Tests (`app/src/test`) | 16 | — | 229 `@Test` at HEAD; only 2 files / 10 tests are MJ's (`MjSourcesTest` 5, `MjOtaTest` 5) |
| Strings | 14 locales | 3,235 keys (en) | MJ UI uses **zero** `stringResource`/`R.string` — see §7 |
| Release APK in tree | — | 8.6 MB | `mj-store-3.2.0.apk` (untracked, `*.apk` is gitignored; 8 stale APKs 1.0.0–3.2.0 sit in the repo root, ~71 MB) |

Dependencies (`app/build.gradle.kts`): Compose BOM 2026.09.00, material3
1.5.0-beta01 (+ adaptive-navigation-suite, unused — no reference in
`app/src/main/java`), Coil 3.6.3, OkHttp 5.5.0 + DoH, Lottie 6.7.1,
Shizuku 13.1.5, Dhizuku-API 2.6.0, libadb-android 3.1.1 (JitPack),
BouncyCastle 1.81, Conscrypt 2.7.0, LiteRT-LM 0.18.1 (AI UI deleted; its
`.so` is excluded from the APK in `packaging.jniLibs.excludes`, so it is
dead weight in the build graph and ProGuard rules, not in the APK),
fragment 1.8.9. R8 minify + resource shrink on release; debug-key fallback
when `keystore.properties` is absent.

## 1. Architecture

- **Entry:** `OrionApp` (`OrionApp.kt:16-28`) inits `Store`, `Downloads`,
  `OrionSounds`, `Net`, TV/low-end flags. `OrionActivity.kt:74` does
  `setContent { MjRoot(vm) }`; deep links/share/SHOW_APP_INFO are forwarded
  to the VM (`OrionActivity.kt:142-145`). Second exported activity:
  `MjInstallActivity` (installer sheet).
- **Navigation is hand-rolled state, no nav library:** `MjRoot`
  (`MjStoreUi.kt:125-208`) holds `tab` and `detail` in `remember`, switches
  with `AnimatedContent` (tabs :162-177, detail :142-199). Consequences:
  tab/detail state is lost on process death and on configuration change
  that recreates the activity; there is no back stack beyond
  detail→tabs (`BackHandler` :140); Settings is a boolean inside
  `LibraryScreen` (`MjScreens.kt:502-503`), so Back from Settings exits
  the tab instead of returning to Library (no `BackHandler` there).
  Deep-link selection crosses layers awkwardly: VM sets `selectedApp`,
  `MjRoot` mirrors it into local `detail` via `LaunchedEffect`
  (`MjStoreUi.kt:137-139`) — two sources of truth for "which app is open".
- **The god object:** `MainViewModel` (4,190 lines, ~168 functions, ~910
  member declarations by grep) owns catalog load, downloads, installs,
  updates, OTA, forced-update gate, Orbit, Magisk, Shizuku-apps, Verifier,
  popups/overlays, toasts, haptics, sounds, submissions, leaderboard,
  Wrapped, backup/restore. The MJ UI references only 28 distinct members
  (`d`, `s`, `set`, `download`, `cancelDownload`, `libraryUpdates`,
  `dlProgress`, `installedPackagesMap`, `selectedApp`, `loadApps`,
  `updateAllNow`, `uninstall`, `toggleFavorite`, `toast`, `snackbar`,
  `settings`, `loading`, `catalogError`, `onLocaleChanged`, OTA fields…).
  Everything else is reachable only from inside the VM, from
  `AutoUpdate`, or not at all.
- **State/persistence:** two `Persisted<T>` JSON blobs via `AtomicFile`
  (`Stores.kt:637-657`, debounced 250 ms whole-file rewrite, identical-text
  skip) — `settings.json` + `data.json` in `filesDir`
  (`MainViewModel.kt:104-118`). `Settings` is one ~230-field data class
  (`Stores.kt:106-343`) mixing live MJ fields (`mjSources`, `mjNotifications`
  at the end, :337-341) with fields for deleted UI (dock layout, AI
  provider/keys, sound-per-event toggles, XP/badges/Wrapped, leaderboard,
  submission counters). Every settings change re-serializes the whole blob
  including tokens (see §5). No schema version/migration mechanism beyond
  kotlinx defaults; a corrupt file silently resets to defaults
  (`Stores.kt:639` `runCatching … getOrDefault(default)`).
- **Threading:** generally sane — catalog processing, downloads, installs
  on IO/Default; startup work staggered with delays
  (`MainViewModel.kt:653-662`). But the VM init launches ~15 collectors and
  background jobs (Orbit refresh at 3.8 s, Orbit backfill 4.5 s, Shizuku
  catalog 4.2 s, OTA check 1.5 s, popups, verifier…) for subsystems with
  no UI — see §3.
- **Package split is honest but leaky:** MJ code imports
  `com.orion.store.data.*` models directly (`AppItem` everywhere) and
  `MainViewModel` imports `mj.store.ota`/`mj.store.ui.MjInstallActivity`
  back — circular package dependency, so the engine cannot be extracted
  or tested without the UI package. `MjExtraApps` (UI package) is a
  data-layer singleton with its own `CoroutineScope` and disk cache
  (`MjExtraApps.kt:24-59`), bypassing `Repository`.

## 2. Screens (what exists, what's missing)

Six tabs (`MjStoreUi.kt:99-106`): Today, Apps, Games, TV, Search, Library.
Plus detail, Settings (inside Library), onboarding sheet, OTA banner,
installer activity. That is the entire surface.

| Screen | Evidence | State / gaps |
|---|---|---|
| Today | `MjScreens.kt:68-146` | Hero pager (MJ Music + top-6 by stars/downloads), From MJ, Trending (top-10 downloads), 16 division sections × 12, Fresh Finds. "Fresh" = `apps.takeLast(30).reversed()` (:77) — catalog order, not a date; label says "Recently added", which the code cannot know. Section subtitle prints `${sectionApps.size}+ apps` where size is capped at 12 (:114) — counts read "12+ apps" for a 763-app division. |
| Apps / Games / TV | `MjScreens.kt:265-366` | One `BrowseScreen`; division rows + chips + filter bar; list hard-capped `shown.take(100)` (:349) with no "show more"/paging — a 763-app division silently truncates. Games reuses Apps with `gamesOnly`. TV is a section filter, not a TV (leanback/D-pad) UI, despite the manifest leanback entry (`AndroidManifest.xml:34,195`). |
| Search | `MjScreens.kt:419-499` (HEAD) | Substring match over name/category/author/tags/description, cap 60; "Trending Searches" = top-8 by stars (not searches). No history/recent at HEAD (the uncommitted `MjDiscovery.kt` adds it — WIP, not audited). Search runs on the composition thread via `remember` over ~2,500 apps per keystroke. |
| Library | `MjScreens.kt:501-614` | Downloading / Updates (+Update All) / Wishlist / Installed / MJ Store card. Installed = only apps in `installedVersions` (installed *via* MJ Store), not all installed catalog apps; no per-app ignore, no download queue management, no Orbit/followed apps, no history. |
| Detail | `MjDetail.kt:49-251` | Artwork, GET/OPEN/UPDATE, stats, Preview screenshots, About, Information, share, favorite, uninstall, similar (same category). **Missing vs engine capability:** version picker / variant picker (engine resolves `availableVersions`, UI always takes default), release notes (engine fetches them, `Repository.kt:557`), source/host label beyond repo link, signer/permissions/size-of-download info, VirusTotal/Sentinel status, "ignore update", report/submit. |
| Settings | `MjSettings.kt:54-200` | Theme, dynamic color, language (System/EN/AR/FR only), Wi-Fi only, auto-update, beta channel, install method, notifications, catalog sources, clear cache, about/OTA. **Notifications toggle is dead** (§5/§7). Install-method choice only writes settings (:122-134) — no Shizuku permission request, Dhizuku setup, root check, or ADB pairing flow is reachable from MJ UI, so picking anything but System leads to a first-install failure path in the engine. No token fields, no backup/restore, no icon picker (6 alternate-icon aliases exist in the manifest :198-269 with no UI to enable them), no storage/download-location, no per-source status/error. |
| Onboarding | `MjDesignSystem.kt:183-205`, gated by `onboarded_v3` pref (`MjStoreUi.kt:131-133`) | One sheet; re-shows whenever the pref key version bumps. |
| Installer sheet | `MjInstallActivity.kt:58-220` | Reads APK/XAPK/APKM/APKS/ZIP, shows label/package/version/icon, Install/Cancel. Hardcodes `"system"` installer (:143) ignoring the Settings install method; shows no signer, permissions, or "updates existing app / different signer" warning; unbounded copy of the incoming file (:131) and unbounded bundle extraction (§5). |
| OTA banner | `MjStoreUi.kt:219-273` | Real: progress, error, retry, dismiss. |

Cross-cutting UI gaps: no pull-to-refresh on any tab (refresh only via
Library/Settings rows); no empty/error differentiation per section
(`CatalogState` :482-522 collapses to loading / "No apps loaded" + retry);
hardcoded English everywhere (§7); accessibility is thin — clickable
`Box`es via `pressScale` (`MjStoreUi.kt:113-122`) carry no `Role`/semantics,
most `Icon`s pass `null` contentDescription, GET pill state (%/UPDATE/OPEN)
is text-only. 368 hardcoded `.dp`/`.sp` literals in `mj.store.ui` vs the
`Mj` token object (`MjTheme.kt:39-54`) — tokens exist but are not the
single source. `Mj.BottomPadding = 112.dp` (`MjTheme.kt:53`) while
`MjStoreUi.kt:109` comments 140dp and DESIGN.md/CHANGELOG claim 140dp.

## 3. Engine: reachable vs orphaned

Kept core that the MJ UI actually exercises: catalog fetch/parse/cache
(`Repository.kt`, `CatalogProcessor.kt`), release resolution, download
engine (`DownloadService.kt`: Range resume, 4-part split, retries,
`.tmp`+rename, foreground service), install ladder (`AppTracker.kt`:
system/Shizuku/Dhizuku/root/wireless-ADB, `SessionInstall.kt`,
`Bundles.kt`), update detection + `AutoUpdate` job, OTA (`MjOta.kt` +
VM :1614-1720), favorites/wishlist, uninstall.

Orphaned — compiled, some still running, no MJ UI can reach them:

| Subsystem | Size | Still runs? | Evidence |
|---|---|---|---|
| Orbit (follow any repo/page; 23 source types incl. APKMirror/APKPure/Uptodown/Telegram/Discord scrapers) | `Orbit.kt` 2,210 + VM ~150 refs | **Yes** — refresh 3.8 s after launch, package backfill 4.5 s, upstream cache init (`MainViewModel.kt:653-655`); deep links `obtainium://` set `tab = Tab.ORBIT` (:3112) — a tab the MJ UI does not have, so the import lands nowhere visible | `Orbit.kt:80-85` source enum |
| Shizuku-apps catalog (Relay) | `ShizuRepo.kt` 741 | **Yes** — `ensureShizuLoaded` at 4.2 s (:660) | |
| Magisk modules | `MagiskRepo.kt` 575 | On demand only (no caller in MJ UI); includes `su -c` flashing (:488,556,569) | |
| Verifier (developer-verification shield) | `Verifier.kt` 216 + VM popup flow :807-1010 | **Yes** — `popups()` checks state every launch (:881-910) and queues overlays into `overlays` list that MJ UI never renders (`grep overlays mj/` = 0) | Overlay enum :92 (13 overlays, none rendered) |
| Sentinel/Sweep cache cleaner | `Sweep.kt` 471, `CacheJanitor.kt` 79 | Janitor on startup; Sweep UI deleted | `cache_cleaner_service.xml` accessibility service still declared in res |
| VirusTotal | `VirusTotal.kt` 147 | No MJ caller | |
| ApkInsights / OrbitApkProbe | 233 + 211 | Probe used by VM internally; Insights has no caller outside itself | |
| TokenVault (encrypted token backup) | 183 | No caller outside itself (backup UI deleted) | |
| Sounds | `Sounds.kt` 231 + ~20 sound settings fields | Init in `OrionApp.kt:22`; MJ UI triggers none directly (VM haptics may) | |
| WebMigration (Capacitor data import) | 30 | Called from VM startup; WebView + JS interface (`WebMigration.kt:20-21`) for a migration that, for MJ Store's new applicationId, can essentially never have data | |
| Dino game | `assets/dino/*` | No UI | Ships in APK assets |
| AI (LiteRT-LM dep, ai* settings, strings) | dep + fields | No UI; `.so` excluded from APK | `app/build.gradle.kts` packaging excludes |
| XP/leaderboard/Wrapped/badges/submissions | `Logic.kt` parts, `Stores.kt` fields, `WrappedTest` | Counters still update in VM | |
| `RepoDetect.kt` | 379 | No references at all outside itself (grep = 0 files) | Pure dead code |
| `OrionDataPlane.kt` | 35 | Referenced by catalog path | Keep-or-fold decision |

This is the single biggest v4 lever: deleting or surfacing these decides
APK size, startup network/CPU, permission justification, string count,
and how much of `MainViewModel`/`Logic.kt`/`Stores.kt` can go with them.
Note the background Orbit/Shizu refreshes also spend user data/battery
and hit third-party hosts for features the user cannot see — that should
stop in v4 regardless of the keep/delete decision.

## 4. Sources

| Source | Default | How | Trust/integrity |
|---|---|---|---|
| Orion-Data catalog (`config.json`, `apps.json`, `stars.json`, per-repo buckets, optional `mirror.json`) | On, only catalog | 4 mirror hosts per file (GitHub raw → GitLab → jsDelivr → Codeberg), each file walks its own list; then main-branch catalog; then embedded snapshot (18 apps, `assets/local_apps.json`) — `Models.kt:158-198`, `Repository.kt:319-490` | HTTPS only; config store-identity fields stripped (`CatalogProcessor.kt:895-915`); **no signature/hash on catalog or APKs** — trust = host + TLS. `mirror.json` 404s upstream (documented in code :409) and is tolerated. |
| Release binaries | Per app | GitHub/GitLab/Codeberg (+ Forgejo instances) release assets resolved by engine; ABI/variant selection in `CatalogProcessor`/`Logic` | No checksum verification before install (only OTA verifies SHA-256). Package/signer mismatch is detected pre-install for updates (`MainViewModel.kt:2344-2370` region) and Android enforces signer continuity, but a first install trusts the catalog entry completely. |
| Guardian Project + microG (F-Droid `index-v2.json`) | **On by default** (`Stores.kt:340`) | `MjSources.kt:54-60`, fetched with raw `HttpURLConnection` bypassing OkHttp/DoH/cache (:330-362), merged/deduped by package, disk-cached by `MjExtraApps` | **Unsigned index** — F-Droid's signed index (`index-v1.jar` signature) is not checked; `resolve()` even passes through absolute `http://` URLs (:262-264). A compromised/MITM'd index can inject arbitrary APK URLs. Same trust class as Orion-Data, but these are on by default and presented as "privacy" sources. |
| IzzyOnDroid | Opt-in | Same path; ~15 MB index, 96 MB cap (:328), whole body held as one String + JSON tree (:346-358) | Same as above; counts in Settings ("1,406 apps", `MjSettings.kt:152`) are hardcoded marketing numbers, as are Guardian "15 apps"/microG "3 apps". |
| MJ Music (From MJ) | Featured | Hardcoded `AppItem`, pinned v5.8.1 APK URL + size (`MjFeatured.kt:70-98`) | Goes stale silently — no update check against mj-music releases; version/size/screenshots are literals. |
| Orbit/Shizu/Magisk feeds | Background | See §3 | Scrapers for APKMirror/APKPure/etc. ship and (Orbit/Shizu) run with no UI. |
| Developer config URL | Off (no UI to enable) | `Repository.kt:324-333` — user-typed config can describe a whole alternate store, with store fields trusted | Unreachable from MJ UI; still a code path a deep link/settings restore could arm. Decide explicitly. |
| OTA | On | GitHub Releases of `Mouade70/mj-store` only, asset URL prefix pinned (`MjOta.kt:23-25,63`), SHA-256 vs GitHub digest when present, package + versionCode check before install (`MainViewModel.kt:1670-1700`) | Strongest path in the app. Weakness: if GitHub returns no digest, SHA check is skipped (`rel.sha256 != null` gate) — size+package+versionCode only. |

Also: catalog identity is entirely upstream-controlled (README admits
this). There is no MJ-owned catalog, signing key for catalog data, or
fallback if Orion-Data changes format. For v4 that is a product decision
to make consciously, not discover later.

## 5. Security

Good, keep: cleartext disabled (`network_security_config.xml`
`cleartextTrafficPermitted=false`), `allowBackup=false`
(`AndroidManifest.xml:38`), ad-ID permissions explicitly removed
(:5-7), FileProvider scoped to downloads/cache (`file_paths.xml`),
download/install receivers not exported (:271-274), OTA pinning +
verification (§4), zip entry names reduced to leaf names before
extraction (`Bundles.kt:81-86` — no zip-slip), config sanitization
(`CatalogProcessor.kt:906-915`), no custom TrustManager/HostnameVerifier
anywhere, tokens only sent to their own hosts
(`Repository.kt:513,573`).

Findings, roughly by severity:

1. **Broad permissions vs reachable features** (`AndroidManifest.xml:10-31`):
   `QUERY_ALL_PACKAGES`, `PACKAGE_USAGE_STATS`, `MANAGE_EXTERNAL_STORAGE`
   (all-files, justified by the deleted Sentinel scanner), `WRITE_SECURE_SETTINGS`,
   `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, `REQUEST_INSTALL/DELETE_PACKAGES`,
   legacy storage. Several exist for orphaned subsystems (§3). This is
   Play-Protect/scanner bait and a real attack surface; v4 should
   re-justify each against a reachable feature or drop it.
2. **Unsigned catalogs/APKs** (§4): no hash/signature verification for
   catalog apps or F-Droid-source apps before install. Mitigations today
   are TLS + Android signer-continuity on updates only.
3. **Tokens/AI keys in plaintext**: `githubToken/gitlabToken/codebergToken/
   repoTokens/aiKeys` are plain fields in `settings.json`
   (`Stores.kt:212-217,309`, persisted by `Persisted`). `allowBackup=false`
   and app-private storage limit exposure, and `TokenVault` (AES-GCM,
   `TokenVault.kt:73-106`) exists — but only for backup export, which has
   no UI. No MJ UI can even enter a token, so at HEAD these are
   write-never/read-maybe fields; if v4 surfaces tokens, encrypt at rest
   (Keystore) first.
4. **Privileged install paths**: root via `su -c` string commands
   (`AppTracker.kt:307,341`, `MagiskRepo.kt:488+`), Shizuku/Dhizuku,
   wireless ADB self-granting `WRITE_SECURE_SETTINGS`
   (`WirelessAdb.kt:197`). Powerful and mostly inherited; the risk is
   command construction with catalog-controlled strings (package names,
   file names) — v4 needs a quoting audit of every `sh(...)`/`exec(...)`
   call site, especially where names come from remote JSON.
5. **Extra TLS roots**: `res/raw/orion_extra_roots.pem` adds 17 roots
   (ISRG, GTS, Sectigo…) to the trust anchors for *all* hosts
   (`network_security_config.xml`). Reasonable for old devices, but it is
   an inherited, undocumented trust expansion — document or scope it.
6. **Exported surface**: `OrionActivity` browsable `mjstore://`,
   `orionstore://`, `obtainium://` (5 hosts), SEND text, SHOW_APP_INFO
   (`AndroidManifest.xml:55-83`); `MjInstallActivity` exported for
   APK/bundle VIEW/SEND with `*/*` + path patterns (:96-181). Deep-link
   handling itself is conservative (`MainViewModel.kt:3106-3122`: app id
   lookup only; obtainium import parses into Orbit — invisible, §3).
   Installer sheet copies an unbounded incoming file and extracts bundles
   with no size/entry-count cap (`MjInstallActivity.kt:131`,
   `Bundles.kt:100-127`) — zip-bomb/disk-fill from any app that can send
   it a file; user still has to tap Install, so impact is storage DoS.
7. **Dead toggle**: `mjNotifications` is written by Settings
   (`MjSettings.kt:139-141`) and read *nowhere* else in the codebase —
   download/update notifications ignore it. A settings switch that does
   nothing is a trust bug, not just a bug.
8. **Repo hygiene**: `keystore.properties` + `local.properties` exist in
   the working tree (gitignored, not tracked — verified `git ls-files`);
   signing passwords fall back to that file (`app/build.gradle.kts`
   signingConfigs). `contact.jpg` (225 KB) is tracked at repo root with
   no reference found. CI release workflow decodes the keystore from
   secrets and writes passwords into `keystore.properties` on the runner
   (`.github/workflows/build-release.yml`) — normal, but the same file
   pattern locally means one `git add -f` away from a leak; consider
   env-only signing.

## 6. Performance

Good, keep: Coil with downsampled optimized URLs matching catalog
warm-up (`MjStoreUi.kt:331-340`), memory-cache sizing by perf tier +
RGB565 in lite (`OrionApp.kt:31-52`), ETag/304 catalog revalidation +
24 MB HTTP cache (`Repository.kt:84-88`), streaming mirror decode
(:365-380), staggered startup (§1), R8 + resource shrink, press-scale on
`graphicsLayer` only.

Costs / risks for v4:

- **Startup fan-out**: catalog load + Orbit cache/refresh/backfill +
  Shizuku catalog + OTA check + popups/verifier + extra-sources fetch
  (Guardian+microG indexes on every cold start when enabled,
  `MjStoreUi.kt:135` → `MjExtraApps.refresh`, network fetch even when
  disk cache was just loaded — cache is a paint-first measure, not a
  freshness gate; no TTL/ETag). On mobile data this is real bytes for
  invisible features.
- **Whole-catalog recomputation on the UI path**: Today sorts/filters
  ~2,500 apps into 16 sections (`MjScreens.kt:71-81`), Browse/Search
  filter+sort per keystroke/filter change, all in `remember` on the main
  thread. Fine at 2.5k, fragile if IzzyOnDroid (+1.4k) is on. Move to a
  derived state/flow computed off-main, or precompute section indexes
  once per catalog load.
- **IzzyOnDroid index**: 15 MB body → one String → full JSON tree →
  1,400 `AppItem`s, then re-serialized whole to `mj-extra-apps.json`
  (`MjExtraApps.kt:52`) and re-parsed next launch. No streaming, no
  conditional request. Cap is 96 MB (`MjSources.kt:328`) — a hostile or
  broken index can OOM a low-RAM phone (the app explicitly targets
  low-end, `OrionApp.kt:27`).
- **Persistence churn**: any settings/data change rewrites the whole
  JSON blob (debounced, identical-skip helps). `data.json` carries
  Orbit entries, download history, Wrapped stats — grows unboundedly
  with orphaned features.
- **Baseline profile is a stub**: `app/src/main/baseline-prof.txt` is
  55 bytes / 2 wildcard lines, while DESIGN.md claims "ProfileInstaller
  baseline profile" as a perf feature. Either generate a real profile
  or stop claiming it. (ProfileInstaller dep itself is present.)
- **Dead weight**: 4 unused `gsf_*.ttf` fonts (~510 KB in res, no
  `R.font.gsf_*` reference; Inter variable 857 KB is the real font),
  dino assets, `assets/` 5.7 MB of upstream artwork incl. Orion
  screenshots (`assets/screenshots/*`, `orion-logo.svg`, feature SVGs)
  tracked in git, 3,235×14 strings for deleted UI (resource shrink
  helps the APK, not build time or translator confusion),
  adaptive-navigation-suite + LiteRT-LM in the dependency graph.
- **APK**: 8.6 MB at 3.2.0 (up from 7.7 MB at 2.0.0) — growth is
  Lottie + Inter + sources; deleting §3 subsystems is the only lever
  that moves it down materially. `useLegacyPackaging=true` trades
  install-time extraction for download size (documented in build file).

## 7. Docs vs reality

| Doc claim | Reality at HEAD |
|---|---|
| README status: "MJ Store 3.1.0" (`README.md:12`) | 3.2.0 shipped; README never updated for 3.2 (sources/filters/settings absent from README feature list). |
| README: "Library — downloads, updates…, favorites, installed apps and MJ Store settings" | True. But "Search — trending searches" = top-starred apps; "App pages — … similar apps" true, no release notes/version choice (not claimed, fine). |
| `docs/ARCHITECTURE.md` (179 lines) | **Describes the deleted Orion UI**: `ui/Root.kt` runtime flow (:64-77), StoreScreen/Detail/MyApps/OrbitScreen/MagiskScreen/AiChat/Gate/Sheets/Xtra/PaletteMaker (:138-157), `CacheCleaner.kt`/`OrionAi.kt`/`LocalLlm.kt` (:130-131) — none exist. Version pinned at 2.1.0 (:17). "Ads (inherited) Unity Ads" (:40) — no ad SDK in dependencies; manifest actively removes ad permissions. `TokenVault` = "Storage for user-supplied API tokens" (:93) — it's backup encryption, unused. No mention of `mj.store.*`, MjSources, or MjOta. This file misleads any new contributor; rewrite or delete in v4. |
| Root `ARCHITECTURE.md` (79 lines) | Upstream "Orion-RE architecture": Capacitor port, Unity Ads, `Sym.*` icons, feature map to deleted files. Pure archaeology; contradicts `docs/ARCHITECTURE.md`. One of the two must go. |
| `DESIGN.md` | A versioned diary (v2.0→v3.1) rather than current spec: tokens quoted (20dp margin/34sp/22sp/140dp bottom) don't match `MjTheme.kt:43-53` (16/28/20/112). v3.0 section says Lottie runtime *not* added and icons are original vectors — reversed in v3.1 section below it. Icon section v2.1 (blue bag) superseded by Canva mark; DESIGN itself warns not to rerun the old generator. Needs a "current" head section; history can move to CHANGELOG. |
| `CHANGELOG.md` | Order is scrambled: 3.2.0, 3.1.0, 2.2.0 (with 2.1.0 content appended under it), empty `## 2.1.0`, 2.0.0, 1.1.0, then the Keep-a-Changelog header + Unreleased + "[1.0.0] — unreleased" + 3.0.0 at the bottom. 1.0.0 is described as unreleased/planned repo — long since shipped. |
| `docs/TESTING.md` | Still "MJ Store 1.0.0 verification in progress"; results table is 1.0.0-era with TODO rows for device install/catalog/search/download/OTA that have presumably happened since (or not — either way it's stale). Test-suite table lists classes that don't exist (`AiProviderTest`, `DetailDownloadTest`, `MicroGTest`, `RecentFixesVerificationTest`, `Batch285Test`, `RelayClickTest`) and omits `MjSourcesTest`/`MjOtaTest`. |
| `docs/MIGRATION.md` | Fork record; largely historical. Check "upstream sync policy" against reality: with UI deleted and VM diverged, mechanical upstream merges are no longer realistic — say so. |
| `CREDITS.md` | Current for 3.2 (Material Symbols, Lottie, Coil, Inter, sources). "Not used: Hugeicons" is fine. Missing: Shizuku/Dhizuku/libadb/BouncyCastle/Conscrypt credits (README mentions bundled-component credits generically). |
| Screenshots | README has none. `assets/screenshots/*` are Orion UI; `docs/screenshots/*` are icon previews + one MJ Music shot. No current MJ Store screenshots in repo — for a store app whose README is the storefront, that's a v4 deliverable. |
| i18n story | Settings offers EN/AR/FR; `locales_config.xml` declares 13 locales; 14 string files × ~3,230 keys exist for the deleted UI; MJ UI strings are hardcoded English (0 `stringResource` in `mj/`), so switching to Arabic translates engine toasts/errors but not a single MJ screen — while DESIGN.md claims "RTL/Arabic via Compose layout direction". RTL layout ≠ Arabic UI. Decide: localize MJ UI (small string set) and delete orphan strings, or drop the language picker to what works. |

## 8. Unfinished / dead / inconsistent (checklist)

- [ ] `mjNotifications` toggle does nothing (§5.7).
- [ ] Install-method picker has no setup flows (Shizuku/Dhizuku/root/ADB pairing unreachable); installer sheet ignores the setting entirely.
- [ ] Alternate launcher icons (6 aliases) have no picker UI.
- [ ] `obtainium://` import + shared-repo links route to a non-existent Orbit tab; `mjstore://settings/...` opens an overlay that never renders (`MainViewModel.kt:3118,3186`).
- [ ] Overlay/popup system (13 overlays, verifier prompt, notice, tutorial, Wrapped) queues UI that is never displayed; `popups()` still runs.
- [ ] Detail: no version/variant picker, no release notes, no ignore-update — engine supports all three.
- [ ] Browse truncates at 100, Search at 60, Today sections at 12 with misleading counts; no paging/show-all.
- [ ] "Fresh Finds" and "Trending Searches" labels overclaim what the data is.
- [ ] MJ Music featured entry pinned to v5.8.1 literals; no freshness check.
- [ ] Settings source counts hardcoded ("15 / 3 / 1,406 apps"); no per-source error/last-sync state; extra-source fetch failures are silent (`MjExtraApps.kt:49` `getOrDefault(emptyList())`, stale cache kept, user never told).
- [ ] Extra sources: no ETag/TTL, refetch every cold start; cache file never invalidated when a source is disabled beyond filtering on read (:45).
- [ ] No pull-to-refresh; catalog error state is one generic screen.
- [ ] Back behavior: Settings and detail-from-search lose place; no state restoration.
- [ ] `RepoDetect.kt` fully dead; `TokenVault`, `ApkInsights`, `VirusTotal` caller-less; LiteRT-LM + adaptive-nav deps unused; `gsf_*` fonts unused; dino assets unused; `contact.jpg` unreferenced; 8 stale APKs in repo root.
- [ ] `Settings`/`DataState` carry ~100 fields for deleted features; every launch still pays their serialization.
- [ ] Tests: MJ UI has zero tests (no Compose UI tests, no `androidTest` at all); `ShotsTest` harness needs live network and was failing 30/288 at 1.0.0 per TESTING.md; CI (`pr-check.yml`, `build-release.yml`) runs unit tests + assembleRelease on tags/hotfix only — check what gates a normal push to main.
- [ ] Version identity drift: README 3.1.0, docs/ARCHITECTURE 2.1.0, DESIGN head v2.1.0, code 3.2.0.

## 9. Recommended v4 sequence

Order matters: decisions first, deletion second, features last — building
new UI on the current VM contract cements the god object.

1. **Decide the orphan list (§3), one line each: surface / delete / park
   behind a flag that also stops background work.** Minimum: stop Orbit +
   Shizu background refresh and `popups()`/verifier queueing until/unless
   their UI returns. This alone cuts startup network, permissions
   justification, and a large slice of VM.
2. **Shrink the contract.** Extract from `MainViewModel` the ~28 members
   MJ UI uses into a defined store/engine API (catalog, downloads,
   installs, updates, OTA, settings); delete or quarantine the rest with
   their subsystems. Split `Settings` into live fields + migration that
   drops dead ones. Break the `mj ↔ com.orion` circular import
   (models move to a shared/`mj` package or engine exposes DTOs).
3. **Trust model.** Decide and document: catalog signing or hash pinning
   (even TOFU per-package signer pinning on first install), F-Droid
   signed-index verification or explicit "unsigned, same trust as
   catalog" labelling in Settings, SHA-256 required (not optional) for
   OTA, quoting audit for privileged shell commands, permission
   re-justification pass.
4. **Fix the lying UI**: notifications toggle wired or removed;
   install-method setup flows or System-only; counts/labels honest
   (Fresh/Trending/section counts/source counts); MJ Music entry
   resolved from its releases like any other app.
5. **Screens**: navigation with back stack + state restoration
   (Settings as a destination), detail version/variant picker + release
   notes, browse paging, pull-to-refresh, per-source status, icon
   picker (aliases already exist), accessibility semantics on
   pressScale/GET/tab bar, localize MJ strings (EN/AR/FR) and delete
   orphan string files or regenerate them from the live set.
6. **Perf**: off-main catalog derivations, extra-source conditional
   fetch + streaming parse + size cap that a low-RAM phone survives,
   real baseline profile or drop the claim, delete dead fonts/assets/deps.
7. **Docs**: rewrite `docs/ARCHITECTURE.md` around `mj.store.*` + kept
   engine, delete root `ARCHITECTURE.md`, DESIGN.md gets a current-spec
   head, CHANGELOG reordered with 1.0.0 closed, TESTING.md results
   recorded for the v4 candidate (device, commit, date), README version
   + current screenshots, CREDITS completed for privileged-install libs.

Acceptance gates worth adopting for v4: unit tests green in CI on every
push (not just tags), at least smoke Compose tests for the six tabs +
detail + settings, a recorded on-device pass (install/update/OTA/
installer-sheet/deep links) in TESTING.md, and a grep gate that no
Settings toggle is write-only.

## Evidence index (key files)

- Entry/nav: `OrionActivity.kt:74,142-145`, `MjStoreUi.kt:99-106,125-208`
- God object: `MainViewModel.kt` (4,190 lines; init fan-out :653-662,
  popups :881-910, OTA :1614-1720, deep links :3106-3188)
- Persistence: `Stores.kt:106-343` (Settings), `:637-657` (Persisted)
- Catalog: `Models.kt:151-210` (Defaults), `Repository.kt:319-490`,
  `CatalogProcessor.kt:895-927` (sanitize)
- Sources: `MjSources.kt:54-60,262-264,305-362`, `MjExtraApps.kt:24-59`,
  `MjFeatured.kt:70-98`
- Downloads/install: `DownloadService.kt:64-455`, `AppTracker.kt:241-470`,
  `Bundles.kt:81-133`, `MjInstallActivity.kt:117-153`
- Security surface: `AndroidManifest.xml:3-34,48-288`,
  `network_security_config.xml`, `TokenVault.kt:35-106`
- Screens: `MjScreens.kt:68-614`, `MjDetail.kt:49-251`,
  `MjSettings.kt:54-200`, `MjTheme.kt:39-54`
- Docs: `README.md:12`, `docs/ARCHITECTURE.md:17,40,64-157`,
  `DESIGN.md:1,88-130`, `docs/TESTING.md:8-95`, `CHANGELOG.md` (order)
