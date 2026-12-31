# StarSync 0.19.0 feature tracker

## 0.19.0 updates

Local Two-way review now keeps both versions when a file differs on both sides. Review the proposed names before approving. The left version keeps the original path. The right version is copied beside it with a conflict suffix derived from its content hash. StarSync checks the copy before replacing the original. A collision, a missing-versus-edited conflict or an ambiguous path stops the plan. Pause other writers. Partial failures still require inspection.

After successful reviewed reconciliation the local baseline retains the prior SHA-256 for removed paths. If the same bytes reappear on one side, reviewed sync lists the copy for recycling again. Normal edit-tracked sync flags this case instead of copying the file. To restore intentionally, recover under another name or put the same file back on both sides. These markers belong to that ordered pair on that device. Scheduled jobs and remote peers do not exchange them.

## 0.18.0 updates

Two-way review compares two local folders with the previous successful baseline. On Android use an unscheduled local pair, enable Copy missing files both ways and Apply one-sided edits, then choose Preview two-way with deletions. The ordinary Sync button still copies missing files back. On Windows choose Two-way review and select the same folders in the same order on each run.

The first run copies new files and proposes conflict siblings for different versions of the same file. Later runs propagate one-sided edits. If a previously matched file disappears, its unchanged counterpart is listed for recycling. Missing-versus-edited cases stop the review. At least one unchanged shared file must remain for recycling. More than 50 missing paths or a list too long to display stops the run. Both inventories are rechecked before applying. Verify both drives and pause other writers. Missing files can indicate lost access. A partial failure can leave changes on disk. Use Android Recycle bin or Windows Mirror recovery and review both folders before retrying.

Cloud versions now include a revision slider on both platforms. This is revision order, without calendar dates. On Android choose Set up a 3-2-1 backup on a dedicated pair. Follow the prompts to select local storage, offsite cloud, encrypted blocks, repository key and secondary volume. Confirm physical separation yourself. Preview, run Back up, then test both recovery paths.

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


This tracks the combined strategy and the earlier reliability requirements. Available means present in the build. Device testing and production approval are separate gates. The 14 product modules share Android storage adapters, the Rclone bridge and a portable Android/desktop vault library where applicable.

| Module | Included in this preview | Remaining scope |
|---|---|---|
| 1. Sync | Independent Android pairs, optional local and cloud edit propagation, local, Team and cloud resume, private live block updates, optional cloud block pairs, upload, download, local and different-provider copy, two directions for missing files, near-real-time team folders, previews, network queue, exclusions and scheduled jobs | Provider concurrency and deletion reconciliation, scheduled and remote mirrors, multi-destination jobs, continuous triggers, ordinary-file cloud deltas, physical resume validation, priorities, bandwidth and parallelism |
| 2. Cloud | Drive, Dropbox, OneDrive, multiple Android accounts, Windows encrypted cloud backups and optional saved accounts, direct sign-in entry points, optional config import, browsing, folder filtering and reported usage | Google registration, live sign-in validation, WebDAV, S3, SMB, SFTP, NAS, privacy and enterprise providers, cross-provider indexing and bookmarks |
| 3. Private cloud and server | Windows LAN or private VPN host with optional boot task or service, tray, LAN discovery and Wake-on-LAN, stored pairings, TLS uploads and downloads, shared catalog, expiring invitations and revocation | mDNS interoperability, shared mounts, opt-in relay, replication, streaming and VPN routing |
| 4. Pool | Summed reported free space, per-account usage, automatic placement of new vault copies and private host uploads, root search | Account deduplication, logical pooled drive, rebalancing existing files, redundancy and migration wizard |
| 5. Transfer | One-use HTTP snapshot links, Android QR, browser download, resumable team transfers, transfer journal, Backup job and incoming cycle rollback, phone and desktop endpoints, system sharing and integrity verification | Live cloud interruption tests, hardware-bound peer identity, direct folder sync, group sends, clipboard, route negotiation, full system power-loss validation and optional relays |
| 6. Backup and recovery | Selected folders including camera, music, documents and SD card, manually versioned archives with selective recovery, restore test, fresh-folder restore, per-file verification and separate content-addressed cloud snapshots, encrypted blocks and configurable retention, repository quotas, recovery kits, secondary copies, selective snapshot paths and rollback recycle bin | Windows scheduled vault archives, block retention by age, contacts, compressed vaults, general deleted-file recovery and destination-specific retry queues |
| 7. Guardian | SHA-256, partial staging, retained previous versions on local edit propagation, recheck and retry, limited progress, history, overdue indicator, preflight checks, mass-change detection and snapshot holds | Cloud change baseline, independently anchored audit log, malware isolation, permission repair, health score, exportable proof, checkpointing, notifications and large-job performance |
| 8. Files | Local and cloud navigation, per-folder filters, size sorting, file details, image preview, checksum, Android favorites, dotfile controls, rename, ZIP export and shares | Full CRUD, editing, general archive browsing, tabs, collections, tag management, recent-file index, batch changes, offline cache and folder trash |
| 9. Vault | Passphrase-encrypted contents and filenames, Android screenshot restriction, Keystore account storage, time-limited read-only encrypted snapshot sharing | Independent review, biometric or PIN unlock, persistent idle preferences, recovery keys, revocable identities, privacy dashboard, custom certificates and SFTP trust controls |
| 10. Clean | Read-only recursive exact duplicate finder and largest-first device folder sorting | Large similarity collections, media previews and download-specific cleanup recommendations, account-wide duplicates, storage charts, reversible cleanup and verified reclamation |
| 11. AI | On-device labeling, Latin OCR, local encrypted image index and ranked shared search | Embedding retrieval, richer summaries, more sensitive-content patterns, semantic collections, approved smart renaming and user-approved recommendations |
| 12. Tools | Editable OCR output, text export, single-image PDF, JPEG conversion and compression, SHA-256, QR for encrypted transfers | Camera scanning, PDF merge, split, password and optimization, larger ZIP archives, batch renaming, advanced image editing, audio and video processing |
| 13. Workspace | Private team files, viewer and contributor invites, persistent pairing, comments, verified uploads and downloads | Multiple isolated projects per host, granular ACLs, requests, shared history, notifications, policy, administrative console and reporting |
| 14. Flow | Hourly, daily and weekly jobs, unmetered network, charging, scheduled minimum battery, battery-not-low, storage-not-low and exact-name filters | Rule builder, custom calendars, Wi-Fi network names, battery checks during long provider calls, events, dependencies, webhooks, automation status callbacks, lifecycle rules and conditional cloud fallback |

