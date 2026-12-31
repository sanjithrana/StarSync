# StarSync · Progress through v0.19.0

## 0.19.0 updates

Local Two-way review now keeps both versions when a file differs on both sides. Review the proposed names before approving. The left version keeps the original path. The right version is copied beside it with a conflict suffix derived from its content hash. StarSync checks the copy before replacing the original. A collision, a missing-versus-edited conflict or an ambiguous path stops the plan. Pause other writers. Partial failures still require inspection.

After successful reviewed reconciliation the local baseline retains the prior SHA-256 for removed paths. If the same bytes reappear on one side, reviewed sync lists the copy for recycling again. Normal edit-tracked sync flags this case instead of copying the file. To restore intentionally, recover under another name or put the same file back on both sides. These markers belong to that ordered pair on that device. Scheduled jobs and remote peers do not exchange them.

## Execution blueprint status

| Track | Delivered or available | Still open |
|---|---|---|
| Core | Local two-way review, change baselines, manual recycling, archive recovery, revision sliders, Android guided backup | Durable deletion records across disconnected peers, automatic conflict-safe propagation, threshold recovery kits, provider concurrency and unattended recovery |
| Cloud and hosting | Existing provider adapters, Windows host service, discovery broadcasts and wake requests | DNS-SD, live provider consent and interruption tests, multi-device network validation |
| Reliability | Local JVM and Windows fixtures | Current stress reruns, process death, permission loss, removable media, manufacturer testing and recovery drills |
| Distribution | Preview binaries, support notes, privacy draft and accessibility test plan | Accessibility execution, independent reviews, declarations, signing, assets, installer, updates and store submission |

The proposed ten-week sequence is a planning assumption. No completion date is verified.

## 0.17.0 updates

Manual local mirror is available on Android and Windows. Use two separate disposable folders and pause other writers. Android requires an unscheduled one-way local pair with block mode off. Choose Preview local mirror, review the examples and confirm. Windows offers Preview local mirror in Recovery. The source wins for changed files. Extra destination files are set aside in place. Empty directories stay.

The confirmation covers both folder inventories and paths. Changes detected on recheck require a new preview. The operation refuses an empty source, ambiguous paths, protected repositories, suspicious batches and more than 100 extra files. Each inventory allows up to 100,000 entries. Previews show samples. Running jobs are not atomic and cannot exclude concurrent writers. Keep an independent backup. Recovery depends on hidden previous copies and the local journal. Use Mirror recovery on Windows or Recycle bin and Transfer journal on Android.

Android also offers a 90-day file age filter. It keeps folders visible and uses reported modification times. Scheduled pair jobs recheck the battery threshold at transfer checkpoints roughly every 30 seconds. A low reading interrupts work and follows the existing limited retry policy. Long provider calls can delay checks.


## 0.16.0 updates

Android and Windows support optional compression for manual .star archives. Windows also captures the compression choice when starting a local archive schedule. Enable compression only when every reader runs 0.16 or later. The default stays off. Older archives remain readable. Compression uses independent DEFLATE blocks before encryption and falls back to ordinary records when compression saves no space.

On Windows select Back up to two folders, choose a source and two different output folders outside it. The first verified archive remains available if the second write fails. The app checks the replica by SHA-256 and archive verification. Two folders can share one physical disk. This alone does not ensure independent media or an offsite copy. Windows remembers cloud inactivity and minimize lock settings for the current user.

Android adds custom pair intervals from 1 to 720 hours, a storage chart by file extension, a privacy dashboard with storage grant and vault counts, and additional OCR flags for financial, identity and medical terms. Scheduling is approximate. File type estimates and text flags can be wrong.

## 0.15.0 updates

Android can accept 1 to 100 files through Share. Confirm a passphrase to create one verified local .star archive. Multiple items receive numbered, sanitized names. Use Send encrypted copy to forward it. Direct provider routing remains open.

Tap Copy rate on an ordinary Android pair to cycle through unlimited, 128, 512, 1024, 2048, 5120 and 10240 KiB/s. Save the schedule again to update existing jobs. This paces ordinary payload writes including resumed copies. Reads, block sync and provider network requests can use more bandwidth. Recent runs keeps up to 100 summaries per pair.

In Windows Recovery enter the passphrase, choose Schedule encrypted archives, then select source, destination and interval. The first run starts immediately. Repeats every 1, 6, 12, 24 or 168 hours while the app stays open. Overlapping ticks are skipped. Stopping lets a running archive finish. The schedule holds the passphrase in memory and ends on exit. Check free space regularly because archives accumulate.

