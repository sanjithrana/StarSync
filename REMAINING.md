# StarSync 0.19.0 · All remaining work

## 0.19.0 updates

Local pair deletion records and reviewed conflict copies are implemented. Distributed tombstones, remote deletion checks and unattended conflict handling remain open. See [direct distribution](DISTRIBUTION.md) for the no-purchase route and the owner checklist below.

## Execution blueprint status

| Track | Delivered or available | Still open |
|---|---|---|
| Core | Local two-way review, change baselines, manual recycling, archive recovery, revision sliders, Android guided backup | Durable deletion records across disconnected peers, automatic conflict-safe propagation, threshold recovery kits, provider concurrency and unattended recovery |
| Cloud and hosting | Existing provider adapters, Windows host service, discovery broadcasts and wake requests | DNS-SD, live provider consent and interruption tests, multi-device network validation |
| Reliability | Local JVM and Windows fixtures | Current stress reruns, process death, permission loss, removable media, manufacturer testing and recovery drills |
| Distribution | Preview binaries, support notes, privacy draft and accessibility test plan | Accessibility execution, independent reviews, declarations, signing, assets, installer, updates and store submission |

The proposed ten-week sequence is a planning assumption. No completion date is verified. The module list below covers additional product work outside that sequence.

## How to assess completion

1. Local engineering remains open across the 14 modules below. A manual mirror now covers one-way local file replacement and set-aside. Scheduled deletion propagation and remote mirrors remain open.
2. Acceptance requires the listed device, provider and recovery checks on the same candidate build. Earlier stress tests do not count as current release evidence.
3. Distribution requires signing, privacy declarations and independent review. The owner checklist covers external prerequisites. It cannot close the engineering items.

Each checkbox can represent several features. Counting checkboxes does not measure implementation percentage or time remaining. See [release notes](WHATS-NEW.md) for the current behavior.

## One checklist for the owner

No passwords, tokens, recovery phrases or signing keys belong in chat. Complete interactive sign-ins locally. Use disposable folders and keep an offline reference copy.

- [ ] Connect an authorized ARM64 Android phone over ADB and have removable storage available. For new-device recovery, provide a second device or clean test profile.
- [ ] Make a Windows test profile available with Hello, a wake-capable LAN peer and an approved reboot window. Confirm whether service installation and firewall changes are permitted.
- [ ] Prepare registered OAuth apps, allowed redirects and test accounts for Google Drive, Dropbox and OneDrive. Complete browser consent on the test devices.
- [ ] Identify any NAS or relay test endpoints and optional VPN setup. These are needed for external interoperability checks only.
- [ ] Confirm intended distribution channels, publisher identity, support contact and privacy policy location. Set up signing through a local secure store.
- [ ] Arrange independent archive security and license reviews before production distribution.

## Engineering still open

No owner input is needed to continue local development. The 14 module rows below include unfinished features. Completing this checklist alone cannot finish the engineering work. Historical stress evidence needs repeating against the current release.

## One end-to-end acceptance run

Use a disposable Windows profile, an authorized physical Android phone, an independent removable drive and dedicated test folders on Google Drive, Dropbox and OneDrive. Keep an offline reference set and hashes. Never use primary data for deletion or retention tests.

1. Install both packages. Check Android unlock, Windows Hello, tray, launch, cancel and recovery paths. Confirm saved provider accounts reconnect under the same user and are removable.
2. Configure host storage and background address. Test either the startup task or the service, avoiding competing hosts. Verify service startup before login, LAN discovery, trusted invitation pairing, wake, live sync, VPN interruption, reboot and clean removal.
3. For each provider verify app registration, authorization, least privilege, refresh and revocation. Back up from both platforms separately. Confirm cross-device visibility before using a shared repository. Test an interrupted upload and download, a one-block edit, conflicts and quota exhaustion.
4. Test 3-2-1 with physically separate storage. Restore a single file, a nested folder, a complete snapshot, a set-aside file and an earlier version. Recover on a fresh device with the kit. Compare all hashes. Check retention only on disposable snapshots. Interrupt rollback between writes and verify recovery.
5. Generate benign bulk edits and suspicious extensions in fixtures. Verify guarded jobs do not publish or prune affected snapshots. Record false positives. Measure 100,000 files and interrupted multi-GiB transfers on current builds, including low-memory Android devices. Repeat during permission loss, full disk and removable-device removal.
6. Record device models, OS versions, outcomes, network and peak memory measurements. Resolve failures and repeat. Complete independent security and license review, release signing, update testing, OAuth registration, privacy policy, Data Safety and store declarations. Keep credentials out of reports.

