# Sources

Catalog feed (Orion-Data, GPL attribution), F-Droid-format repositories,
GitHub/GitLab/Codeberg releases via catalog metadata. Each source:
attribution in detail, dedupe by package/id, disk cache, graceful fallback,
HTTPS only for downloads. A source is never presented as a safety guarantee;
APK signature is checked at install.

## F-Droid-format repositories (10)

Guardian Project and microG on by default, plus Bitwarden, Briar, NewPipe
and Molly (light official repos). Opt-in: KDE and SimpleX (per-ABI split
builds; SimpleX is a beta channel), IzzyOnDroid and F-Droid main (heavy
indexes, Wi-Fi-only setting applies).

Since 5.3.0 every index fetch is signature-verified, failing closed
(`mj/store/data/MjIndexVerifier.kt`):

1. `entry.jar` must be signed by the repository key whose SHA-256
   fingerprint is pinned in code from the project's own site
   (`MjSource.fingerprintSha256` — Guardian, microG, IzzyOnDroid in
   `MjSources.kt`, the rest in `MjExtraSources.kt`).
2. The signed `entry.json` pins `index-v2.json` by SHA-256 and size and
   carries a timestamp/`maxAge`; stale or future entries are refused.
3. The downloaded index bytes must match that pin before parsing.

There is no unsigned fallback: a verification failure is a source error in
Settings health and the last cached apps stay visible. A repo that rotates
its signing key will fail visibly until the pin is updated from the
project's own site — that is the point of pinning.

Build selection (`MjSources.parseIndex`) is ABI- and minSdk-aware: builds
whose `nativecode` does not intersect the device ABIs are never offered,
the newest versionName wins before versionCode (per-ABI splits encode an
ABI offset in the code), and every compatible build of that version is
exposed as a variant, best first. That is what makes KDE/SimpleX safe to
enable.
