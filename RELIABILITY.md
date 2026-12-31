# StarSync 0.19.0 verification

## 0.19.0 updates

Android debug and release compilation passed. Debug lint reported 0 errors, 92 warnings and 4 hints. The dedicated local release APK verified using v2 and v3 signing. Windows packaging passed. Signing does not validate device behavior. No binary was uploaded with this source release.

The 40 JVM tests include baseline serialization, conflict sibling hashes, stale reappearance and changed-content recreation. DesktopCheck reopens persisted state and verifies both files in both folders. Live providers and physical Android behavior remain untested.

## 0.18.0 updates

The Android build passed 39 JVM tests and lint reported 0 errors, 92 warnings and 4 hints. The ARM64 debug APK verified using v2 signing, version code 19. Windows packaging and the bundled runtime tests passed. No new 100,000-file or multi-GiB stress run was performed.

The shared engine fixture covers first synchronization, a one-sided edit, deletion versus edit, refusal without an unchanged shared file and recycling after approval. Windows DesktopCheck reloads a persisted pair, applies a reviewed deletion and recovers the previous file. Physical storage, cloud accounts, interactive sliders and accessibility remain unverified.

## 0.17.0 updates

The 38 JVM tests include stale preview rejection, empty source refusal, local replacement, exclusions and recovery. Windows DesktopCheck verified a real directory mirror and recovery of an extra file. Android storage provider behavior, scheduled battery changes, interactive screens and real cloud accounts remain unverified.


## 0.16.0 updates

The ARM64 debug APK passed v2 verification with version code 17. All 37 JVM tests passed. Lint reported 0 errors, 89 warnings and 4 hints. The Windows build passed compressed vault recovery with byte comparison, replica equality, identical destination refusal, selective recovery, loopback transfers and simulated cloud checks. Historical stress tests were not repeated. ADB listed no attached device.

Run a manual compressed backup on each platform and recover on the other. Compare hashes including empty and incompressible files. Check older uncompressed archives. Test disk removal during the second copy, lock persistence across relaunch and WorkManager delays. These interactive checks remain open.

## 0.15.0 updates

A clean Android build passed all 36 JVM tests, including write pacing and shared filename handling. The debug APK passed v2 signature verification. Lint reported 0 errors, 89 warnings and 4 hints. Windows tests verified duplicate reporting and numbered file copies alongside archive and transfer checks. Interactive share grants, timer behavior across sleep, live providers and physical devices remain unverified. Prior stress runs are historical evidence.

# StarSync 0.14.0 verification

Final 0.14.0 checks passed in a separate source directory with 34 JVM tests, a debug APK build and Android lint reporting zero errors, 88 warnings and three hints. The APK passed v2 signature verification. Eight Go tests passed. Windows packaging passed including nested Unicode ZIP extraction and byte comparison. Review lint warnings before release. The inactivity timer and Android file picker still require interactive checks.

Android file actions and Windows Extract ZIP unpack an archive into a new Extract folder. The apps check paths, reject conflicting entries and check file CRCs. Limits are 10,000 entries, 32 path components and 512 MiB each for input and total expanded data. Interrupted or damaged archives may leave partial files. Treat the entire folder as incomplete after an error.

Windows cloud controls can lock after 1, 5 or 15 minutes without clicks or keyboard input in the cloud window. This optional timer defaults to off and waits for active tasks. Windows Hello unlocks the controls. Scheduled jobs continue and keys remain in memory. Disconnect to end the session.

The ARM64 debug APK identifies as 0.14.0, code 15, with a verified v2 signature. The local Windows cloud fixture exercised a missing secondary disk, checked that the cloud revision was saved and required an explicit partial failure. Archive tests selected a nested Unicode file and its parent separately, checked the bytes and excluded an unrelated file.

The loopback transfer test used the unchanged desktop transfer engine with a 128 MiB Java heap. It resumed upload at 3,187,736,576 bytes after a host restart and download at 3,154,124,800 bytes. All 3,221,225,595 bytes matched SHA-256 480f2b14a9b307b1fb5dc4832eab125c5ab90b8672a0640a47f1d2fda6bf1fbe.

Interactive Android storage grants, share flows, schedules, unlock prompts, Windows minimization and real provider operations remain unverified. These are local development packages. Use disposable test folders.

# StarSync 0.13.0 verification

