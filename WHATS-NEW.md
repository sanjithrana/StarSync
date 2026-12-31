# StarSync 0.19.0 preview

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

# StarSync 0.14.0 preview

Android file actions and Windows Extract ZIP unpack an archive into a new Extract folder. The apps check paths, reject conflicting entries and check file CRCs. Limits are 10,000 entries, 32 path components and 512 MiB each for input and total expanded data. Interrupted or damaged archives may leave partial files. Treat the entire folder as incomplete after an error.

Windows cloud controls can lock after 1, 5 or 15 minutes without clicks or keyboard input in the cloud window. This optional timer defaults to off and waits for active tasks. Windows Hello unlocks the controls. Scheduled jobs continue and keys remain in memory. Disconnect to end the session.

Android and Windows can browse a verified .star archive and recover one file, one folder or the entire archive to a fresh location. Both offer ZIP export. ZIP files are unencrypted.

Android adds single-file share intake, favorites, hidden-file visibility, folder creation, rename, opening files in other apps, SHA-256 checks and a recursive storage report. Each scheduled pair can require a minimum battery level. Biometric app lock supports immediate, 30-second, 60-second and five-minute background timeouts.

Windows can lock connected cloud controls when minimized. If a secondary disk is missing, Windows tries the cloud destination and reports the partial failure. Invalid folder configurations, interruption and a secondary guard block still stop the operation.

## Paired Android schedules

Under Team, choose a saved pairing and select Schedule hourly live folder sync. Use a dedicated folder that every team member may read. Contributors can edit it. Missing files may return. Choose with wake uses the MAC entered above the saved pairing. WorkManager requests an hourly run on an unmetered network. A failed connection can trigger one wake broadcast followed by a 45-second delay and another connection attempt. The worker checks the paired host and contributor role before the sync cycle. Stop the schedule before reusing that folder. Forgetting a pairing also cancels its schedule.

This is separate from the Windows cloud timer. Physical wake, reboot recovery, role changes and Android background execution need device testing.

### More changes in 0.14.0

- Saved Android pairings support hourly unmetered folder sync with an optional wake request and host check.

- Android ordinary cloud pairs can track one-sided edits after an initial matching baseline. The setting starts off and resets when a folder is changed. Concurrent edits remain conflicts. Deletions still copy back. The provider path needs live validation. Both apps can select a whole historical block folder.
- Android Vault can create daily or weekly archives and optionally expire archives from that same schedule. Android file browsing adds searchable tags and a recycle action. Recent runs can be exported as plain text.
- A scheduled Android pair can accept an explicit automation broadcast. A separate token authorizes each enabled pair. Triggered jobs force the guard on and disable retention cleanup.
- Android pool inspection reports quotas and indexes top-level .star files in selected StarSync folders. Users can compare encrypted bytes by SHA-256 or copy an existing local archive to one account. Duplicate connections may inflate totals. A copy leaves the original in place.
- Offline image search adds relative date filters, visual similarity using a 64-bit difference hash, OCR excerpts, filename suggestions and sensitive-text flags. Re-index old entries for dates and similarity. The filters use file modification dates where available and English terms. These heuristics can miss matches or flag unrelated content.


## Android scheduling and recovery

Open Vault & recovery for the selected pair. Enter and confirm a passphrase and choose a daily or weekly schedule. It starts when WorkManager allows it. It keeps the original source even if the pair is edited later. Stop the schedule to forget its stored passphrase. Changing the source requires a new schedule. Existing archives remain.

Scheduled .star files use app-private storage. The passphrase is stored using the app's Android Keystore protection to permit unattended runs. Preserve it separately. This schedule is independent of ordinary pair backup rules and does not apply the pair's filter, guard or charging constraints. Keep all is the default. Cleanup can permanently expire archives older than 7, 30 or 90 days. It runs after a verified nonempty capture and keeps at least the two newest archives of that schedule. It uses the device clock. Manual archives and older schedules are excluded. Export copies before clearing app data.

