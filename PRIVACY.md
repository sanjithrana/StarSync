# StarSync 0.19.0 preview data handling

This preview is maintained by [sanjithrana](https://github.com/sanjithrana). For public questions use [project issues](https://github.com/sanjithrana/StarSync/issues). Never post private file names, personal data or credentials. The policy remains a draft pending SDK review and a private contact channel.

## 0.19.0 updates

Reviewed local pairs retain deleted path names and prior file hashes in the local baseline. Conflict copies can include a short hash in their names. Both copies remain readable wherever the original files are readable.

## 0.18.0 updates

Two-way review stores path names and SHA-256 values in the local pair baseline. Review screens and job summaries can expose file names. Recycled copies remain in the same storage volume. Keep the journal and hidden copies until recovery has been verified.

## 0.17.0 updates

Local mirror keeps previous file contents as hidden files on the destination. Its private journal records names, locations and hashes. These copies use storage and remain readable to software with folder access. The confirmation digest is held in local job data.


## 0.16.0 updates

Windows stores inactivity and minimize preferences locally. Dual backups write the same encrypted bytes to both selected locations. Compressed sizes can reveal patterns. Android displays counts of persisted storage grants and local archives. The storage chart uses filename extensions and reported lengths.

## 0.15.0 updates

Shared Android files can be grouped into one encrypted archive. File names and paths may appear in local history and exported reports. Android retains up to 100 job summaries per pair. Windows scheduled archives hold the secret in process memory while active. Hash reports and numbered copies are plaintext.

Android file actions and Windows Extract ZIP unpack an archive into a new Extract folder. The apps check paths, reject conflicting entries and check file CRCs. Limits are 10,000 entries, 32 path components and 512 MiB each for input and total expanded data. Interrupted or damaged archives may leave partial files. Treat the entire folder as incomplete after an error.

Windows cloud controls can lock after 1, 5 or 15 minutes without clicks or keyboard input in the cloud window. This optional timer defaults to off and waits for active tasks. Windows Hello unlocks the controls. Scheduled jobs continue and keys remain in memory. Disconnect to end the session. Android temporarily caches the compressed ZIP in private app storage and attempts removal after extraction. Extracted files remain readable in the chosen storage.

This draft describes the current project for testers. Publisher identity, a contact address, third-party SDK data practices and store declarations need review before publication.

## Files and accounts

StarSync reads files and folders you select. It can write copies, backups, temporary files and recovery data in approved destinations. A scheduled job can continue while its app controls are locked. Android uses system folder grants. Windows uses the permissions of the signed-in user or configured service account.

Connecting a provider lets StarSync exchange credentials, file contents and metadata with that provider. Provider consent screens describe requested access. Connected services, shared recipients and private hosts operate under their own retention arrangements. Disconnect locally and revoke consent with the provider to withdraw access. Previously created remote copies remain until separately removed.

Ordinary sync and ZIP export can expose readable filenames and contents to anyone with destination access. Encrypted .star archives and sealed block repositories protect contents using the configured passphrase. File sizes, timing, archive names and access patterns can remain visible. Store recovery materials separately.

## Local records

- Android uses Keystore-protected storage for saved provider configurations, scheduled vault passphrases and the photo index. Windows saved profiles use per-user DPAPI. Local preferences, tags, favorites, schedules, journal entries, recovery paths and text reports may disclose filenames or metadata.
- Offline photo indexing uses selected photos, OCR, labels, modification dates and a visual fingerprint. Clear the local index to remove those index records. The original images remain. A sensitive-text flag can be incorrect.
- Automation tokens let other apps request a configured backup. Protect the clipboard and restrict the token to trusted apps. Revoke it in the pair screen. An already running job may have written files.
- Files in the recycle bin remain in the source folder under a hidden name. Recovery creates a copy. Hidden copies still use space and other tools or backups may include them.
- Stop a vault schedule to remove its saved passphrase from the scheduler. The archives remain. Opt-in age cleanup only considers files created by the same schedule after a successful new backup.

## Sharing and retention

LAN discovery and wake requests send local network packets. A one-time archive link grants its holder access to the encrypted file. Share passphrases separately. Invited peers and apps chosen from the share sheet receive the data you send. Files received through a share intent are encrypted and stored locally after confirmation.

Export any archives you need before clearing app data or uninstalling. Clearing local data can remove credentials, keys, history and private snapshots. It cannot recall files already sent, remove independent cloud copies or erase copies held by other people.

## Publication checklist

Verify network behavior of the release builds and third-party components, account removal, runtime permissions, diagnostic data, retention practices and the accuracy of store disclosures. Add the publisher's verified support channel and publish an approved policy before public distribution.
