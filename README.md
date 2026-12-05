# NFC Scanner — General Reader + Universal NDEF Sharing

## Included
- General NFC reader for NFC-A, NFC-B, NFC-F, NFC-V, ISO-DEP, NDEF, MIFARE Classic and Ultralight technology metadata.
- Existing NFC Scanner private phone-to-phone text protocol retained.
- Universal NFC sharing through NFC Forum Type 4 Tag NDEF emulation:
  - Plain text messages
  - Website URI records
  - vCard contact records (name, phone, email and organization)
- A standard NDEF reader can read the emulated Type 4 Tag without NFC Scanner installed, where the receiving phone supports the relevant NFC reader behavior and MIME type.
- vCard records are decoded into readable contact fields by NFC Scanner.
- Professional NFC contact-sharing launcher icon applied to all Android launcher densities.
- App version 1.2 (versionCode 3).

## Compatibility notes
The sender must support Android Host Card Emulation (HCE), have NFC enabled, keep the screen unlocked, and leave NFC sharing active. The receiving phone must support NFC Forum Type 4 NDEF reading. Android and iOS may handle a vCard MIME record differently; the operating system may display an import/open action, but automatic saving is not guaranteed. This feature does not transfer arbitrary files or photos.

## In-place app updates
The package/application ID remains `com.youngemrys.nfcscanner`. In-place updates also require every APK to be signed with the same private signing key. Earlier GitHub Actions debug builds may have used temporary runner-generated debug keys. Configure one permanent signing key before relying on updates. If the currently installed APK was signed with a different temporary key, one final uninstall/reinstall may be required to move to the permanent key; subsequent APKs signed with that key can be installed over the existing app without uninstalling.

### Create a permanent signing key in Termux (one time)
```bash
pkg install openjdk-17
mkdir -p ~/.android
keytool -genkeypair -v -keystore ~/nfcscanner-release.jks -alias nfcscanner -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 ~/nfcscanner-release.jks > ~/nfcscanner-release.jks.b64
```
Keep the keystore and passwords private and backed up. Do not commit the `.jks` file or passwords to GitHub.

Add these GitHub repository Actions secrets under Settings → Secrets and variables → Actions:
- `NFC_KEYSTORE_BASE64`: entire one-line contents of `~/nfcscanner-release.jks.b64`
- `NFC_KEYSTORE_PASSWORD`: keystore password
- `NFC_KEY_ALIAS`: `nfcscanner`
- `NFC_KEY_PASSWORD`: key password

After the secrets are configured, GitHub Actions builds a permanently signed release APK. Before the secrets exist, it produces a debug APK which is not suitable for reliable in-place updates across clean GitHub runners.