## All open release checks

- [ ] No silent file corruption
- [ ] No unintended file deletion
- [ ] Recover interrupted transfers
- [ ] Verify completed transfers
- [ ] Recover after app crashes
- [ ] Recover after device restart where permitted
- [ ] Handle expired cloud credentials
- [ ] Handle revoked storage permissions
- [ ] Handle missing SD cards
- [ ] Handle full destination storage
- [ ] Handle Unicode filenames
- [ ] Handle conflicting file changes
- [x] Test 100,000+ file directories (local fixtures, see RELIABILITY.md)
- [x] Test interrupted multi-GB transfers on desktop loopback. Physical-device and provider tests remain open
- [ ] Test backup restoration on a new device
- [ ] Validate encryption and key recovery
- [ ] Test different Android manufacturers
- [ ] Validate cloud API limits and policies
- [ ] Review open-source licenses
- [ ] Complete privacy policy and Play Store declarations
- [ ] Start Windows before login and confirm the task, VPN and live folder recover after reboot.
- [ ] Test cellular access, VPN disconnection and resumption with actual paired Android devices.
- [ ] Validate simultaneous edits, rollback and storage exhaustion on physical devices.
- [ ] Physical Google Drive, Dropbox and OneDrive OAuth checks
- [ ] Android local folder append, scheduled pair isolation and end-to-end large jobs
- [ ] Real account interruption tests across token refresh, lost responses, session expiry and nested folders
- [ ] Android device tests for storage permission changes, journal restore, process death and low disk space
- [ ] Cross-device delta interruption and power loss between file renames
- [ ] Physical Drive, Dropbox and OneDrive sign-in, session refresh, resume, block reuse and recovery
- [ ] Recovery from process death between publish, rename and journal writes
- [ ] Concurrent device writers, restricted permissions, storage exhaustion and low-memory phones
- [x] Repeat large transfer and directory stress tests on 0.14.0 (local fixtures, see RELIABILITY.md)
- [ ] Live Google Drive, Dropbox and OneDrive consent, token refresh, scope compatibility and cross-device restore
- [ ] Physical Android and Windows process kills and power interruptions at each rollback boundary
- [ ] Real retention tests against isolated provider folders with known hashes and a second copy
- [x] Rerun 100,000-file and multi-GiB tests on 0.14.0 (local fixtures, see RELIABILITY.md)
- [ ] Independent format review, production signing and distribution compliance
- [ ] Android biometric enrollment, rejection, restart and manual lock on physical phones
- [ ] User-present Windows Hello approval, cancellation and disconnect
- [ ] Real Google Drive, Dropbox and OneDrive uploads and restore with quota and retention enabled
- [ ] Recover from kit on a second machine and verify all file hashes
- [ ] Test removable drive loss, full volume and long-running session timers
- [ ] Independent security review and production signing
- [ ] Validate install, service permissions, reboot, shutdown and removal on a dedicated Windows account
- [ ] Exercise tray and cloud session controls on a real Windows desktop
- [ ] Test provider token persistence, refresh, disconnect, forget and revocation with each real account
- [ ] Verify LAN discovery and wake on distinct physical devices and isolated networks
- [ ] Test recovery on physical media, real cloud moves and offline copies
- [x] Test guard threshold false positives and missed small batches with safe synthetic changes. Larger representative datasets remain needed.

## Remaining engineering and product scope by module