In Device files, tap an ordinary file to set tags or move it to the recycle bin. The app records its location and SHA-256 before renaming it to a hidden .previous file in the same folder. A failed rename can leave an unavailable bin entry. Recovery refuses occupied destinations and restores a copy, leaving the hidden bytes in place. This action frees no space. Pause two-way sync first to avoid copying the missing file back.

## Tasker and MacroDroid

1. Configure a periodic Android pair. Under that pair, enable the automation trigger. Copy its token only into a trusted automation app.
2. Send an explicit broadcast with action `io.nexora.sync.RUN_PAIR`, package `io.nexora.sync` and receiver class `io.nexora.sync.PairTrigger`.
3. Supply the integer extra `pair` with the numeric pair ID and the string extra `token` with the copied value. The request can start an extra run with the stored settings. The caller cannot specify new paths. Network, battery and charging constraints still apply. Duplicate pending triggers are coalesced.
4. Check Recent runs for the result. Text exports can contain private paths. Revoke the trigger or stop the pair schedule to cancel pending trigger work. A status callback is still pending. Physical automation apps have not been exercised.

## Using the new tools

- In Android Vault & recovery, enter the archive passphrase and choose Browse files and folders. Select a path and enter the passphrase again before restoring. Clear the selection for full recovery. Windows shows the filter after you select the archive and destination. A trailing slash denotes a folder. Browsing and verification require reading the full archive.
- Share one readable file with StarSync from another Android app. Supply a filename including the extension and a new passphrase. Export the verified .star from the vault or send the encrypted copy through another app. Uninstalling removes private snapshots.
- In the Android file browser, tap a file to open, hash or compress it. Favorites refer to paths. Renaming a parent may invalidate favorites below it. Storage report counts filename matches, video extensions, empty folders and files over one year old. It never deletes files. Pause sync before manual renames.
- Reapply scheduled jobs after editing their minimum battery percentage. A low reading requests a WorkManager retry. The rule is checked at startup only. Android launch lock defaults to 60 seconds.
- Windows ZIP creation takes a folder and a separate destination. Android ZIP creation takes one file. Both read back compressed contents to check the bytes. Choose a .star archive for encryption.
- Minimize locking applies to connected Windows cloud controls for that window. It leaves scheduled work running. Windows Hello is required to unlock. Disconnect ends the session.


# StarSync 0.13.0 preview

Both apps can search paths in a retained cloud block snapshot and recover one file into an empty folder without publishing an older revision. Windows supports named saved accounts. Android re-locks on return after at least 60 seconds in the background when app lock is enabled. Android encrypted backup reports destination failures separately and can still attempt cloud backup when secondary storage fails. Cancellation and a secondary guard block stop the job.

On Windows, choose a provider and use Sign in and save. Enter a profile name of up to 32 letters, digits or underscores. Names ignore case. A blank name selects the original account. Use the same name to reconnect or forget it. Saving again replaces that profile. Only one account is active per connection.

On Android open Cloud versions and select a revision. On Windows select a revision and Browse files. Search by part of a path, choose one file and select an empty destination. Publishing a revision changes the shared repository for all readers. Pause other writers before publishing. These controls apply to block repositories. Standalone .star archives still require a full restore.

# StarSync 0.12.0 · Host, discovery and recovery

## Windows

- Extract the whole ZIP. Right-click the tray icon to reopen StarSync, open cloud backups or quit. Closing the main window hides it when the tray is available. Closing the separate cloud window still ends its interactive timer.
- Select a provider under Encrypted cloud backups. Sign in and save remembers one account per provider using Windows user DPAPI. Use saved reopens it. Session only skips saving. Disconnect ends the session. Forget saved removes the local credential after disconnecting. Revoke permissions at the provider if needed. Saving again replaces the previous account for that provider. Repository passphrases remain separate.
- The optional Windows service hosts the private cloud and its configured live folder. See [setup](PRIVATE-CLOUD.md). It is not installed by extracting the ZIP.

## LAN and Wake-on-LAN

Android Team scans when the unconnected screen opens. Use Find LAN hosts to repeat. Windows Private cloud offers Discover LAN. Discovery reveals responding LAN IP addresses. Use a trusted network. Verify the one-time invitation separately to pair. Wake PC sends a standard magic packet using the target network adapter MAC address. A sent request does not prove the PC woke up.

