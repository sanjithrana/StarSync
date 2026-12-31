# StarSync direct distribution

This preview uses existing equipment and local build tools. No purchase, cloud deployment or store submission was made. Use a dedicated StarSync repository. The public source repository is sanjithrana/StarSync. Keep local release files in a separate private directory.

## Local Android signing

Keep the signing identity outside the repository and retain a secure offline backup. If a release key already exists, use it. Do not replace an established signing identity. The debug and release signatures differ. Export and verify recoverable data before changing installations. Never publish a debug APK as a production update.

Place sign-android.ps1 beside StarSync-0.19.0-unsigned.apk. Run in PowerShell with a protected local destination. The script prompts locally for passwords. Use -CreateKey only for a new identity.

~~~powershell
.\sign-android.ps1 -KeyStore "$HOME\StarSync-release.p12" -KeyAlias starsync -CreateKey
~~~

For subsequent builds omit -CreateKey. Check the resulting certificate fingerprints and register the actual Android signing certificate for io.nexora.sync with the Google OAuth app. The release APK and its new checksum must replace any pre-signing hashes for public distribution.

## Owner handoff

1. Confirm a dedicated repository, source license, support contact and exactly which assets may be made public. Authenticate GitHub CLI locally. Never send keys or OAuth tokens in messages.
2. Test an ARM64 phone connected to ADB and the Windows ZIP in a separate Windows profile. Use a spare drive and disposable folders on each cloud account. Test consent, refresh, revocation, offline interruption, recovery, low disk space and multiple writers. Android requests the Drive scope. Review that scope and all network behavior before public disclosure.
3. Update PRIVACY.md with the verified publisher contact and actual data handling. Review bundled dependencies, Google components and runtime redistribution rights. Do not presume F-Droid eligibility or declare zero collection without evidence.
4. Publish only approved assets under a dedicated v0.19.0 release, including notices and checksums. Do not upload a keystore, private test data, unsigned APK, local configuration or the parent workspace. Confirm the Windows ZIP stays intact. Windows is unsigned and may show a publisher warning. Verify provenance independently before opening. A checksum on the same server alone cannot establish publisher identity.
5. The Pages ZIP contains a static preview. Set the approved release URL and support contact, review the policy and remove draft notices only after validation. Use a dedicated GitHub Pages source directory. Confirm the live links and download hashes from a clean browser.

## Live test record

Record the OS, app version, certificate fingerprint, provider, consent scopes, source hash, restored hash, interruption point, conflict outcome and retry status. Redact account identifiers. No phone, provider authorization, reboot or publication is implied by a fixture pass.