The debug ARM64 APK passed signature verification with version code 14. All 28 JVM tests and 8 Go bridge tests passed. The Windows build exercised historical single-file recovery, retention, two-volume backup with simulated cloud, journal replay, live conflict checks, transfer restart and Wake-on-LAN packet construction. The Windows credential fixture checked named profile survival after forgetting the default and rejection of a malformed name.

No authorized phone was visible in ADB. Live OAuth, physical wake, reboot, unlock prompts, Android destination failures and interactive UI behavior remain unverified. Large stress tests were not rerun for this build.

# StarSync 0.12.0 verification

| Check | Evidence |
|---|---|
| Android | 28 JVM tests passed. Coverage includes path selection, set-aside recovery and a synthetic bulk rewrite that left the previous snapshot current. |
| Go bridge | Eight test groups passed. Windows DPAPI saved, reopened and removed a fake token under an isolated temporary account directory. Browser and provider tests used fixtures. |
| Windows packaged runtime | Verified selective recovery, Wake-on-LAN magic packet layout, encrypted storage, retention, recovery kit, two-volume recovery with simulated cloud, TLS, rollback and journal replay. |
| Artifacts | ARM64 version code 13, v2 debug signature, APK and Windows ZIP integrity, native helper comparisons, Windows JAR and service script comparisons passed. |
| Windows service | Status command returned Not installed. No service was registered or started. |

No authorized phone appeared in ADB. No real cloud credentials were used. Service boot behavior, tray interactions, live provider consent and refresh, real LAN discovery, successful hardware wake and user-present authentication remain unverified. The suspicious-change guard has synthetic coverage only. Older large-job measurements are historical.

[One consolidated validation and development checklist](REMAINING.md)

---

# StarSync 0.11.0 verification

- Android ARM64 version code 12 passed debug signature verification. All 26 JVM tests passed, including recovery kit decoding, altered kit rejection and quota refusal without writing during preview.
- The packaged Windows runtime passed encrypted backup and restore, retention, kit round trip, rollback, live delta, TLS and journal replay checks. A two-volume fixture used a temporary local source and secondary repository plus a simulated cloud. Recovery from the secondary matched the source byte for byte. Volume separation does not prove physical media independence.
- Windows reported Hello availability. User verification was not performed. No phone appeared in ADB. No live account, Android biometric prompt, unattended timer interval, reboot or real offsite restore was validated. Older stress results below are historical.

## Acceptance drill

Use disposable data and a dedicated removable drive. Save a kit separately from its recovery phrase. Schedule a backup, change the source, and verify both destinations after a complete interval. Test wrong credentials, cancelled biometric prompts and secondary removal. Restore independently to empty folders with the original source offline. Compare every file hash. Repeat for each provider. Exercise quota refusal and retention on test snapshots before enabling cleanup for important data.

---

# StarSync 0.10.0 verification

## Local release evidence

| Check | Result |
|---|---|
| Android JVM suite | 25 tests passed. This includes encrypted snapshot recovery, wrong-passphrase refusal, modified ciphertext rejection and preservation of a shared block while pruning four snapshots to two in a test store. |
| Interrupted undo | Reopened a journal after the first rename, finished the previous-version restore and resumed a pending batch after 205 unrelated events. |
| Go bridge | Seven top-level tests passed. They cover provider browser URL generation and cancellation, simulated cloud lists, upload and range recovery, guarded moves and cleanup boundaries. |
| Windows runtime | The packaged helper launched and rejected an unsupported provider. A simulated cloud pipeline backed up three revisions, retained two, restored a previous revision and reconstructed the expected local file. |
| Journal append recovery | Replayed an authenticated pending record over a truncated seven-byte journal tail. Verified the recovered record byte for byte. |
| Existing Windows checks | Vault, TLS, live delta updates, interrupted transfer resume, conflicts, job rollback and integrity checks passed. |
| Package checks | APK version code 11, ARM64 and debug v2 signature verified. Android bridge, Windows JAR and Windows cloud helper matched the tested artifacts. Both application archives passed integrity checks. |

The production cleanup option keeps ten snapshots. Shorter fixture policies exercise the same code path. No production folders were pruned. The tests used controlled interruptions and local fixtures. They do not prove durability through arbitrary power loss. No authorized Android phone was listed by ADB. No live provider session or physical-device restore was validated.

## Reproduce