## Restore one file or folder

- Android Backup → Cloud block sync. Enter a relative path such as docs/report.pdf in the current snapshot path box, then select an empty recovery folder.
- Windows Encrypted cloud backups → Recover files. Choose an empty folder. Enter a relative file or folder path, or leave it blank for everything.
- This restores the current block snapshot with its folder structure. Windows uses encrypted repositories. It does not change the remote snapshot. Older snapshots can still be made current through Versions.
- Recycle bin under Android Backup or Windows Private cloud lists files set aside during rollback. Recovery copies verified bytes to the original location and refuses to overwrite an occupied name. The hidden recovery copy remains on disk. Ordinary operating-system deletions are outside this bin.

## Change protection

The cloud snapshot guard compares the proposed index with the last manifest. Three suspicious filename suffixes or changes and removals affecting at least ten files and 25% of previous paths can block publication and pruning. A blocked batch is recorded in the journal. The source remains untouched. Live sync checks suspicious suffixes and widespread edits before transfer. Local pair previews also count planned replacements.

This is a heuristic transfer hold. It cannot identify all malware or isolate infected programs. Legitimate bulk changes can trigger it. Stop writers, inspect the source independently and recover clean data to a separate location before resuming. Keep offline copies.

---

# StarSync 0.11.0 · Recovery and scheduled backups

## Android

In Backup select a local source, a cloud parent and one-way Cloud block sync. Enable Encrypt blocks and filenames. Save the repository passphrase. Export a recovery kit and choose a different recovery phrase of 12 or more characters. To import, use an unsaved repository entry and check the folder hint before saving. Test recovery before forgetting an existing passphrase.

Choose Add another volume and select a dedicated writable folder on an SD card or removable drive. Run Preview and Back up, then schedule hourly, daily or weekly. Recover secondary into empty folder reads the local encrypted repository. Pause the schedule to change configuration or recover.

On Android 9+ enable biometric launch lock in Backup. Verify enrollment before enabling it. Use Lock now when handing over the phone. This gates dashboard entry on activity creation and manual lock. Returning to an existing unlocked activity does not trigger a new prompt. Scheduled workers retain access to their saved credentials. There is no app PIN fallback.

## Windows

Extract the complete Windows package. Open Encrypted cloud backups and sign in. Set a cloud path and repository passphrase. Export kit stores an encrypted passphrase and folder hint in a new .sskit file. Import kit fills those fields. Choose Add second volume to include a separate local backup. Recover second copy works without provider sign-in.

Select an interval from 5 to 1440 minutes and Start background backup. Pick the source. The first run starts immediately. Keep the cloud window open, optionally minimized. Busy intervals are skipped. Stop background backup before changing settings. Disconnect, closing the window or signing out ends the schedule. There is no Windows service or persisted OAuth session for this feature.

Lock with Windows Hello disables the signed-in cloud controls. Unlock uses the Windows consent prompt. Scheduled runs continue while locked. Disconnect clears the session if verification is unavailable. This is a UI lock, not hardware binding of the repository passphrase or a lock on unrelated tools.

## Storage and recovery

- Source plus a second encrypted copy on another volume plus an offsite cloud snapshot is the intended 3-2-1 layout. Use a physically separate device. Volume checks alone cannot confirm separate hardware. Copies run sequentially and can differ if files change. Check both destinations after failure.
- Cleanup is optional. Choose 2 to 1000 snapshots to retain, default 10. Pruning may permanently remove data on both destinations. Keep one writer per repository.
- Each encrypted destination has the same configurable MiB budget. Zero disables the cap. Existing objects, added blocks, encryption overhead and new manifests count before pruning. A full repository can require raising the limit. Provider quotas and temporary disk space still apply.
- The portable recovery kit excludes cloud credentials, snapshots and file contents. Keep the complete repository including repository.keyinfo, the kit and its separate recovery phrase. Anyone with the kit and phrase can recover the repository password. This does not recover old .star vaults.

---

# StarSync 0.10.0 · Encrypted cloud backups and recovery

## Android

