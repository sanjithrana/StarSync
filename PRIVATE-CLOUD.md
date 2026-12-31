# StarSync private cloud · Quick start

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

On Windows, choose a provider and use Sign in and save. Enter a profile name of up to 32 letters, digits or underscores. Names ignore case. A blank name selects the original account. Use the same name to reconnect or forget it. Saving again replaces that profile. Only one account is active per connection.

On Android open Cloud versions and select a revision. On Windows select a revision and Browse files. Search by part of a path, choose one file and select an empty destination. Publishing a revision changes the shared repository for all readers. Pause other writers before publishing. These controls apply to block repositories. Standalone .star archives now support file and folder recovery from the main recovery screen.

Use two test devices on the same trusted private network. The Windows computer holds the files and must stay awake with StarSync running. No external storage account is necessary.

## 1. Start Windows hosting

1. Extract the entire StarSync-Windows-0.19.0.zip archive. Run StarSync/StarSync.exe with its app and runtime folders in place.
2. Select Open private cloud & team workspace. Choose the private IPv4 address for the network your phone uses. Click Start host. First launch creates a host certificate. Allow access only on your trusted private network if Windows asks.
3. Select Add storage and choose a writable folder. Add a second folder on another disk if available. The app creates a StarSync-Objects subdirectory. Upload a small test file using Upload.
4. The host uses TCP port 43746. Do not forward it through a router or expose this preview to the internet. A guest Wi-Fi network can block peer connections.

## 2. Pair an Android phone

1. On Windows select Invite device. Choose Viewer for read-only access or Contributor for uploads and comments.
2. Keep the invitation window open. In StarSync on Android open Team. Enter a recognizable name, then tap Scan QR and photograph the displayed code. Alternatively paste the invitation privately. Tap Pair.
3. Check the role on the phone and the device list on Windows. Close the invitation window. Do not post invitations publicly. The first person to redeem the invitation gets the selected access.
4. Disconnect and tap Connect on the saved device to verify persistence. If the PC address changes, return to the original private address or issue a new invitation and revoke the old pairing.

## 3. Join from another Windows computer

Choose Join team, paste the private invitation, enter a name and choose a local pairing passphrase with at least 12 characters. Keep it in a safe place. Reconnect uses the saved .pair file and that passphrase. If lost, revoke the pairing at the host and pair again.

## 4. Collaborate

Click Search / refresh on Windows or Refresh on Android. Select the test file and download it. A contributor can add a comment. Uploading a second file under the same name creates an independent item. Use the owner and timestamp to distinguish copies.

To share searchable image metadata from Android, choose a file, request offline suggestions and review the extracted text. Remove sensitive details before uploading. Use Tools → Offline AI search for a private local index instead.

Host owners can revoke a saved device under Devices / revoke. Android Forget clears the local credential only. Revocation cannot erase previously downloaded files or recall an in-progress transfer. Close hosting to disconnect everyone.

## 5. Preserve and protect the host

- Windows stores the membership settings, certificate, catalog, paths and saved guest connections under %LOCALAPPDATA%\StarSync\PrivateCloud. Keep the entire directory private. The certificate key store and its local password are on the same computer.
- Stored objects use internal identifiers and .blob names. Leave the catalog and storage directories together. Stop hosting before backing up the profile and all configured StarSync-Objects directories. Restoring a profile may restore older credentials and grants. Review every member after recovery.
- Use dedicated storage accessible only to the host owner. Do not point hosting at another person's writable folder. Unavailable storage can prevent downloads. New uploads use eligible available storage.
- Team uploads are separate from the vault. Use a .star snapshot for confidential material and share its passphrase separately. Preserve independent copies.
- Interactive hosting is manual. Closing the workspace, quitting StarSync or sleeping the PC makes it unavailable. Use the optional startup task below for background hosting.



## 6. Access over the internet

