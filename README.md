# NFC Scanner v1.5 – Received Content Actions

This update makes received phone-to-phone NFC content actionable:

- **Messages:** displays the received text and offers Android's share chooser so the user can select a compatible notes app or another destination. If a URL is present in the message, it also offers to open that URL in a browser.
- **Website links:** displays the link and offers to open it with an installed browser.
- **Contact cards (vCard):** parses name, phone, email and organization, displays the details, and offers Android's contact-create screen with the fields prefilled.

The existing HCE APDU protocol, AID, NFC reader, physical NDEF tag writer, QR sharing and launcher assets are retained. Version is incremented to 1.5.

The source ZIP is an overlay for the existing repository. Preserve `.git` and overlay the files; do not replace the repository directory.

Build verification: source-level update only; run the repository's GitHub Actions build before installing.
