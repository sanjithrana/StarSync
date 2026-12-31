# StarSync production gates

## 0.19.0 updates

Test interrupted conflict copies and stale reappearance on both devices. Before direct publication verify the signing certificate, upgrade path, consent scopes, publisher contact, license terms and final asset hashes. Store declarations and paid Windows signing are outside this direct preview path.

## Accessibility acceptance plan

- Navigate setup, preview, cancellation, approval and recovery with TalkBack and Windows Narrator. Check names, roles, reading order and focus return.
- Use only the keyboard on Windows. Confirm Cancel is the default, all revisions can be selected and no focus trap occurs.
- Test large Android fonts, narrow screens and Windows display scaling at 200 percent. All proposed removals must remain readable.
- Check contrast, non-color conflict cues and announcement of errors. Record OS, device, settings, result and defects for each run.

These checks remain unexecuted. Test a disconnected volume with a partially readable tree before considering automatic deletion.

## 0.17.0 updates

Validate Android document-provider renames, cancellation, insufficient space and restoration after reboot. Test a changed destination after preview, an unreadable source and a low battery mid-transfer. Use disposable data.


## 0.16.0 updates

The ARM64 debug APK passed v2 verification with version code 17. All 37 JVM tests passed. Lint reported 0 errors, 89 warnings and 4 hints. The Windows build passed compressed vault recovery with byte comparison, replica equality, identical destination refusal, selective recovery, loopback transfers and simulated cloud checks. Historical stress tests were not repeated. ADB listed no attached device.

Run a manual compressed backup on each platform and recover on the other. Compare hashes including empty and incompressible files. Check older uncompressed archives. Test disk removal during the second copy, lock persistence across relaunch and WorkManager delays. These interactive checks remain open.

## 0.15.0 updates

A clean Android build passed all 36 JVM tests, including write pacing and shared filename handling. The debug APK passed v2 signature verification. Lint reported 0 errors, 89 warnings and 4 hints. Windows tests verified duplicate reporting and numbered file copies alongside archive and transfer checks. Interactive share grants, timer behavior across sleep, live providers and physical devices remain unverified. Prior stress runs are historical evidence.

Final 0.14.0 checks passed in a separate source directory with 34 JVM tests, a debug APK build and Android lint reporting zero errors, 88 warnings and three hints. The APK passed v2 signature verification. Eight Go tests passed. Windows packaging passed including nested Unicode ZIP extraction and byte comparison. Review lint warnings before release. The inactivity timer and Android file picker still require interactive checks.

Android file actions and Windows Extract ZIP unpack an archive into a new Extract folder. The apps check paths, reject conflicting entries and check file CRCs. Limits are 10,000 entries, 32 path components and 512 MiB each for input and total expanded data. Interrupted or damaged archives may leave partial files. Treat the entire folder as incomplete after an error.

Windows cloud controls can lock after 1, 5 or 15 minutes without clicks or keyboard input in the cloud window. This optional timer defaults to off and waits for active tasks. Windows Hello unlocks the controls. Scheduled jobs continue and keys remain in memory. Disconnect to end the session.

Verify the lock after each timeout, task completion, cancellation and reconnect. Try a corrupt ZIP, a duplicate name and a destination with insufficient space on each platform.

The following gates remain open for independent release validation.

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
- [x] Test large multi-GB transfers (local fixtures, see RELIABILITY.md)
- [ ] Test backup restoration on a new device
- [ ] Validate encryption and key recovery
- [ ] Test different Android manufacturers
- [ ] Validate cloud API limits and policies
- [ ] Review open-source licenses
- [ ] Complete privacy policy and Play Store declarations

## Additional 0.7 gates

- [ ] Start Windows before login and confirm the task, VPN and live folder recover after reboot.
- [ ] Test cellular access, VPN disconnection and resumption with actual paired Android devices.
- [ ] Validate simultaneous edits, rollback and storage exhaustion on physical devices.

## 0.7.1 preview evidence

- [x] Windows desktop scan with 100,000 files and all hashes checked
- [x] Windows Team TLS upload and download interrupted above 2 GiB and resumed with matching final hash
- [x] Android JVM suite, APK signature and Windows package checks
- [ ] Physical Google Drive, Dropbox and OneDrive OAuth checks
- [ ] Android local folder append, scheduled pair isolation and end-to-end large jobs

See [results, limits and reproduction steps](RELIABILITY.md). The production gates above still require independent validation.

## 0.8.0 preview

- [x] Simulated upload restart for each of the three providers
- [x] Range restart and damaged partial rejection against an in-memory remote
- [x] Windows packaged runtime tests for delta uploads, downloads, rollback, redo, stale versions and journal modification
- [ ] Real account interruption tests across token refresh, lost responses, session expiry and nested folders
- [ ] Android device tests for storage permission changes, journal restore, process death and low disk space
- [ ] Cross-device delta interruption and power loss between file renames

## 0.9.0 preview

- [x] In-memory block reuse in both directions, stale snapshot protection and corrupt block rejection
- [x] Simulated remote move with content checks
- [x] Android JVM and Windows incoming job preflight, new file retention and previous version recovery
- [ ] Physical Drive, Dropbox and OneDrive sign-in, session refresh, resume, block reuse and recovery
- [ ] Recovery from process death between publish, rename and journal writes
- [ ] Concurrent device writers, restricted permissions, storage exhaustion and low-memory phones
- [x] Repeat large transfer and directory stress tests against this build (local fixtures, see RELIABILITY.md)