Export file hashes scans a folder recursively and produces a plain TSV listing SHA-256, size, relative path and earlier matches. Keep it private. Number file copies writes verified sequential copies of top-level regular files into a fresh directory and preserves extensions. Both commands require an output location outside the source. Interrupted copies may leave partial output.

Android file actions and Windows Extract ZIP unpack an archive into a new Extract folder. The apps check paths, reject conflicting entries and check file CRCs. Limits are 10,000 entries, 32 path components and 512 MiB each for input and total expanded data. Interrupted or damaged archives may leave partial files. Treat the entire folder as incomplete after an error.

Windows cloud controls can lock after 1, 5 or 15 minutes without clicks or keyboard input in the cloud window. This optional timer defaults to off and waits for active tasks. Windows Hello unlocks the controls. Scheduled jobs continue and keys remain in memory. Disconnect to end the session.

Android and Windows can browse a verified .star archive and recover one file, one folder or the entire archive to a fresh location. Both offer ZIP export. ZIP files are unencrypted.

Android adds multi-file share intake, favorites, hidden-file visibility, folder creation, rename, opening files in other apps, SHA-256 checks and a recursive storage report. Each scheduled pair can require a minimum battery level. Biometric app lock supports immediate, 30-second, 60-second and five-minute background timeouts.

Windows can lock connected cloud controls when minimized. If a secondary disk is missing, Windows tries the cloud destination and reports the partial failure. Invalid folder configurations, interruption and a secondary guard block still stop the operation.

### More changes in 0.14.0

- Saved Android pairings support hourly unmetered folder sync with an optional wake request and host check.

- Android ordinary cloud pairs can track one-sided edits after an initial matching baseline. The setting starts off and resets when a folder is changed. Concurrent edits remain conflicts. Deletions still copy back. The provider path needs live validation. Both apps can select a whole historical block folder.
- Android Vault can create daily or weekly archives and optionally expire archives from that same schedule. Android file browsing adds searchable tags and a recycle action. Recent runs can be exported as plain text.
- A scheduled Android pair can accept an explicit automation broadcast. A separate token authorizes each enabled pair. Triggered jobs force the guard on and disable retention cleanup.
- Android pool inspection reports quotas and indexes top-level .star files in selected StarSync folders. Users can compare encrypted bytes by SHA-256 or copy an existing local archive to one account. Duplicate connections may inflate totals. A copy leaves the original in place.
- Offline image search adds relative date filters, visual similarity using a 64-bit difference hash, OCR excerpts, filename suggestions and sensitive-text flags. Re-index old entries for dates and similarity. The filters use file modification dates where available and English terms. These heuristics can miss matches or flag unrelated content.


StarSync is a local-first Android file backup app with a Windows companion. It uses storage the user controls. No StarSync account, company file server or paid AI API is required by these builds.

## Current build

This build retains an optional private host service, system tray, Windows account persistence, LAN discovery, Wake-on-LAN, selective snapshot restore, set-aside file recovery and expanded change detection. See [remaining work](REMAINING.md).

## Previous build

0.11.0 adds opt-in Android launch authentication, a Windows Hello session lock, encrypted .sskit exports, secondary encrypted backups, configurable retention, MiB caps and Windows scheduled uploads while connected. Session locks do not prevent configured background jobs. Physical device and provider validation remain open.

## Release history

