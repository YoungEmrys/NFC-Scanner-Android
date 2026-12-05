# NFC Scanner 1.3 — compatibility update

## What changed
- Removed the NFC Forum standard NDEF AID (`D2760000850101`) from the phone HCE service. This AID is shared by other applications and was causing service-selection conflicts on the tested Samsung device.
- Kept the private NFC Scanner HCE AID (`F0123456789001`) for NFC Scanner-to-NFC Scanner transfers. Both phones must have the app installed and sharing/reader mode active.
- Added QR sharing for messages, contact cards (vCard text), and website URLs. The receiver uses the phone camera or a QR reader; no NFC Scanner installation is required.
- Incremented version to 1.3.

## Compatibility notes
Android HCE emulates a contactless card, not a physical NFC tag. iPhone background NFC reading is not expected to discover this HCE service. QR is the cross-platform fallback. Contact QR parsing depends on the receiving camera/contacts application; if it does not recognize the vCard QR automatically, use a QR scanner that supports vCard or share the contact as text.

This build does not emulate a physical NFC Forum Type 4 tag and does not transfer photos or arbitrary files. For reliable tap-to-share to arbitrary phones, a physical writable NFC tag containing a standard NDEF record is the most interoperable NFC option.

## Build
GitHub Actions builds the Android APK. Stable in-place updates require the same application ID and permanent signing key for every release.