## 0.10.0 preview

- [x] Encrypted backup, wrong passphrase, damaged ciphertext and shared-block retention fixtures
- [x] Three provider authorization flows exercised with local browser-launch and cancellation checks
- [x] Go cleanup refuses incorrect content hashes and paths outside the encrypted store
- [x] Windows packaged bridge startup, encrypted backup, version recovery and torn journal replay
- [x] Android JVM rollback reopening and pending recovery beyond 200 events
- [ ] Live Google Drive, Dropbox and OneDrive consent, token refresh, scope compatibility and cross-device restore
- [ ] Physical Android and Windows process kills and power interruptions at each rollback boundary
- [ ] Real retention tests against isolated provider folders with known hashes and a second copy
- [x] Rerun 100,000-file and multi-GiB tests on this build (local fixtures, see RELIABILITY.md)
- [ ] Independent format review, production signing and distribution compliance

## 0.11.0 release gates

- [ ] Android biometric enrollment, rejection, restart and manual lock on physical phones
- [ ] User-present Windows Hello approval, cancellation and disconnect
- [ ] Real Google Drive, Dropbox and OneDrive uploads and restore with quota and retention enabled
- [ ] Recover from kit on a second machine and verify all file hashes
- [ ] Test removable drive loss, full volume and long-running session timers
- [ ] Independent security review and production signing

## 0.12.0 release gates

- [ ] Validate install, service permissions, reboot, shutdown and removal on a dedicated Windows account
- [ ] Exercise tray and cloud session controls on a real Windows desktop
- [ ] Test provider token persistence, refresh, disconnect, forget and revocation with each real account
- [ ] Verify LAN discovery and wake on distinct physical devices and isolated networks
- [ ] Test recovery on physical media, real cloud moves and offline copies
- [x] Assess false alarms and missed threats with safe synthetic changes (local fixtures, see RELIABILITY.md)

## 0.13.0 release gates

The debug ARM64 APK passed signature verification with version code 14. All 28 JVM tests and 8 Go bridge tests passed. The Windows build exercised historical single-file recovery, retention, two-volume backup with simulated cloud, journal replay, live conflict checks, transfer restart and Wake-on-LAN packet construction. The Windows credential fixture checked named profile survival after forgetting the default and rejection of a malformed name.

No authorized phone was visible in ADB. Live OAuth, physical wake, reboot, unlock prompts, Android destination failures and interactive UI behavior remain unverified. Large stress tests were not rerun for this build.

## What still blocks release

| Area | What is needed |
|---|---|
| Device tests | Authorized ARM64 phone, removable storage, Hello and biometric interaction, a wake-capable LAN peer and a controlled Windows reboot |
| Cloud tests | Registered OAuth clients and consent with disposable Google Drive, Dropbox and OneDrive accounts. Exercise refresh, revocation, interrupted transfers and quota failures |
| Distribution | Release signing identities, privacy and store declarations, independent security review and release approval |
| Engineering | The unchecked features below still require implementation or validation. Credentials alone cannot complete them |

See [open items](REMAINING.md).

## 0.14.0 release checks

The ARM64 debug APK identifies as 0.14.0, code 15, with a verified v2 signature. The local Windows cloud fixture exercised a missing secondary disk, checked that the cloud revision was saved and required an explicit partial failure. Archive tests selected a nested Unicode file and its parent separately, checked the bytes and excluded an unrelated file.

The loopback transfer test used the unchanged desktop transfer engine with a 128 MiB Java heap. It resumed upload at 3,187,736,576 bytes after a host restart and download at 3,154,124,800 bytes. All 3,221,225,595 bytes matched SHA-256 480f2b14a9b307b1fb5dc4832eab125c5ab90b8672a0640a47f1d2fda6bf1fbe.

Interactive Android storage grants, share flows, schedules, unlock prompts, Windows minimization and real provider operations remain unverified. These are local development packages. Use disposable test folders.

Recheck controlled interruptions, permission revocation, second-volume removal, archive selection and both full and partial restore on real storage. Verify every selected path against the original. See [remaining work](REMAINING.md).

See the [preview privacy notice](PRIVACY.md) and [dependency inventory](DEPENDENCIES.md). The notice is a draft. Six Maven entries require license follow-up. Distribution review remains open.

## 0.14.0 additional evidence

Guard fixtures showed that nine changed files can pass while ten ordinary edits in the same small dataset triggered a hold. Two .locked names passed and three triggered a hold. These thresholds allow both false negatives and false positives. The tests use harmless fixtures. They do not establish malware protection.

Windows checks exercised ZIP contents, partial backup outcomes, retained history and recovery. Android broadcast handling, background schedule execution, folder grants, OCR accuracy, pool scans and real provider moves still need device tests.

All 33 JVM tests and 8 Go bridge tests passed locally. Coverage includes guarded edits in both directions, simultaneous conflicts, recovery refusal for occupied paths, age-policy boundaries, historical folder selection and offline image filters. Scheduled wake and real Android background tasks remain open.

## Desktop stress evidence for 0.14.0

The unchanged desktop scan and transfer engines passed local tests with 128 MiB Java heaps. DirectoryStress created 100,000 real files and verified every SHA-256. TransferStress resumed both directions over loopback and verified 3,221,225,595 bytes. These tests ran against the existing local engine classes during development. They did not exercise the packaged UI, Android storage or external providers.