| Version | What was added |
|---|---|
| 0.1 | Android folder picker, local and SD card backup, previews, background jobs, staged copies, SHA-256 comparison, conflict preservation and retry |
| 0.2 | StarSync name, blue star and sync-arrow logo, Android adaptive launcher icon and updated visual styling. The package stayed io.nexora.sync. |
| 0.3 | ARM64 Go bridge with Rclone Drive, Dropbox and OneDrive backends. Account import, Android Keystore protection, account browsing, quotas, local file browser, duplicate detection, two-direction missing-file copy, cross-provider copy, schedules and job history. |
| 0.4 | Direct sign-in entry points. Google uses Android authorization. Dropbox and OneDrive use Rclone browser consent. Manual configuration import remains optional. |
| 0.5 | Encrypted full .star snapshots, version list, verification, restore into a fresh directory, Windows recovery app, one-use LAN snapshot links and QR, local OCR and image labels, basic document conversion, file sharing, change guard and additional scheduling constraints. |
| 0.6 | Windows private LAN host, persistent device pairing, shared files and discussion, automatic placement on host storage and selected cloud accounts, and offline ranked search of selected photos. |
| 0.7 | Optional Windows boot task, private VPN support, near-real-time contributor folder sync and resumable team uploads and downloads. |
| 0.7.1 | Independent Android pairs, optional local reconciliation, local copy checkpoints and larger Team transfers. See [test evidence](RELIABILITY.md). |
| 0.8.0 | Android cloud resume, private live block updates and a transfer journal with per-file local rollback on both platforms. |
| 0.9.0 | Android cloud block snapshots, remote version browser, rollback and job recovery. Windows incoming live cycle rollback. |
| 0.10.0 | Optional encrypted block and filename storage, automatic ten-snapshot retention, Windows cloud sessions, durable rollback intents and journal replay. |
| 0.11.0 | Biometric and Hello controls, portable kits, secondary volumes, quotas, retention and Windows interval jobs. |
| 0.19.0 | Local deletion markers, verified conflict siblings and direct distribution preparation |
| 0.18.0 | Reviewed local reconciliation, cloud revision sliders, Android backup guide |
| 0.17.0 | Manual local mirror, battery rechecks and file age filter |
| 0.16.0 | Optional compression, two-folder archives, custom intervals and local privacy controls |
| 0.15.0 | Android share batches and copy limits, Windows schedule and file reports |
| 0.14.0 | Selective vault recovery, ZIP export, Android file tools, lock controls, battery rules and Windows partial failures |
| 0.13.0 | Named Windows accounts, historical recovery and Android backup and lock changes |
| 0.12.0 | Service and tray, saved accounts, discovery, wake requests, selective recovery, recycle bin and bulk change protection. |
 
## How the components fit together

- Android Backup supports multiple named pairs with independent schedules and filters. Use + Add pair to configure another job. Two-way copying restores missing files, including deleted ones. For local folders, enable Apply one-sided edits to propagate changes after a matching baseline. Previous copies are retained. Simultaneous edits stay separate. Ordinary cloud jobs fill missing paths. Optional Android cloud block pairs track previous content and can restore earlier versions.
- Vault creates separate complete encrypted archives. Android can capture the selected local or cloud source. Windows can archive a local directory. Both use the same portable Java format. Store a second copy and test recovery independently.
- Cloud compares provider-reported usage, searches root names, and can distribute newly created encrypted archives across approved accounts. File contents travel through the phone. Authentication and provider limits still apply.
- Team connects Android and Windows to one user-operated Windows host over a private network. Members see a common file list. Only explicit uploads are shared. Ordinary team files are readable on the host.
- Tools contains the local image search index, single-photo recognition, OCR editing and export, PDF and JPEG output, checksums and Android sharing.
- Windows can create, verify, restore and share archives, run a private team host, or join another host. It also signs into Google Drive, Dropbox and OneDrive for manual and session-scheduled encrypted folder backups, version selection and recovery. Windows supports optional saved credentials and session-only access. Android supports scheduled cloud backup.

## Reliability and verification

The Android debug build targets Android 8+ ARM64. The Android project has 28 passing local JVM tests covering the file engine, configuration parser, archive operations, temporary links, placement, search and pairing input. These tests do not launch Android.

The Windows checks cover archive round trips, corruption and password failures, temporary download links, local TLS sessions, permissions, pairing persistence, upload placement and downloads. Team tests also ran with the Java runtime bundled in the Windows build. The earlier Rclone checks used simulated provider responses. No live provider session was verified for this release. Retention is opt-in. Existing readable snapshots are never migrated or purged automatically. The new cloud protocol tests simulate interrupted sessions and use an in-memory range source.

## Readiness

Use test data. The Android package is debug-signed. Windows binaries are unsigned. Google OAuth registration must be confirmed for the signing identity. Physical device transfers, QR capture, multiple real disks, recognition quality, live cloud placement, release signing and independent security review remain open. Guard warnings are heuristic. Provider resume and block snapshots still need physical validation. Team transfers retain offsets. A snapshot is not an atomic filesystem capture.

## Files

- [What's new in v0.19.0](WHATS-NEW.md)
- [Private cloud setup and recovery](PRIVATE-CLOUD.md)
- [Installation, sign-in and building](README.md)
- [Module tracker](ROADMAP.md)
- [Production acceptance checklist](RELEASE-CHECKS.md)




See the [preview privacy notice](PRIVACY.md) and [dependency inventory](DEPENDENCIES.md). The notice is a draft. Six Maven entries require license follow-up. Distribution review remains open.

## Desktop stress evidence for 0.14.0

The unchanged desktop scan and transfer engines passed local tests with 128 MiB Java heaps. DirectoryStress created 100,000 real files and verified every SHA-256. TransferStress resumed both directions over loopback and verified 3,221,225,595 bytes. These tests ran against the existing local engine classes during development. They did not exercise the packaged UI, Android storage or external providers.