Use the build prerequisites in README. Rebuild the Android Go bridge before Gradle when bridge sources change. Run Gradle before the Windows build because the shared Kotlin classes are packaged on both platforms.

~~~powershell
Push-Location bridge
go test -count=1 -v .
Pop-Location
powershell -NoProfile -File .\build-bridge.ps1
.\gradlew.bat testDebugUnitTest assembleDebug
.\build-desktop.ps1
~~~

## Physical validation still required

For each provider use a dedicated disposable folder and a separate offline copy. Record OS, device model, build, consent outcome and hashes without credentials. Confirm Google app visibility between clients before writing to a shared location.

1. Sign in, list the parent, create an encrypted backup and download it to a fresh folder. Compare every file hash.
2. Reopen on a second authorized device, try a wrong password, then recover with the correct one. Confirm ordinary backups and unrelated files are untouched.
3. With one writer and cleanup disabled, create twelve distinct snapshots sharing some blocks. After an independent restore, explicitly enable cleanup and back up again. Verify the newest ten and recover the oldest retained revision.
4. Interrupt during upload, manifest publication, cleanup and rollback. Restart and confirm the journal offers the correct recovery action. Verify retained files before resuming schedules.
5. Test network changes, revoked consent, token expiry, disk full, unavailable storage, reboot and low-memory operation.

Earlier evidence below belongs to older builds. The 100,000-file and multi-GiB stress checks have not been repeated on this release.

---

# StarSync 0.9.0 verification

| Check | Result |
|---|---|
| Android local JVM tests | 22 passed, zero failures |
| Delta repository fixture | A 4 MiB block followed by one byte produced two blocks. Editing the last byte uploaded one new block. The next download reused the unchanged local block without reading it from cloud again. |
| Version recovery | Earlier snapshot restored, version preview checked, stale commit refused, local edit retained and tampered block rejected |
| Android job fixture | A changed destination stopped the entire preflight. With matching data, rollback restored an update and moved a new file aside. |
| Go bridge | Six top-level tests passed. An in-memory provider simulated moving a published file aside. Invalid moves and wrong hashes were rejected. |
| Windows packaged runtime | Verified 205-row lookup, changed destination refusal, undo for received additions and replacements, journal integrity, delta sync and interrupted transfers |
| Release archives | Android version code 10 and ARM64 v2 debug signature verified. A fresh Go build matched the APK bridge byte for byte. Windows ZIP passed integrity checks and its JAR matched the tested build. |

The tests used local fixtures, a loopback host and simulated provider endpoints. No physical phone appeared in ADB. No real cloud account was changed. The 100,000-file and multi-GiB stress results further below are from 0.7.1. They do not establish performance of 0.9.0.

To repeat, run the Gradle and desktop build commands in README and the Go suite in bridge. For a physical test repeat the [cloud workflow](WHATS-NEW.md) for each account, disconnect during a block upload and manifest publication, and compare recovered hashes in a fresh local folder. Use disposable files.

---

# StarSync 0.8.0 verification

## Results from this build

| Check | Result | Scope |
|---|---|---|
| Android | 20 JVM tests passed | Includes verified update journal entries and no writes during preview |
| Go bridge | Six top-level tests passed | Upload interruptions simulated separately for Drive, Dropbox and OneDrive |
| Download recovery | Passed | In-memory range from byte 3, damaged prefix rejected, fresh retry successful |
| Private peer delta | Passed | Changed a single byte in a 4,718,601-byte file. Each direction sent 262,144 payload bytes plus protocol overhead. Both reconstructed files matched |
| Windows journal | Passed | Restore, redo, refusal after a later change and tamper detection ran on the packaged Java runtime |
| Build checks | Passed | Android version code 9, ARM64, v2 debug signature, native bridge byte comparison and Windows archive verification |

The upload fixtures interrupted the request after the first 5 MiB fragment, reloaded the saved session from disk and compared the combined bytes against the source. They exercise protocol handling with a mock HTTP transport. They do not establish live API compatibility. No physical Android device was visible through ADB. Cloud sign-in, network changes, provider quotas, token rotation and Android restore remain open.

Run the Android and Windows build commands below. Run the Go tests from bridge with the Go version in go.mod.

~~~powershell
go test -count=1 -v .
~~~

