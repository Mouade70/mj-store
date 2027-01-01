# MJ Store — origin and identity record

MJ Store is a fork of [Orion Store](https://github.com/RookieEnough/Orion-Store)
by RookieEnough, redistributed under the GNU General Public License v3.0. This
document records what the fork changes, what it deliberately keeps, and what
installing MJ Store means if you already use Orion Store.

## Fork point

- Upstream: `RookieEnough/Orion-Store`, native Kotlin/Compose app,
  version 3.5.9 (versionCode 60) at fork time.
- MJ Store starts its own versioning at **1.0.0 (versionCode 1)**.
- Catalog data continues to come from upstream's public
  [Orion-Data](https://github.com/RookieEnough/Orion-Data) repository. MJ
  Store has no catalog backend of its own.

## Identity changes

| Thing | Orion Store (upstream) | MJ Store (this fork) |
|---|---|---|
| App name | Orion Store | MJ Store |
| Application ID | `com.orion.store` | `app.mjstore.android` |
| Version | 3.5.9 / code 60 at fork | 1.0.0 / code 1, own release line |
| Signing key | RookieEnough's release key | MJ Store maintainer's own key |
| Deep-link scheme | `orionstore://` | `mjstore://` (plus `orionstore://` still accepted) |
| Self-update source | `RookieEnough/Orion-Store` releases | `Mouade70/mj-store` releases (planned repository) |
| Catalog data | Orion-Data | Orion-Data (unchanged) |
| Internal Kotlin package | `com.orion.store` | `com.orion.store` (unchanged, see below) |
| License | GPL-3.0 | GPL-3.0 (unchanged, as required) |

## What this means for existing Orion Store users

Because the application ID and signing key are different, **MJ Store is a
separate app, not an update to Orion Store**:

- MJ Store installs **side by side** with Orion Store. Neither replaces the
  other, and uninstalling one does not affect the other.
- Android will not carry Orion Store's data (settings, favorites, Orbit
  follows, XP/profile, ignored updates) into MJ Store automatically — app
  data is per application ID, and MJ Store does not read another app's private
  storage. Expect a fresh start; re-add Orbit follows and settings manually,
  or use any export/import the apps themselves offer.
- Apps you installed through Orion Store stay installed and keep working.
  MJ Store sees them as installed packages like any other store would, and
  can offer updates for catalog apps, but per-app state kept inside Orion
  Store (variant locks, ignore rules) does not transfer.
- `orionstore://` links will offer both apps if both are installed, since MJ
  Store still accepts the upstream scheme. `mjstore://` links open MJ Store
  only.
- Do not install an MJ Store APK "over" Orion Store expecting an upgrade, and
  be suspicious of any build that claims to do so: with a different signing
  key that is impossible for the same application ID, and MJ Store does not
  use upstream's ID at all.

## What the fork changes

Rebrand and fork-level adjustments only — no feature removals are claimed
unless listed here or in [CHANGELOG.md](../CHANGELOG.md):

- User-visible branding: app name and in-app strings say MJ Store.
- Application ID `app.mjstore.android`, version reset to 1.0.0 / code 1,
  Gradle root project renamed to `MJ-Store`.
- `mjstore://` deep-link scheme added; `orionstore://` and `obtainium://`
  handling kept for link compatibility.
- Self-update/release checks point at the planned `Mouade70/mj-store`
  repository instead of upstream's.
- Support contact updated to the MJ Store maintainer.
- Documentation rewritten for the fork (README, `docs/`, CHANGELOG) with
  upstream attribution kept prominent.

<!-- Maintainer: extend this list as fork changes land, and tick the
     checklist below. Do not claim a change here before it is in the code. -->

### Rebrand checklist (maintainer)

- [ ] App name / launcher label shows "MJ Store" everywhere, all locales
- [ ] Launcher icon and splash are MJ Store artwork, not upstream's
- [ ] In-app strings, About screen and FAQ say MJ Store; upstream credits kept
- [ ] Donation/support links point to MJ Store's maintainer, or are removed —
      never left pointing at upstream by accident
- [ ] Self-update endpoint, release notes and forced-update gate point at
      `Mouade70/mj-store`
- [ ] No leftover `com.orion.store` self-package checks that break under
      `app.mjstore.android` (search for hardcoded package names)
- [ ] Notification channels, file-provider authorities and shortcut IDs use
      the new application ID where Android requires uniqueness
- [ ] `keystore.properties` and the release keystore are backed up outside
      the repository and never committed
- [ ] First release published at `github.com/Mouade70/mj-store` with source
      matching the APK (GPL-3.0)

## What the fork deliberately keeps

- **Internal package and class names** (`com.orion.store`, `OrionActivity`,
  …). Renaming them is a giant cosmetic diff that would make merging future
  upstream fixes painful and would obscure authorship. They are not
  user-visible.
- **Catalog endpoints** (Orion-Data with Codeberg/jsDelivr mirrors) and the
  data contract that goes with them.
- **Upstream credits and license notices**, in the README, About screen and
  this documentation. GPL-3.0 requires keeping them, and it is also simply
  honest: most of this code is Orion Store's.
- Upstream `ARCHITECTURE.md` / `CONTRIBUTING.md`, kept as inherited
  reference material. (The `Orion Legacy/` web app was removed: it was
  upstream's 1.x client, not part of MJ Store.)

## Upstream sync policy

MJ Store tracks Orion Store as its upstream. When upstream publishes fixes,
the intent is to merge them into the fork, re-applying the identity changes
above where they conflict. Because the internal package is unchanged, merges
should stay mostly mechanical. Any upstream change that MJ Store intentionally
does not take will be noted in the CHANGELOG.

## License obligations

MJ Store is distributed under GPL-3.0, the same license as Orion Store.
Anyone distributing MJ Store binaries must also provide the corresponding
source under GPL-3.0, keep copyright/license notices, and mark changes.
The full license text is in [`../LICENSE`](../LICENSE).
