# NFC Scanner

General-purpose Android NFC reader for compatible NFC-A, NFC-B, NFC-F and NFC-V tags/cards, NDEF records, ISO-DEP smart-card interfaces, and supported MIFARE technology metadata. It also retains the app's opt-in phone-to-phone Host Card Emulation (HCE) text-message demo.

## Reader capabilities
- Detects Android-exposed NFC technologies and displays available protocol metadata.
- Reads and decodes NDEF text, URI, Smart Poster and supported MIME records.
- Displays ISO-DEP interface information and performs only the app's own registered-AID selection when checking for its HCE message service.
- Displays safe, public MIFARE technology metadata; it does not authenticate to protected sectors or attempt key extraction.
- Keeps a local recent-scan history.

## Vehicle NFC access
Some vehicle key cards and phone-based vehicle access systems use NFC-A and/or ISO-DEP, but those labels do not prove that a scanned card is a vehicle key. The reader can report the NFC interface and publicly exposed metadata; it does not extract secure vehicle credentials, clone keys, emulate a vehicle key, or unlock a vehicle. Vehicle access compatibility requires the vehicle manufacturer's authorised key provisioning and security system. Some vehicles use BLE or UWB rather than NFC.

## Limitations
- Protected or proprietary card data may not be readable even when a card is detected.
- NFC UID values may be unavailable, randomised or non-unique; a UID is not proof of identity.
- This app does not write or format tags.
- UHF RFID generally requires separate hardware.
- Phone-to-phone HCE transfers the text and optional URL entered in the app, not arbitrary files or photos. Both phones need compatible NFC/HCE support for that feature.

GitHub Actions builds a debug APK on pushes to `main` or by manual workflow dispatch.