- [ ] **1. Sync** — Provider concurrency and deletion reconciliation, scheduled and remote mirrors, multi-destination sync jobs beyond Windows archive replication, continuous triggers, ordinary-file cloud deltas, physical resume validation, priorities, network-wide bandwidth limits and parallelism
- [ ] **2. Cloud** — Google registration, live sign-in validation, WebDAV, S3, SMB, SFTP, NAS, privacy and enterprise providers, cross-provider indexing and bookmarks
- [ ] **3. Private cloud and server** — mDNS interoperability, shared mounts, opt-in relay, replication, streaming and VPN routing
- [ ] **4. Pool** — Account deduplication, logical pooled drive, rebalancing existing files, redundancy and migration wizard
- [ ] **5. Transfer** — Live cloud interruption tests, hardware-bound peer identity, direct folder sync, group sends, clipboard, route negotiation, full system power-loss validation and optional relays
- [ ] **6. Backup and recovery** — persistent Windows schedules after exit, block retention by age, contacts, general deleted-file recovery and destination-specific retry queues
- [ ] **7. Guardian** — Cloud change baseline, independently anchored audit log, malware isolation, permission repair, health score, exportable proof, checkpointing, notifications and large-job performance
- [ ] **8. Files** — Full CRUD, editing, general archive browsing, tabs, collections, tag management, recent-file index, batch changes, offline cache and folder trash
- [ ] **9. Vault** — Independent review, biometric or PIN unlock, recovery keys, revocable identities, expanded privacy controls, custom certificates and SFTP trust controls
- [ ] **10. Clean** — Large similarity collections, media previews and download-specific cleanup recommendations, account-wide duplicates, cross-account storage charts, reversible cleanup and verified reclamation
- [ ] **11. AI** — Embedding retrieval, richer summaries, sensitivity tuning, semantic collections, approved smart renaming and user-approved recommendations
- [ ] **12. Tools** — Camera scanning, PDF merge, split, password and optimization, streamed large ZIP archives, in-place batch renaming, advanced image editing, audio and video processing
- [ ] **13. Workspace** — Multiple isolated projects per host, granular ACLs, requests, shared history, notifications, policy, administrative console and reporting
- [ ] **14. Flow** — Rule builder, custom calendars, Wi-Fi network names, battery checks during long provider calls, events, dependencies, webhooks, automation status callbacks, lifecycle rules and conditional cloud fallback

## Additional cross-platform gaps

- [ ] Persist provider backup schedules across sign-out and reboot with explicit unattended credential controls. The current service runs the private host and its live folder only.
- [ ] Extend LAN discovery to named services and automatic paired address updates. Validate scheduled wake and authenticated host checks. Confirm firewall behavior and packet delivery on real networks.
- [ ] Extend manual review to automatic two-way deletion propagation and folder trash policies. Current and historical block versions support file selection. The recycle bin covers rollback and Android file actions.
- [ ] Add controlled isolation of suspicious files, owner review and release, immutable recovery copies, alerts and independent audit records. Current detection holds suspect transfer batches and leaves originals untouched.
- [ ] Coordinate concurrent cloud writers, recover abandoned stages, validate cleanup, test partial failures across devices and support outgoing revision rollback. Expand job history and recovery reports.
- [ ] Add platform key-bound vault access, desktop key eviction on lock, recovery key rotation, session controls and verified restore reports.
- [ ] Add phone migration, messaging media profiles, direct provider routing for shared files, verified storage offloading with placeholders, temporary guest upload requests and optional user-controlled relays.
- [ ] Add offline embedding search, richer OCR, live MacroDroid verification and additional desktop platforms if required.

See [test evidence](RELIABILITY.md) for the distinction between completed fixture tests and unverified device behavior.

## Desktop stress evidence for 0.14.0

The unchanged desktop scan and transfer engines passed local tests with 128 MiB Java heaps. DirectoryStress created 100,000 real files and verified every SHA-256. TransferStress resumed both directions over loopback and verified 3,221,225,595 bytes. These tests ran against the existing local engine classes during development. They did not exercise the packaged UI, Android storage or external providers.
