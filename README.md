# StarSync 0.19.0 • Android and Windows preview

## Source preview

This repository contains source and documentation. The maintainer reviews binary packages separately. Check [Releases](https://github.com/sanjithrana/StarSync/releases) for any approved builds. Use disposable test folders.

### Building on Windows

Install JDK 17, Gradle 8.14.3, Android SDK 36 with build tools 36.1.0 and Go matching bridge/go.mod. Configure Android SDK discovery locally. The compiled wrapper JAR and ARM64 library are intentionally excluded. Use installed Gradle to generate the wrapper if needed. From the repository root run the following in PowerShell.

~~~powershell
New-Item -ItemType Directory -Force src/main/jniLibs/arm64-v8a
.\build-bridge.ps1
gradle testDebugUnitTest assembleDebug assembleRelease lintDebug
.\build-desktop.ps1
~~~

Review [data handling](PRIVACY.md), [archive format](STAR-FORMAT.md), [release checks](RELEASE-CHECKS.md) and [remaining work](REMAINING.md). For a reproducible issue use [GitHub Issues](https://github.com/sanjithrana/StarSync/issues) with synthetic data only.

## 0.19.0 updates

Local Two-way review now keeps both versions when a file differs on both sides. Review the proposed names before approving. The left version keeps the original path. The right version is copied beside it with a conflict suffix derived from its content hash. StarSync checks the copy before replacing the original. A collision, a missing-versus-edited conflict or an ambiguous path stops the plan. Pause other writers. Partial failures still require inspection.

After successful reviewed reconciliation the local baseline retains the prior SHA-256 for removed paths. If the same bytes reappear on one side, reviewed sync lists the copy for recycling again. Normal edit-tracked sync flags this case instead of copying the file. To restore intentionally, recover under another name or put the same file back on both sides. These markers belong to that ordered pair on that device. Scheduled jobs and remote peers do not exchange them.

Standalone .star archives use AES-256-GCM and PBKDF2-HMAC-SHA256 with 600,000 iterations. See the [format specification](STAR-FORMAT.md) and [direct distribution guide](DISTRIBUTION.md).

## 0.18.0 updates

Two-way review compares two local folders with the previous successful baseline. On Android use an unscheduled local pair, enable Copy missing files both ways and Apply one-sided edits, then choose Preview two-way with deletions. The ordinary Sync button still copies missing files back. On Windows choose Two-way review and select the same folders in the same order on each run.

The first run copies new files and proposes conflict siblings for different versions of the same file. Later runs propagate one-sided edits. If a previously matched file disappears, its unchanged counterpart is listed for recycling. Missing-versus-edited cases stop the review. At least one unchanged shared file must remain for recycling. More than 50 missing paths or a list too long to display stops the run. Both inventories are rechecked before applying. Verify both drives and pause other writers. Missing files can indicate lost access. A partial failure can leave changes on disk. Use Android Recycle bin or Windows Mirror recovery and review both folders before retrying.

Cloud versions now include a revision slider on both platforms. This is revision order, without calendar dates. On Android choose Set up a 3-2-1 backup on a dedicated pair. Follow the prompts to select local storage, offsite cloud, encrypted blocks, repository key and secondary volume. Confirm physical separation yourself. Preview, run Back up, then test both recovery paths.

## Recovery and support

**Why did a missing file return?** Ordinary sync fills gaps. Use the dedicated two-way review before running ordinary sync if the removal was intentional.

**Why was the review refused?** Check both drives and permissions. Restore access first. Save both versions of any edited conflict outside the pair before resolving it. Re-run preview after any changes.

**Can an offline peer restore an old file?** Yes. This version has no distributed deletion record. Pause other writers and inspect the peer before reconnecting.

**What should I include in a support report?** Include the app version, operating system, action, error message and steps using disposable data. Redact account names, paths, invitations and secrets.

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


Use disposable data first. These are unsigned Windows preview binaries and a debug-signed Android build. The new archive format has not received an independent security review. Keep an independent backup.

Upgrade host and clients together for live block transfers. Open Backup → Transfer journal on Android or Private cloud → Journal on Windows to restore a retained local revision.

See [What's new](WHATS-NEW.md), [project history](PROJECT-STATUS.md) and [private cloud setup](PRIVATE-CLOUD.md) for the new features and validation limits.

## New in this release

See [the 0.12 guide](WHATS-NEW.md), [Windows service setup](PRIVATE-CLOUD.md) and [one consolidated checklist](REMAINING.md). The Windows host service is optional. It does not run the interactive cloud backup timer. Choose Sign in and save for Windows account persistence. Close the main Windows window to hide it when the tray icon is available. Use Exit StarSync in the tray to quit.


[Setup and recovery guide](WHATS-NEW.md) covers Android biometric launch lock, Windows Hello cloud controls, portable recovery kits, secondary-volume copies, per-repository quotas and configurable retention. Windows interval backups require the signed-in cloud window to remain open.

## Encrypted backup quick start

On Android choose one local folder and one cloud parent under Backup. Enable Cloud block sync, then Encrypt blocks and filenames. Save your passphrase separately. On Windows extract the full ZIP, launch StarSync.exe and open Encrypted cloud backups. Sign in, choose a dedicated cloud folder and enter a passphrase of at least 12 characters. Run a test backup and recover to an empty folder before enabling cleanup.

The optional retention policy can permanently remove old data. Use a single writer, avoid overlapping runs and keep a second copy. [Setup, compatibility and recovery](WHATS-NEW.md).

## New recovery options

Android Backup offers Cloud block sync for one local and one cloud folder, with separate upload and download directions. Open Cloud versions to preview or restore an earlier snapshot. Choose Encrypt blocks and filenames for the separate StarSync-Sealed-v1 store. The original StarSync-Delta-v1 store stays readable. The Transfer journal can undo recorded changes from a whole Backup job. Windows Private cloud → Journal supports undoing a cycle of incoming files. Pause schedules and live sync before recovery.

## Getting started

- Android 8+ ARM64. Install StarSync-0.19.0-debug.apk. Choose Backup → Copy from and select a folder. The destination under Backup is for normal copy jobs. Vault stores separate snapshots in the app.
- Windows. Extract all of StarSync-Windows-0.19.0.zip, keep its runtime and app directories together and launch StarSync/StarSync.exe. No separate Java installation is needed. This companion creates, verifies, restores and shares .star archives, hosts the private cloud and connects to other teams. Open Encrypted cloud backups for direct Google Drive, Dropbox and OneDrive sessions. Keep app/starsync-cloud.exe beside app/StarSync.jar. Windows supports manual and session-based interval cloud backups.
- Java 17 desktop. Run java -jar StarSync-Desktop-0.19.0.jar on a computer with a graphical JDK. The Windows build is the packaged target. The standalone JAR requires the packaged helper for provider access. Other systems have not been tested.

## Recovery drill

1. Put some test files in a small folder. Choose it under Backup. Switch to Vault and enter a strong, unique passphrase twice. Keep a separate record of it. There is no recovery key or reset. On Windows enter the passphrase once and select New encrypted snapshot.
2. Create a snapshot. Each run writes a separate, full archive. Keep the screen open and the source unchanged. There is no continuous snapshot, compression, retention or deduplication. Android captures the entire source independently of copy rules, excluding StarSync staging files. Windows skips no unsupported files silently and rejects symlinks. Unsupported filenames can stop a snapshot.
3. Export from Android to independent storage outside the source. App-private archives disappear on uninstall or clearing app storage. Cloud exports count against provider quotas. Never put an archive back into the folder that will be captured next time.
4. Open the .star file on the other device and verify it. Re-enter the passphrase to restore. Both versions authenticate the full archive before writing. Recovery uses a new directory and checks restored bytes with SHA-256. A failed recovery can leave a partial new directory. Confirm contents independently before relying on it.
5. Change a test file and capture again. Recover the older version to confirm that previous content remains available.

## Privacy and sharing

- The shared Vault.java format uses independent salts per archive, PBKDF2-HMAC-SHA256 with 600,000 iterations, a 256-bit AES key, and AES-GCM records. Names and contents are encrypted. Sizes, timestamps in archive names and record types can be visible. Passphrases are not deliberately persisted. Screenshots are restricted while the Android Vault tab is active.
- Android Vault → select a local version → Share by QR. Windows → Share snapshot on LAN. Use a trusted private network and a browser on the receiving device. Keep the sending app open. Links expire after five minutes or the first download attempt. A slow transfer may be cut off. The archive is encrypted but the temporary HTTP link is visible on the network. Anyone with it can claim the download. Send the password through a separate channel. No relay or cloud fallback is automatic.
- Tools → Share files opens Android sharing. Ordinary shared files are not encrypted by StarSync. Use the vault for private material.
- Tools also offers SHA-256, bundled ML Kit image labels and Latin OCR, editable text output, image to PDF, and JPEG export. Image exports use a downsampled preview and may need rotation. Recognition is fallible. Validate any extracted text. This is not a guarantee that third-party SDKs never send diagnostics.
- Cloud → Check storage reads available quota and optionally searches root filenames, up to 40 results per account. Aliases may double-count capacity. Automatic placement distributes new encrypted versions among explicitly selected accounts. There is no distributed filesystem or movement of existing files.
- Backup → Automation & protection controls charging, battery, network and exact file or folder name exclusions. Rules apply to previews and new scheduled copy jobs. Stop and recreate older schedules to apply new settings. Change guard adds a read-only pass before writing. It pauses when it finds at least three matching suspicious suffixes, or at least ten conflicts covering at least 25% of matched names. This heuristic compares the selected trees. It can miss attacks, trigger on ordinary changes, and incur additional downloads. It does not detect malware, quarantine files or prevent independent changes.

## Desktop build

Run ./build-desktop.ps1 in PowerShell with JDK 17 and jpackage. Build Android first to compile the shared Kotlin classes and cache ZXing 3.5.3, Kotlin stdlib 2.1.21 and Gson 2.13.2. The Windows script requires Go 1.27.5 on PATH or in .tools/go/bin. The script builds the shared Java vault, runs desktop tests, and packages a Windows runtime. Run the Android and Go commands below for the other components.

## Connect directly

Open Cloud accounts on either side of the folder pair. Choose a sign-in button. A configuration file is optional and remains under Advanced for existing Rclone users.

- Google Drive opens Android account selection and Google Play services authorization. Choose the intended account and review file permissions. StarSync asks for full Drive access to enumerate existing folders and copy files. Google Play services supplies access tokens for new sessions. A lost grant requires interactive consent again.
- Dropbox and OneDrive open the provider in your browser. The consent screen identifies the embedded Rclone client. After approval, wait for the local success page and return to StarSync. Use a browser on the same phone. The temporary callback listens on loopback port 53682 for up to five minutes. Cancel or close to end the request. If Android terminates the app, start again. Microsoft uses the default drive for this account.
- The connected account is stored before browsing its root. If listing fails, retry Browse. Select a folder and tap Use this folder. Preview before copying. Forget on device removes the local entry. Revoke access in the provider account settings to withdraw the grant.
- Account parameters and Rclone tokens are protected by Android Keystore AES-GCM. Account labels (including Google email), paths and reports are app-private but not separately encrypted. No StarSync backend is involved.

## Google registration for this APK

This is a one-time developer setup in a Google Cloud project controlled by the app owner. Registration was not available to verify in this workspace. No client secret or Rclone file is needed on the phone.

1. Enable the [Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com) in the project.
2. Configure Google Auth Platform branding, audience and test users. Add the restricted scope https://www.googleapis.com/auth/drive under Data Access. Review [Google's Drive scope requirements](https://developers.google.com/workspace/drive/api/guides/api-specific-auth) before distributing.
3. Under [Clients](https://console.cloud.google.com/auth/clients), create an Android OAuth client for the following package and debug certificate SHA-1.

        io.nexora.sync
        EF:63:B3:B2:39:65:6A:39:33:FE:25:B2:EB:6C:CC:80:95:94:20:6F

4. Test with an allowed Google account on a phone with Google Play services. Register the release signing certificate separately before publication. See [Android authorization](https://developer.android.com/identity/authorization).

## Verification boundary

The Go suite exercises real Rclone browser URL generation, cancellation and callback handling with simulated token endpoints. Folder listings are also simulated. No live cloud login, device callback, token renewal or file transfer was verified. Before release validate provider registrations, quotas, consent requirements and production client ownership.

## Transfer behavior and limits

- Android Backup supports multiple named pairs with independent schedules and filters. Use + Add pair to configure another job. Two-way copying restores missing files, including deleted ones. For local folders, enable Apply one-sided edits to propagate changes after a matching baseline. Previous copies are retained. Simultaneous edits stay separate. Ordinary cloud pairs can opt into Apply one-sided cloud edits. Start with disposable data. To enable versioned cloud blocks, use a dedicated folder and follow [the cloud guide](WHATS-NEW.md).
- New copies use a hidden .starsync-*.part name, compare SHA-256 against both the staged content and a second source read, then rename. Existing matching files are reread. There is no atomic snapshot or protection against simultaneous external edits. Duplicate or case-ambiguous names stop a scan. Google native documents and shortcuts are excluded. Rclone may exclude provider-specific virtual files.
- Cloud reads use app-private temporary disk files. Allow at least twice the largest file in free space. A crash may leave cache files and hidden partials. Inspect partials manually. Never clear app data to clear cache. Verification can consume substantial network traffic, even during preview. WorkManager retries I/O failures twice per run. Completed files are compared again. Android cloud uploads resume through provider sessions and downloads use verified ranges where supported. See [resume and recovery](WHATS-NEW.md). Team transfers support resume. Background time limits can interrupt big jobs.
- Android connection DNS servers are passed to the Go executable, which queries the first server directly. Private DNS, restricted networks and VPNs may behave differently. Only ARM64 is packaged. A real phone is still needed to verify process startup, DNS, TLS, token refresh and live transfers.
- Recent runs stores up to 100 summaries per pair. Overdue status is calculated when the dashboard renders. No push warnings. Forgetting an account does not clear prior history.
- The device browser opens the first local side. Duplicate scanning reads the selected directory recursively and groups identical SHA-256 digests. It never deletes files.

## Build and test

JDK 17, Android SDK 36, Build Tools 36.1.0, ANDROID_HOME or sdk.dir in local.properties. The archive includes the compiled bridge. To rebuild that component use Go 1.27.5 and run build-bridge.ps1 in a separate PowerShell process.

    cd bridge
    go test -count=1 -v .
    cd ..
    pwsh -File ./build-bridge.ps1
    .\gradlew.bat testDebugUnitTest assembleDebug

The APK is build/outputs/apk/debug/StarSync-debug.apk. The Go binary links the three Rclone 1.76.1 backends. JSON goes over private process pipes. Browser sign-in starts a temporary loopback listener. QR snapshot sharing separately starts a user-requested LAN listener. Windows private cloud hosting starts its own TLS service when requested. The Go provider test routes fixture requests through a loopback proxy to a local test server. Only the test config accepts that server's self-signed certificate.

## Live validation still required

For each provider, upload and download nested test folders containing an empty file, a photo, Unicode filenames and an existing conflict. Independently compare final hashes. Check a repeated run, token refresh, offline recovery, cancellation, cloud quota exhaustion, denied folder access, SD card removal, cross-cloud copy, two-way restoration and a scheduled run after reboot. Confirm destination-only content stays intact. Avoid important data until these checks pass.

See ROADMAP.md for the remaining product scope.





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

See the [preview privacy notice](PRIVACY.md) and [dependency inventory](DEPENDENCIES.md). The notice is a draft. Six Maven entries require license follow-up. Distribution review remains open.