For each live account, test in a disposable nested folder. Interrupt a transfer larger than 20 MiB after an acknowledged fragment. Restart the app, retry with the same pair, check the final hash and verify that no duplicate final file appeared. Repeat in reverse, then edit the source during interruption and verify that stale data is rejected. Keep account tokens and upload URLs out of logs.

The stress results below are historical 0.7.1 evidence. These large tests were not repeated for 0.8.0.

---

# Reliability evidence for 0.7.1

## Transfer restart

The Windows loopback TLS test used a deterministic 3,221,225,595-byte payload and a 128 MiB JVM heap limit. The test interrupted the upload, closed and reopened TeamHost with the same state, then resumed at byte 3,187,736,576. It interrupted a download and verified that the retry began at the saved partial length of 3,154,124,800 bytes. Final SHA-256 matched the source.

    480f2b14a9b307b1fb5dc4832eab125c5ab90b8672a0640a47f1d2fda6bf1fbe

This exercises a host restart in the same process. Power loss, physical network changes, full disks and the 16 GiB ceiling remain untested.

## Android

All 19 local JVM tests passed. For local pairs, StarSync records a partial filename and uses its current length as the checkpoint. It rereads the source prefix before appending and verifies the complete file before publication. A mismatched prefix triggers a fresh staging file. Abandoned partials and previous versions can consume space. Test append and rename on each actual Android document provider. Rclone cloud jobs do not use these checkpoints.

To check isolation, configure two disjoint pairs with different filters and schedules. Enable two-way copying and Apply one-sided edits in only the first. Run once with matching files, edit each side separately between runs, then change both sides before a run. Check that separate edits propagate, conflicting versions remain intact and the second pair retains its own settings after restart. A missing file is copied back. Deletions are never mirrored.

## Physical OAuth checks

No authorized Android device appeared in ADB. All three sign-in flows remain unverified. For each provider use its configured OAuth client and a disposable account folder. Record phone model, OS, build and result without recording tokens or authorization codes.

| Provider | Browser consent and return | List, upload and download | Restart, refresh, revoke and reconnect |
|---|---|---|---|
| Google Drive | Pending | Pending | Pending |
| Dropbox | Pending | Pending | Pending |
| OneDrive | Pending | Pending | Pending |

Verify the downloaded hash, cancellation without a saved account and clear recovery after revocation. Simulated responses do not count toward these checks.

## Reproduce on Windows

Run from the project root with JDK 17 and the Android SDK. Allow at least 12 GiB of free storage. Run one stress test at a time.

~~~powershell
.\gradlew.bat testDebugUnitTest assembleDebug
.\build-desktop.ps1
javac -encoding UTF-8 -cp build/desktop -d build/desktop-tests desktop/DirectoryStress.java desktop/TransferStress.java
java -Xmx128m -cp "build/desktop;build/desktop-tests" io.nexora.sync.DirectoryStress
java -Xmx128m -cp "build/desktop;build/desktop-tests" io.nexora.sync.TransferStress
~~~

## Directory scan

PASS on Windows. DirectoryStress created 100,000 real files in one folder, ran DesktopLive.scan and verified the exact count and every SHA-256 against the expected contents with a 128 MiB JVM heap cap. This measures a single desktop scan. It does not establish Android performance or support for transferring 100,000 files through the Team catalog.

## 0.14.0 additional evidence

Guard fixtures showed that nine changed files can pass while ten ordinary edits in the same small dataset triggered a hold. Two .locked names passed and three triggered a hold. These thresholds allow both false negatives and false positives. The tests use harmless fixtures. They do not establish malware protection.

Windows checks exercised ZIP contents, partial backup outcomes, retained history and recovery. Android broadcast handling, background schedule execution, folder grants, OCR accuracy, pool scans and real provider moves still need device tests.

All 33 JVM tests and 8 Go bridge tests passed locally. Coverage includes guarded edits in both directions, simultaneous conflicts, recovery refusal for occupied paths, age-policy boundaries, historical folder selection and offline image filters. Scheduled wake and real Android background tasks remain open.

## Desktop stress evidence for 0.14.0

The unchanged desktop scan and transfer engines passed local tests with 128 MiB Java heaps. DirectoryStress created 100,000 real files and verified every SHA-256. TransferStress resumed both directions over loopback and verified 3,221,225,595 bytes. These tests ran against the existing local engine classes during development. They did not exercise the packaged UI, Android storage or external providers.
