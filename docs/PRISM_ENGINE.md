# Prism-style download engine (clean-room, Kotlin)

## Why clean-room

Prism is a Rust download manager (MIT) that now also has a mobile core
(`prism-mobile`, UniFFI). A reflective bridge to that core lives in
`mj/store/prism/` — see `docs/PRISM_BRIDGE.md`; since 5.2.0 its `.so` ships
in the APK and eligible downloads try Prism first. This engine is an
**equivalent written from scratch in Kotlin**: it takes the *ideas* a modern
segmented downloader is built on — many parallel range connections, dynamic
segment splitting so no connection idles at the tail, resume that survives
the process — and implements them against MJ Store's existing download
contract. No Prism code, assets, or text are used.

Everything lives in
`app/src/main/java/com/orion/store/platform/DownloadService.kt` (`Downloads`
object). Install, OTA/self-update, the download queue gate
(`DownloadGate`, `Settings.maxDownloads`), auth-token scoping (`AssetAuth`),
and the foreground service are unchanged; `Dl` only gained additive fields
with defaults, so every existing caller compiles and behaves as before.

## What changed vs. the old engine

| | Before | Now |
| --- | --- | --- |
| Parallel segments | fixed 4 | adaptive **8–16** by file size |
| Tail behaviour | slowest part gates the file | idle workers **steal** the tail of the largest running segment |
| Resume after failure | in-memory segment table | in-memory **and persisted** |
| Resume after process death / reboot | `.parts` deleted at startup | resumes from persisted segment state |
| Speed | not reported | `Dl.speedBytesPerSec` (smoothed) |
| Queue state | `queued` set when the wait was noticed; notification average mixed queued + running | `queued` correct from the first emission; resumed bytes shown immediately; notification average over running downloads only |

## Adaptive segments

A 1-byte `Range: bytes=0-0` probe (HTTP/1.1 forced — HTTP/2 would multiplex
the segments onto one connection, which is exactly the per-connection cap
being dodged) decides whether splitting is possible at all: the server must
answer `206` with a total, and the file must be at least 4 MiB. Otherwise
the existing single-stream path runs, unchanged, including its `.tmp` +
`.tmp.origin` resume.

Segment/worker count by total size (`Downloads.segmentsFor`):

| File size | Segments |
| --- | --- |
| < 4 MiB | 1 (plain stream) |
| 4–16 MiB | 8 |
| 16–64 MiB | 10 |
| 64–256 MiB | 12 |
| 256 MiB–1 GiB | 14 |
| ≥ 1 GiB | 16 |

The count is also capped so a segment never starts smaller than 512 KiB.
Segments start as equal ranges; the last takes the remainder.

Note the multiplication with the queue: `maxDownloads` (default 3, up to 10)
downloads run at once, each with up to 16 connections — up to 48 sockets by
default, 160 at the extreme setting. That is the user's existing setting,
now with a larger per-download fan-out; servers that limit per-IP
connections answer `429`/`503`, which the retry/fallback logic below
already absorbs.

## Work-stealing / dynamic splitting

One worker coroutine per segment. A worker claims work from the segment
table (`Parts.claim`, all under one lock):

1. a queued, unfinished segment if one exists;
2. otherwise, it **steals**: the largest still-running segment with at least
   1 MiB remaining is split in half at its current write position — the
   victim keeps the first half, the thief takes the second half as a new
   segment. Both halves stay ≥ 512 KiB;
3. otherwise it exits. That is safe: remaining bytes only shrink, so a
   segment not worth stealing now never becomes worth stealing later, and
   every segment's owner always finishes (or exhausts retries on) its own
   segment. No queued work can be orphaned.

Safety of the split race: a segment's `got` (bytes written from its start)
only grows under the segment lock, *after* the write. The victim writes and
accounts each buffer under the same lock that a steal uses to shrink its
`end`. So a steal either lands before a buffer is accounted — the part of
that buffer past the new end is discarded and re-fetched by the thief, at
most one 64 KiB read buffer wasted per steal — or after it, in which case
the split point is past those bytes. No byte is ever written or counted
twice, and progress (`done() / total`) is monotonic.