See [all outstanding items](REMAINING.md).

## Remaining after 0.14.0

1. Validate real accounts on Android. Test consent, refresh, revocation, throttling, interruptions, staged moves and fresh-device recovery for all three providers.
2. Harden recovery. Test process death and disk-full failures. Validate interrupted rollback on physical storage, add full job browsing, multiwriter coordination, independent retention auditing and staged-file cleanup. Cloud block mode currently assumes a dedicated single writer.
3. Expand coverage. Add reboot-persistent Windows cloud scheduling, ordinary-file provider version history where available, cloud conflict reconciliation, key recovery and rollback for outgoing live revisions.
4. Repeat 100,000-file and multi-GiB tests on the current build and on low-memory phones. Measure metadata and network overhead, particularly with many small files.
5. Prepare release signing, OAuth registrations, independent security review, licensing, privacy and store disclosures. Keep later product work separate from release validation.

## Remaining validation for 0.14.0

Check biometric enrollment changes, Windows Hello cancel and retry, live provider consent and interrupted transfers, removable media loss, and long-running schedules. Test kit recovery across devices with independent copies. Future scope includes service-mode scheduling, key-bound authorization and multiwriter protection.

## Delivery order and acceptance

1. Foundation and sync. Register and test actual account grants on physical Android hardware. Exercise cancellation, revocation, loss of SD card and network, quota failures, conflicts, reboots, time zones, Unicode, 100,000 files and multi-GB jobs.
2. Protection. Independent vault review, cross-device restore drills and verified restore reports before adding scheduled vault retention. Preserve originals until every destructive operation has a preview, recovery path and explicit authorization.
3. Devices and cloud. Validate two-device LAN behavior, interrupted sessions, identity and transport protection. Add discovery, a desktop sync agent and user-controlled routing. Never send private transfers through cloud fallback without authorization.
4. Utilities and intelligence. Validate resource use, labels, orientation, OCR accuracy and large images across devices. Keep AI suggestions separate from mutations or sharing.
5. Release. Complete provider approvals, accessibility and performance testing, privacy and SDK disclosures, licensing, release signing and store review. No ads, accounts service, billing, launch campaign or subscriptions were enabled. Prices and market figures in the strategy are planning assumptions.

The original 20 production release checks are in RELEASE-CHECKS.md. Passing local tests alone does not close those checks.



## Desktop stress evidence for 0.14.0

The unchanged desktop scan and transfer engines passed local tests with 128 MiB Java heaps. DirectoryStress created 100,000 real files and verified every SHA-256. TransferStress resumed both directions over loopback and verified 3,221,225,595 bytes. These tests ran against the existing local engine classes during development. They did not exercise the packaged UI, Android storage or external providers.
