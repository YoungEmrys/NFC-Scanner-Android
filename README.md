# NFC Scanner
Read-only Android NFC tag detector. Detects compatible NFC-A/B/F/V tags, vibrates on detection, and displays tag UID, reported technologies and readable NDEF payload.

GitHub Actions builds a debug APK on pushes to `main` or by manual workflow dispatch.

Limitations: this does not read every RFID frequency. UHF RFID generally requires a separate reader. A tag UID is not proof of vehicle identity or DVLA registration. The app does not write tags or connect to DVLA services.