1. In Backup create a one-way pair with a local source and a dedicated cloud parent. Select Google Drive, Dropbox or OneDrive.
2. Turn on Cloud block sync and Encrypt blocks and filenames. The new StarSync-Sealed-v1 folder is separate from StarSync-Delta-v1. Older readable backups remain readable. To migrate, back up the original local data again with encryption enabled and independently verify recovery.
3. Save a unique passphrase of at least 12 characters in a separate password manager. StarSync saves a device copy through its Android Keystore-backed account store for scheduled runs. The saved entry is shared by pairs pointing to the same cloud location. Forgetting it affects those pairs. There is no password reset.
4. Run Preview, then Back up. To recover, reverse the direction in a separate one-way pair, choose the same cloud parent and enable encryption. Use an empty local folder for testing. Open Cloud versions for earlier snapshots.

## Windows

Extract the full Windows ZIP. Open Encrypted cloud backups, choose Google Drive, Dropbox or OneDrive and sign in through your browser. Set the cloud parent path, for example Family/Backups. Use forward slashes and leave out the internal StarSync-Sealed-v1 name. The default is StarSync. Enter the same passphrase for an existing encrypted store.

- Back up folder reads a dedicated local source. The Windows client runs manually.
- Recover files reconstructs the current snapshot into an empty local folder.
- Versions selects an older revision to republish as current. Existing revisions remain until a later retention run.
- Disconnect ends the local account session. Sign in again after closing the window. To revoke authorization, use the cloud provider's account settings.

The Windows helper uses Rclone OAuth and a loopback callback. Google uses drive.file access, so the app may not see folders or snapshots created by another OAuth client. Confirm access on both devices before relying on cross-device recovery. The same repository format is used on Android and Windows. Live account interoperability still needs testing.

## Encryption and retention

StarSync encrypts 4 MiB content blocks and snapshot manifests with AES-256-GCM. It uses a random 12-byte nonce per write, binds the object name as authenticated data, and derives repository keys using PBKDF2-HMAC-SHA256 with 600,000 iterations and a random salt. Keyed block identifiers allow reuse within the repository. Keep repository.keyinfo and the entire repository together. The provider can still observe sizes, object counts, timing, revision numbers and reuse. The local journal can contain paths. The format has not received independent security review.

Cleanup is off by default. When enabled, a successful encrypted backup keeps the newest ten revisions, removes older manifests and then removes encrypted blocks unreferenced by those ten. Verification and cleanup consume network traffic. Only use one writer. Never run overlapping jobs from multiple devices. An interrupted sweep can leave extra blocks. The next enabled backup retries the sweep. Unknown files, temporary stages, ordinary cloud files, older readable repositories, local .previous copies and .star archives are outside the policy. Cloud deletion may be permanent. Keep a separate backup.

## Rollback recovery

StarSync saves the planned rename or snapshot revision before applying an undo. It also stages authenticated journal appends and replays a torn final record on reopening. After interruption, stop sync and open the journal. Pending recovery entries appear above recent activity, even after 200 later events. Resume the job or pending operation. The app checks the files and skips completed work. Unexpected changes stop recovery.

This is restartable recovery, not a single transaction across devices. Verify final contents after a crash. Storage failure, manual edits, revoked provider access, lost keys and simultaneous writers can require manual intervention. Normal transfers and provider operations outside a journaled undo are separate.

[Tests](RELIABILITY.md) · [Open release checks](RELEASE-CHECKS.md)

---

# StarSync 0.9.0 · Cloud versions and job recovery

## Back up a folder in blocks

1. On Android, create a Backup pair from a local test folder to a dedicated Google Drive, Dropbox or OneDrive folder. Keep two-way copying off. Use one writer and one source per repository.
2. Enable Cloud block sync. Run Preview to see how many 4 MiB blocks are new or reusable. Run Back up to upload missing content and publish a complete file index.
3. Change part of a file and run again. The index references existing blocks by SHA-256. A new snapshot is published if the file index changed. Moving data across block boundaries may increase transfers.
4. For downloads, use a second pair from the same cloud parent to a separate local folder. Enable Cloud block sync. StarSync checks blocks against the local copy and fetches missing content. Updates require a matching local baseline from this pair. Unrelated edits stay separate. Locally missing files may return, and local extras are left alone.