Each segment attempt validates the response before writing: `206`, ETag /
Last-Modified unchanged, total unchanged, `Content-Range` starting exactly
where requested. A changed file mid-download aborts the split, drops all
segment state, and falls back to one plain stream — old and new bytes never
mix. A segment gets 3 attempts with 1 s / 2 s backoff; a worker whose
segment exhausts them moves on to other queued segments. Split rounds
repeat only while a round made progress (a server that allows a single
connection finishes a segment or two per round), bounded by 16 rounds, then
the existing `fetch()` retry/backoff takes over. The 15 s no-byte stall
detector and its plain-stream fallback are preserved.

## Persistent resume

Next to the data file `<name>.parts` (preallocated to full size, segments
written at their offsets) sits `<name>.parts.state`:

```
mj-prism-1
<total bytes>
<ETag or Last-Modified, empty if none>
<SHA-256 of the download URL>
<start> <end> <got>      one line per segment, covering [0, total)
...
```

- Written when a fresh layout is created, about every 2 s while progress is
  dirty, and on every split exit (success, failure). Writes go to
  `.parts.state.tmp`, are `force()`d, then renamed over the state file, so a
  crash mid-save leaves the previous state intact.
- Ordering guarantee: the segment snapshot is taken **before** the data file
  is synced, and `got` only counts bytes already written, so persisted state
  never claims bytes that were not in the file when the snapshot was taken.
  A kill loses at most the last ~2 s of progress accounting; those bytes
  are simply re-fetched.
- On the next attempt, resume order is: in-memory segments → persisted
  state → fresh layout. Persisted state is trusted only if it parses as one
  contiguous file (sorted, no gaps/overlaps, `got` within each segment,
  covering exactly `[0, total)`), the data file length matches, and it
  still describes the file the server has now: same total, same tag — or,
  with no tag to tell, the same URL hash (the URL itself is never stored;
  signed links can carry secrets). A changed file starts over.
- Startup (`Downloads.init`) keeps a `.parts` + `.parts.state` pair that
  validates, and deletes orphans: data without valid state, state without
  data, stale `.tmp` state files. Cancel and plain-stream fallback delete
  both files; success renames the data file into place and deletes the
  state. The single-stream `.tmp` resume is unchanged.

## Speed and queue-consistent progress

`Dl` gained two fields (additive, defaulted):

- `speedBytesPerSec: Long` — exponential moving average (α = 0.3) of
  bytes-done samples taken every 500 ms on both the split and plain paths.
  It decays towards 0 when bytes stop arriving, and is forced to 0 while
  queued, on failure, and on success. UI can format it directly; no UI was
  changed in this pass.
- `segments: Int` — segments in use (8–16 split, 1 plain, 0 not started);
  it grows when steals split segments.

Queue consistency rules now enforced in the engine:

- `queued` is true from the first `Dl` emission when the download must wait
  for a gate slot (previously it flipped only when the wait was noticed),
  and speed is 0 for the whole wait.
- A resumed download's first emission already carries its downloaded bytes,
  total, progress, and segment count — no flash of 0%.
- Progress is derived from bytes done / total on every tick, clamped
  0–100, monotonic within an attempt; final success pins progress 100 and
  downloaded = total.
- The foreground notification counts and averages **running** downloads
  only; queued ones no longer dilute the average, and it still only
  re-posts when the displayed numbers change.

## Verification

`DownloadResumeTest` covers the pre-existing guarantees (refused segment,
single-connection server, no-range fallback, resume after failure, file
replaced mid-download, plain-stream resume rules, cancel/restart cleanup)
plus new tests: segment-count boundaries, persisted-state round-trip and
rejection of gaps/overlaps/over-claimed progress, and resume after a
simulated process death (in-memory table cleared, `init()` re-run) fetching
only the missing bytes.

Not verified by these tests: real CDN behaviour at 16 connections, steal
frequency on a genuinely uneven network, and on-device speed display (no UI
surface reads `speedBytesPerSec` yet).