Install and configure a private VPN on the host and authorized clients. For example, Tailscale supplies [private overlay addresses](https://tailscale.com/docs/concepts/tailscale-ip-addresses). StarSync neither installs nor operates the VPN. Choose the actual VPN adapter, since a 100.x address alone does not establish a trusted VPN.

1. Connect both devices to your private network. Limit VPN and firewall access to authorized clients and TCP 43746. Do not expose the port publicly.
2. In Windows choose the VPN IPv4 address in the host selector, start hosting and pair clients using a new invite for that address. A host binds one address at a time.
3. Test from a different internet connection, for example a phone with Wi-Fi disabled and the VPN connected. Confirm that listing and a test download work.
4. For startup hosting the VPN must work before sign-in. For Tailscale see [unattended mode](https://tailscale.com/docs/how-to/run-unattended). If it is disconnected the host waits for the configured address.

## 7. Start at Windows boot

Use a permanent installation folder that other users cannot modify. In the interactive host, set up storage and invitations, choose Prepare always-on, then choose whether to share a dedicated live folder. No selects hosting only. Stop the interactive host. In elevated PowerShell under the same Windows account, open the extracted folder containing StarSync.exe and run:

    .\Hosting.ps1 -Action Install
    .\Hosting.ps1 -Action Status

This registers a per-user startup task with limited privileges and S4U logon, then starts it. Use local storage. Network shares and encrypted user-profile resources may be unavailable. Check that the heartbeat advances about every 15 seconds and that the reported address is correct. Check again after reboot. Live status can show a previous session, so check the timestamp. If the selected folder was unavailable, reconnect it and restart hosting.

For administration, pause the task before starting the interactive host. Stop the interactive host before resuming. The profile lock prevents simultaneous hosts.

    .\Hosting.ps1 -Action Pause
    .\Hosting.ps1 -Action Resume

Before moving the installation or switching versions, unregister the task. This leaves the profile and stored files in place.

    .\Hosting.ps1 -Action Remove

## 8. Live folders and retries

Select Live folder on a connected Windows client or Start two-way live sync on Android under Team. Use contributor access. Keep the team view open for interactive sessions. Live revisions are separate from ordinary team uploads. See [behavior, recovery and limits](WHATS-NEW.md). If a manual download is interrupted, select the same shared item again and save to a new file. For a manual upload, choose the same unchanged file with the same name. Android may need to restage the local source before the network transfer resumes.

Team transfers and live sync support files up to 16 GiB. See [reliability tests](RELIABILITY.md) for tested sizes.

## 9. Updating live folders

Stop the old host and upgrade both ends to 0.14.0 before editing shared files. Older hosts cannot handle the new block protocol. Keep the existing profile and storage folders. If using the boot task, follow the removal and registration steps above to point it to the new installation.

For edits larger than 256 KiB, the receiver compares fixed-size blocks with the sender. New files transfer in full. The host keeps full revisions, so reduced network traffic does not reduce its storage requirement. Stop interactive and background sync before using Journal to restore a local revision. Restarting sync can publish the restored version to contributors.

## 10. Undo incoming live files

Stop interactive live sync and any background sync using the same folder. Open Journal and select an event from the desired cycle. Compare the short job ID and time. Choose Undo received job to check all its incoming files, restore earlier local copies and move new arrivals to hidden .previous files. A changed or missing destination stops preflight. The host retains its published versions and the next cycle may restore incoming files again. Changes already sent to team members are outside this action. The Android Transfer journal also groups incoming live changes by cycle.

The Windows client connects to private hosts. The main Windows window also offers direct encrypted Google Drive, Dropbox and OneDrive backups separately from the private host. See [Cloud block sync](WHATS-NEW.md).

## 11. Resume an interrupted rollback

Pause live jobs and the background host. Reopen Journal. Look for Resume job or Undo pending above the recent activity. Select that entry and choose Undo received job to validate and continue. On Android use Transfer journal → Resume undo. Inspect the result before restarting sync. A changed destination, missing recovery copy or invalid journal should be investigated before any further writes.

This covers journaled rollback operations. Private team files remain readable by the host. Provider backup encryption does not change how private-host storage works.

## Windows cloud schedule

The cloud backup timer runs independently of the Team hosting task. It needs the interactive cloud window and does not resume after reboot. The Windows Hello lock covers the cloud controls only. Keep your second backup on a separate physical drive. See [the 0.14.0 guide](WHATS-NEW.md).

## 12. Optional Windows host service

Choose either the older scheduled host task or the service. Stop the interactive host and remove the older task before enabling the service. Prepare background hosting in the Windows workspace first. Keep the extracted folder in a permanent location with write access limited to the intended administrator. Use the same prepared Windows account. Service logon permission and a Windows account password are required. Do not place the password in a script.

From elevated PowerShell in the extracted StarSync directory use these commands for setup and verification.

~~~powershell
.\Service.ps1 -Action Install
.\Service.ps1 -Action Start
.\Service.ps1 -Action Status
Get-Content "$env:LOCALAPPDATA\StarSync\PrivateCloud\hosting-status.txt"
~~~

Check that the heartbeat advances and verify access with a paired client. Stop the service before hosting interactively. Before moving or upgrading, use the old installation to remove the registration.

~~~powershell
.\Service.ps1 -Action Stop
.\Service.ps1 -Action Remove
~~~

The host service starts automatically after installation on subsequent Windows boots. It launches the bundled Java host and optional configured live folder. Cloud provider timers still require a signed-in desktop window. Service startup and restart behavior require testing under your service account.

Discovery uses IPv4 broadcast UDP 43747 on private LAN interfaces. Wake requests use UDP 9. The private host uses TCP 43746. No firewall changes are made automatically. Restrict inbound access to trusted networks. Discovery is separate from authorization. Do not forward discovery or wake ports to the public internet. Guest Wi-Fi, network isolation, VPNs and power settings can prevent operation.

## 0.14.0 recovery and scheduling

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