Existing ordinary files stay in place. The optional StarSync-Delta-v1 directory contains readable blocks and indexes. Use StarSync to reconstruct the files. This mode provides no encryption or protection from a malicious cloud account owner. For private content, use encrypted vaults. Never rename or delete individual blocks. The mode records files, not empty directories, permissions or timestamps. Indexes are limited to 32 MiB. Snapshots are built during a scan and are not atomic filesystem captures.

## Roll back the cloud

Pause schedules and other writers. In the pair, tap Cloud versions, preview an older entry and confirm Restore in cloud. The preview shows a count and up to four names. Restoration checks the selected manifest, blocks and file hashes and publishes a new revision. Subsequent downloads use that revision. Newer snapshots remain available. To restore onto a new phone, reconnect the account, choose the cloud parent as source and use a fresh local folder. Do not select the internal StarSync-Delta-v1 directory.

Transfer journal → Roll back cloud snapshot reverses the latest recorded snapshot. Undoing the first makes an empty revision current. Use Cloud versions to select other revisions even if the phone journal is unavailable. Provider-native histories of arbitrary files are outside this feature. Ordinary newly copied cloud files can be set aside under a hidden .starsync-*.previous name in the same directory, subject to move permissions.

## Undo a job

1. Pause scheduled and live writers. On Android open Transfer journal. On Windows open Private cloud → Journal.
2. Identify the run by timestamp and short job ID. Android offers Undo job. Windows offers Undo received job. A job covers recorded file changes from a Backup run or incoming changes from a live cycle, including records outside the latest 200 events when the job is selectable.
3. Check the confirmation. Preflight checks current content and retained originals. A stale file prevents the job from starting. During rollback, completed steps are recorded. If a later operation fails, inspect the journal before retrying pending steps.
4. Verify restored content before resuming. A later sync can reapply changes. New copies are moved aside, previous versions are restored, and empty directories may remain. Retained files and cloud blocks still use storage.

Rollback is sequential. Power loss between a file operation and its journal entry can require manual recovery. It does not retract sent live files from peers, change schedules or undo manual shares. Earlier releases lack job IDs. Keep independent backups.

[Verification evidence](RELIABILITY.md) · [Remaining work](ROADMAP.md)

---

# StarSync 0.8.0 · Transfer and recovery preview

## Resume a cloud transfer on Android

Retry the same Backup job with the same account, path and unchanged source. Uploads use 5 MiB fragments and private session checkpoints. Google Drive and OneDrive report the next offset when a session reopens. Dropbox uses the saved cursor and can correct it after a lost response. Each retry may restage and hash the local source. Changing the file or losing the session can require a fresh upload. Zero-byte files use the ordinary Rclone path.

Downloads keep partial bytes in private storage and request the missing range when a provider checksum is available and unchanged. A missing checksum triggers a fresh download. Final verification can reread the entire file. Plan for temporary disk space and extra network traffic. Interrupted files and session metadata may remain on the phone. Session URLs are sensitive. Do not share the app data directory.

## Send changed blocks between private peers

Update both peers before using live folders. Edits over 256 KiB use SHA-256 signatures in windows of 16 blocks. The receiving peer reuses matching blocks at the same offset. Both directions verify the completed file. Insertions that shift offsets may require most blocks again. Cloud provider jobs, manual Team transfers and first copies do not use this block protocol.

## Restore a previous local version

1. Pause schedules and stop live sync, including the background host if it syncs the same folder.
2. On Android open Backup → Transfer journal. On Windows open Private cloud → Journal.
3. Choose an Updated or Restored entry. Check the destination and confirm. StarSync checks both hashes before replacement and retains the displaced file for another restore.
4. Inspect the result before restarting jobs. The next sync may propagate this version.

The journal shows the latest 200 events across Android Backup, automatic archive placement and live folders, or Windows live folders. It records successful transfers and replacement attempts. Replacing without a matching completion warrants checking the folder and hidden .previous files. Copies without a prior version, remote uploads and entire jobs cannot be undone here. Manual sharing and failed network requests are outside this log.

