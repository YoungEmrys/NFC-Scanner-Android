# NFC Scanner 1.4 — Physical NDEF Tag Writing

## New feature
- Adds **WRITE TO PHYSICAL NFC TAG** using Android Reader Mode and the Android `Ndef` / `NdefFormatable` APIs.
- Uses the currently selected share type and its entered content: plain text (with optional URL record), vCard contact, or website URI.
- Writes to existing writable NDEF tags after checking read-only status and available capacity.
- Attempts to format tags that expose `NdefFormatable` but do not yet contain an NDEF format.
- Shows a clear success/failure result and returns to normal read mode after one write attempt.
- Cancels active HCE sharing before entering tag-writing mode, preventing reader/emulation mode overlap.

## Preserved features
- General NFC-A/B/F/V and ISO-DEP reader.
- Existing private NFC Scanner HCE AID and phone-to-phone APDU protocol.
- Message/contact/website HCE sharing and QR sharing.
- Existing scan history, vehicle-card technology diagnostics and launcher icon.
- No change to the HCE AID or APDU protocol.

## Hardware and compatibility
- Requires a physical writable NFC tag supported by Android's NDEF stack. NTAG213/215/216 are suitable common test tags.
- A tag must have enough capacity for the selected NDEF message. Contact cards take more space than short URLs.
- Some tags are locked, proprietary, password-protected or unsupported; the app reports a write failure rather than bypassing protection.
- A phone emulating HCE is not a physical writable tag. This feature writes to physical tags only.
- iPhone and Android phones can generally read standard NDEF URI tags; contact MIME handling varies by operating system and app. Website URI tags are the best first interoperability test.

## Version
- versionCode: 5
- versionName: 1.4

## Build
GitHub Actions builds the APK. Stable in-place updates require the same application ID (`com.youngemrys.nfcscanner`) and the same permanent signing key used for the installed app.