The local HMAC chain detects modified records when the journal is opened. Its key lives beside the log in the app profile. Anyone with access to both could rewrite it. Tail deletion is not independently detectable. Names and paths are stored locally in plaintext. Keep independent backups. Journal records, abandoned stages and previous versions have no automatic pruning.

[Validation results](RELIABILITY.md) · [Open release gates](RELEASE-CHECKS.md)

---

# StarSync 0.7.1 · Reliability preview

Android Backup supports multiple named pairs with independent schedules and filters. Use + Add pair to configure another job. Two-way copying restores missing files, including deleted ones. For local folders, enable Apply one-sided edits to propagate changes after a matching baseline. Previous copies are retained. Simultaneous edits stay separate. Cloud jobs only fill missing paths.

Interrupted local copies can reuse verified partial data when the selected Android storage provider supports append. Team transfers now allow up to 16 GiB per file. Upgrade both sides. [Test results and remaining checks](RELIABILITY.md).

# StarSync 0.7 · What changed

| Feature | Behavior |
|---|---|
| Windows background host | A packaged Task Scheduler installer starts the headless host at boot under the configured Windows account. The host retries when the selected interface disappears and can also sync one Windows folder. |
| Remote access | A private VPN can carry the existing pinned TLS connection across the internet. The host accepts a private IPv4 or a 100.64.0.0/10 interface. The VPN is separate and must already be working. |
| Two-way live folder | Windows and Android contributors can join a shared tree. After each scan the client waits three seconds, hashes files and compares both sides with its saved baseline. This is near-real-time polling. |
| Resumable team transfers | Partial uploads survive a host restart. Downloads retain partial files on the receiving device. Retry an unchanged transfer to continue at its saved offset. SHA-256 checks the complete result. |

## Upgrade and test

Upgrade the Windows host and clients together. Stop the old host and extract the new ZIP into a separate permanent location. Keep the existing Windows profile and storage roots. Install the Android APK over the previous debug build signed with the same key. Re-pair if the host address changes.

1. Start the host, add storage and pair a contributor. Use separate disposable folders on both devices. Start Live folder on Windows and Start two-way live sync under Team on Android.
2. Create a small nested text file on Windows. Wait for it to appear on Android, edit it there, then verify the Windows change. Do not edit while the first copy is still running.
3. Disconnect one device, edit both copies differently and reconnect. Confirm conflicts are reported. Keep both versions and resolve them manually. Deleting a local copy does not propagate a deletion and can bring the file back.
4. Interrupt a large test transfer and retry. A changed source, changed account or missing partial can require restarting. Recheck the completed file.
5. Follow [private cloud setup](PRIVATE-CLOUD.md) for unattended hosting and remote access.

## Boundaries

- All contributors use one live tree per host. All members can read shared revisions. Use a dedicated folder. Never select a whole profile or system folder. Only sync with trusted contributors, since their edits can change files on your device.
- Existing local content is moved to hidden .starsync-*.previous files before replacement. Remote versions are retained as separate objects. Plan for storage growth. There is no automatic pruning, delete propagation, empty-directory sync or rename tracking. Dot-prefixed names are skipped. The 0.7 file limit was 2 GiB.
- The Android loop runs while the connected Team view remains active. Background execution, sleep and network changes can interrupt it. Reopen and select the same folder to reuse its baseline. Windows background hosting requires installation and a powered, awake PC.
- The ordinary Backup page still copies missing files. Byte resume is scoped to team transfers and live folders. It does not extend to Rclone cloud jobs, vault exports or one-time browser links.
- Full rescans cost battery and disk I/O. Large trees can take much longer than three seconds. A private VPN is required for the documented internet route. There is no StarSync public relay.

## Validation

Desktop loopback tests cover partial upload recovery after a host restart, download offsets, nested changes in both directions, persisted baselines, simultaneous edits, stale-write rejection and path checks. They do not simulate actual Windows reboot, VPN routing, Android storage providers or real mobile network interruptions. Test those separately before relying on the system.

[Project history](PROJECT-STATUS.md) · [Installation](README.md) · [Roadmap](ROADMAP.md)
