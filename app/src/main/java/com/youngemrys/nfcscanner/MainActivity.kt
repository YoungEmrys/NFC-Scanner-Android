package com.youngemrys.nfcscanner

import android.app.Activity
import android.app.AlertDialog
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.util.Base64
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.NdefFormatable
import android.os.Bundle
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.provider.ContactsContract
import android.net.Uri
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private var adapter: NfcAdapter? = null
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var receivedActions: LinearLayout
    private lateinit var history: TextView
    private lateinit var titleInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var nameInput: EditText
    private lateinit var phoneInput: EditText
    private lateinit var emailInput: EditText
    private lateinit var organizationInput: EditText
    private lateinit var shareType: Spinner
    private lateinit var messageFields: LinearLayout
    private lateinit var contactFields: LinearLayout
    private lateinit var shareButton: Button
    private lateinit var qrButton: Button
    private lateinit var writeTagButton: Button
    @Volatile private var writingTag = false
    private lateinit var settingsButton: Button
    private val prefs by lazy { getSharedPreferences("scan_history", Context.MODE_PRIVATE) }
    private val sharePrefs by lazy { getSharedPreferences("hce_share", Context.MODE_PRIVATE) }
    private var sharing = false

    companion object {
        private val AID = byteArrayOf(0xF0.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte(), 0x01)
        private val SELECT_APDU = byteArrayOf(
            0x00, 0xA4.toByte(), 0x04, 0x00, 0x07,
            0xF0.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte(), 0x01, 0x00
        )
        private const val CHUNK_SIZE = 200
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = NfcAdapter.getDefaultAdapter(this)
        sharing = sharePrefs.getBoolean("active", false)

        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(28))
            setBackgroundColor(0xFFF3F6FA.toInt())
        }
        scroll.addView(page)

        page.addView(text("NFC Scanner", 28f, 0xFF10243A.toInt(), true))
        page.addView(text("Read compatible NFC tags, cards, access credentials and exchange messages between Android phones.", 14f, 0xFF64748B.toInt()), params(4))

        val readPanel = card()
        readPanel.addView(text("READ MODE", 12f, 0xFF1684D8.toInt(), true))
        status = text("Checking NFC…", 19f, 0xFF10243A.toInt(), true)
        readPanel.addView(status, params(8))
        readPanel.addView(text("General reader: scan compatible NFC tags, cards, access tokens and phones. Keep sharing turned off to scan. Vehicle key cards may be detected, but protected car-key credentials cannot normally be read.", 14f, 0xFF64748B.toInt()), params(8))
        page.addView(readPanel, params(18))

        val sharePanel = card()
        sharePanel.addView(text("UNIVERSAL NFC SHARING", 12f, 0xFF1684D8.toInt(), true))
        sharePanel.addView(text("Choose what to share. Compatible phones can read standard NDEF data without installing this app.", 13f, 0xFF64748B.toInt()), params(6))
        shareType = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Message", "Contact card", "Website"))
            setSelection(sharePrefs.getInt("share_type", 0).coerceIn(0, 2))
        }
        sharePanel.addView(shareType, params(8))
        messageFields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleInput = EditText(this).apply {
            hint = "Message title"; setSingleLine(true)
            setText(sharePrefs.getString("title", "Hello from NFC"))
        }
        messageFields.addView(titleInput, params(4))
        messageInput = EditText(this).apply {
            hint = "Write your message"; minLines = 3; gravity = Gravity.TOP
            setText(sharePrefs.getString("message", "This message was transferred using NFC."))
        }
        messageFields.addView(messageInput, params(4))
        messageFields.addView(text("Optional website URL", 12f, 0xFF64748B.toInt()), params(4))
        urlInput = EditText(this).apply {
            hint = "https://example.com"; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(sharePrefs.getString("url", ""))
        }
        messageFields.addView(urlInput, params(4))
        sharePanel.addView(messageFields, params(4))

        contactFields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        nameInput = EditText(this).apply { hint = "Full name"; setSingleLine(true); setText(sharePrefs.getString("contact_name", "")) }
        phoneInput = EditText(this).apply { hint = "Phone number"; setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_PHONE; setText(sharePrefs.getString("contact_phone", "")) }
        emailInput = EditText(this).apply { hint = "Email address"; setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS; setText(sharePrefs.getString("contact_email", "")) }
        organizationInput = EditText(this).apply { hint = "Organization (optional)"; setSingleLine(true); setText(sharePrefs.getString("contact_org", "")) }
        contactFields.addView(nameInput, params(4)); contactFields.addView(phoneInput, params(4))
        contactFields.addView(emailInput, params(4)); contactFields.addView(organizationInput, params(4))
        sharePanel.addView(contactFields, params(4))
        contactFields.visibility = if (shareType.selectedItemPosition == 1) View.VISIBLE else View.GONE
        messageFields.visibility = if (shareType.selectedItemPosition == 1) View.GONE else View.VISIBLE
        titleInput.visibility = if (shareType.selectedItemPosition == 2) View.GONE else View.VISIBLE
        messageInput.visibility = if (shareType.selectedItemPosition == 2) View.GONE else View.VISIBLE
        urlInput.visibility = if (shareType.selectedItemPosition == 1) View.GONE else View.VISIBLE
        shareType.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                contactFields.visibility = if (position == 1) View.VISIBLE else View.GONE
                messageFields.visibility = if (position == 1) View.GONE else View.VISIBLE
                titleInput.visibility = if (position == 2) View.GONE else View.VISIBLE
                messageInput.visibility = if (position == 2) View.GONE else View.VISIBLE
                urlInput.visibility = if (position == 1) View.GONE else View.VISIBLE
            }
        }
        shareButton = Button(this).apply {
            setOnClickListener { toggleSharing() }
        }
        sharePanel.addView(shareButton, params(12))
        qrButton = Button(this).apply { text = "SHOW SHARE QR CODE"; isEnabled = false; setOnClickListener { showShareQr() } }
        sharePanel.addView(qrButton, params(6))
        writeTagButton = Button(this).apply {
            text = "WRITE TO PHYSICAL NFC TAG"
            setOnClickListener { toggleTagWriting() }
        }
        sharePanel.addView(writeTagButton, params(6))
        sharePanel.addView(text("Write standard NDEF information to a compatible writable NFC tag. The receiving phone does not need NFC Scanner. Writing requires a physical NFC tag; phone-to-phone HCE is separate.", 12f, 0xFF64748B.toInt()), params(6))
        sharePanel.addView(text("For direct NFC transfer, both phones need NFC Scanner. For phones without the app, use the QR code. iPhone camera can scan website QR codes; contact-card QR handling depends on the camera/contact app.", 12f, 0xFF64748B.toInt()), params(8))
        page.addView(sharePanel, params(18))

        settingsButton = Button(this).apply {
            text = "NFC settings"
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
        }
        page.addView(settingsButton, params(12))

        page.addView(text("LATEST SCAN", 12f, 0xFF64748B.toInt(), true), params(22))
        details = text("No tag scanned yet.", 14f, 0xFF334155.toInt())
        details.setPadding(dp(15), dp(15), dp(15), dp(15))
        details.setBackgroundColor(-1)
        page.addView(details, params(8))
        receivedActions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        page.addView(receivedActions, params(8))

        page.addView(text("RECENT SCANS", 12f, 0xFF64748B.toInt(), true), params(22))
        history = text(prefs.getString("items", "No scan history yet.") ?: "No scan history yet.", 14f, 0xFF334155.toInt())
        history.setPadding(dp(15), dp(15), dp(15), dp(15))
        history.setBackgroundColor(-1)
        page.addView(history, params(8))

        page.addView(text("Compatibility note: Android phone-to-phone HCE is a private NFC Scanner protocol. It is not a physical NDEF tag and is not universally readable by iPhones. QR is the cross-platform fallback. Photos and arbitrary files are not transferred.", 12f, 0xFF64748B.toInt()), params(18))
        setContentView(scroll)
        updateShareButton()
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        updateReaderMode()
    }

    override fun onPause() {
        try { adapter?.disableReaderMode(this) } catch (_: Exception) {}
        super.onPause()
    }

    private fun updateReaderMode() {
        val nfc = adapter ?: return
        try {
            nfc.disableReaderMode(this)
            if ((!sharing || writingTag) && nfc.isEnabled) {
                val flags = NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_NFC_F or
                    NfcAdapter.FLAG_READER_NFC_V or
                    NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
                nfc.enableReaderMode(this, this, flags, null)
            }
        } catch (_: Exception) {
            status.text = "Unable to start NFC reader mode"
        }
    }

    private fun refreshStatus() {
        status.text = when {
            adapter == null -> "NFC hardware not found"
            adapter?.isEnabled == false -> "NFC is turned off"
            sharing -> "SHARING ACTIVE — touch another phone"
            writingTag -> "TAG WRITING READY — touch a writable NFC tag"
            else -> "READY — scan an NFC tag, card or compatible device"
        }
        settingsButton.isEnabled = adapter != null
    }

    private fun toggleTagWriting() {
        if (adapter == null || adapter?.isEnabled != true) {
            Toast.makeText(this, "Turn on NFC first.", Toast.LENGTH_LONG).show()
            return
        }
        if (writingTag) {
            writingTag = false
            writeTagButton.text = "WRITE TO PHYSICAL NFC TAG"
            refreshStatus()
            updateReaderMode()
            Toast.makeText(this, "Tag writing cancelled.", Toast.LENGTH_SHORT).show()
            return
        }
        if (sharing) {
            sharing = false
            sharePrefs.edit().putBoolean("active", false).apply()
            updateShareButton()
        }
        val message = buildShareNdefMessage() ?: return
        sharePrefs.edit().putString("tag_write_ndef", Base64.encodeToString(message.toByteArray(), Base64.NO_WRAP)).apply()
        writingTag = true
        writeTagButton.text = "CANCEL TAG WRITING"
        refreshStatus()
        updateReaderMode()
        Toast.makeText(this, "Ready. Hold the back of this phone against a writable NFC tag.", Toast.LENGTH_LONG).show()
    }

    private fun buildShareNdefMessage(): NdefMessage? {
        val type = shareType.selectedItemPosition
        val title = titleInput.text.toString().trim()
        val message = messageInput.text.toString().trim()
        val url = urlInput.text.toString().trim()
        val name = nameInput.text.toString().trim()
        val phone = phoneInput.text.toString().trim()
        val email = emailInput.text.toString().trim()
        val org = organizationInput.text.toString().trim()
        val records = when (type) {
            1 -> {
                if (name.isBlank() || (phone.isBlank() && email.isBlank())) {
                    Toast.makeText(this, "Enter a name and at least a phone number or email.", Toast.LENGTH_LONG).show(); return null
                }
                val vcard = buildString {
                    append("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:").append(vcardEscape(name)).append("\r\n")
                    if (phone.isNotBlank()) append("TEL;TYPE=CELL:").append(vcardEscape(phone)).append("\r\n")
                    if (email.isNotBlank()) append("EMAIL:").append(vcardEscape(email)).append("\r\n")
                    if (org.isNotBlank()) append("ORG:").append(vcardEscape(org)).append("\r\n")
                    append("END:VCARD\r\n")
                }
                listOf(NdefRecord.createMime("text/vcard", vcard.toByteArray(Charsets.UTF_8)))
            }
            2 -> {
                if (!(url.startsWith("https://", true) || url.startsWith("http://", true))) {
                    Toast.makeText(this, "Enter a valid http:// or https:// website URL.", Toast.LENGTH_LONG).show(); return null
                }
                listOf(NdefRecord.createUri(url))
            }
            else -> {
                if (message.isBlank() && url.isBlank()) {
                    Toast.makeText(this, "Enter a message or website URL first.", Toast.LENGTH_LONG).show(); return null
                }
                val textContent = buildString { if (title.isNotBlank()) append(title).append("\n\n"); append(message) }.trim()
                mutableListOf<NdefRecord>().apply {
                    if (textContent.isNotBlank()) add(NdefRecord.createTextRecord("en", textContent))
                    if (url.startsWith("https://", true) || url.startsWith("http://", true)) add(NdefRecord.createUri(url))
                }
            }
        }
        return try { NdefMessage(records.toTypedArray()) } catch (e: Exception) {
            Toast.makeText(this, "Could not prepare NDEF data: ${e.message}", Toast.LENGTH_LONG).show(); null
        }
    }

    private fun toggleSharing() {
        if (writingTag) {
            Toast.makeText(this, "Cancel tag writing before activating phone sharing.", Toast.LENGTH_SHORT).show()
            return
        }
        if (adapter == null) {
            Toast.makeText(this, "This phone does not have NFC hardware.", Toast.LENGTH_LONG).show()
            return
        }
        if (adapter?.isEnabled != true) {
            Toast.makeText(this, "Turn on NFC first.", Toast.LENGTH_LONG).show()
            return
        }
        if (!sharing) {
            val type = shareType.selectedItemPosition
            val title = titleInput.text.toString().trim()
            val message = messageInput.text.toString().trim()
            val url = urlInput.text.toString().trim()
            val name = nameInput.text.toString().trim()
            val phone = phoneInput.text.toString().trim()
            val email = emailInput.text.toString().trim()
            val org = organizationInput.text.toString().trim()
            val ndefRecords = when (type) {
                1 -> {
                    if (name.isBlank() || (phone.isBlank() && email.isBlank())) {
                        Toast.makeText(this, "Enter a name and at least a phone number or email.", Toast.LENGTH_LONG).show()
                        return
                    }
                    val vcard = buildString {
                        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
                        append("FN:").append(vcardEscape(name)).append("\r\n")
                        if (phone.isNotBlank()) append("TEL;TYPE=CELL:").append(vcardEscape(phone)).append("\r\n")
                        if (email.isNotBlank()) append("EMAIL:").append(vcardEscape(email)).append("\r\n")
                        if (org.isNotBlank()) append("ORG:").append(vcardEscape(org)).append("\r\n")
                        append("END:VCARD\r\n")
                    }
                    sharePrefs.edit().putString("contact_name", name).putString("contact_phone", phone)
                        .putString("contact_email", email).putString("contact_org", org).apply()
                    sharePrefs.edit().putString("qr_payload", vcard).apply()
                    listOf(NdefRecord.createMime("text/vcard", vcard.toByteArray(Charsets.UTF_8)))
                }
                2 -> {
                    if (url.isBlank() || !(url.startsWith("https://", true) || url.startsWith("http://", true))) {
                        Toast.makeText(this, "Enter a valid http:// or https:// website URL.", Toast.LENGTH_LONG).show()
                        return
                    }
                    sharePrefs.edit().putString("qr_payload", url).apply()
                    listOf(NdefRecord.createUri(url))
                }
                else -> {
                    if (message.isBlank() && url.isBlank()) {
                        Toast.makeText(this, "Enter a message or website URL first.", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val textContent = buildString {
                        if (title.isNotBlank()) append(title).append("\n\n")
                        append(message)
                    }.trim()
                    val records = mutableListOf<NdefRecord>()
                    if (textContent.isNotBlank()) records.add(NdefRecord.createTextRecord("en", textContent))
                    if (url.isNotBlank() && (url.startsWith("https://", true) || url.startsWith("http://", true))) records.add(NdefRecord.createUri(url))
                    sharePrefs.edit().putString("qr_payload", if (url.startsWith("https://", true) || url.startsWith("http://", true)) url else textContent).apply()
                    records
                }
            }
            val ndefBytes = NdefMessage(ndefRecords.toTypedArray()).toByteArray()
            val payload = when (type) {
                1 -> String(ndefRecords[0].payload, Charsets.UTF_8)
                2 -> url
                else -> buildString {
                    if (title.isNotBlank()) append("Title: ").append(title).append("\n\n")
                    append(message)
                    if (url.isNotBlank()) append("\n\nWebsite: ").append(url)
                }
            }
            sharePrefs.edit()
                .putInt("share_type", type)
                .putString("title", title).putString("message", message).putString("url", url)
                .putString("payload", payload)
                .putString("ndef_message", Base64.encodeToString(ndefBytes, Base64.NO_WRAP))
                .putBoolean("active", true).apply()
            sharing = true
        } else {
            sharing = false
            sharePrefs.edit().putBoolean("active", false).apply()
        }
        updateShareButton()
        refreshStatus()
        updateReaderMode()
        Toast.makeText(this, if (sharing) "NFC sharing is active. Touch the phones together." else "NFC sharing stopped.", Toast.LENGTH_LONG).show()
    }

    private fun showShareQr() {
        val content = sharePrefs.getString("qr_payload", null)?.trim().orEmpty()
        if (content.isBlank()) {
            Toast.makeText(this, "Activate sharing first.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 900, 900, hints)
            val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                bitmap.setPixel(x, y, if (matrix[x, y]) 0xFF10243A.toInt() else 0xFFFFFFFF.toInt())
            }
            val image = ImageView(this).apply {
                setImageBitmap(bitmap)
                adjustViewBounds = true
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(image, LinearLayout.LayoutParams(-1, -2))
                addView(text("Scan this code with the other phone's camera. Keep this screen open.", 14f, 0xFF334155.toInt()), params(8))
            }
            AlertDialog.Builder(this)
                .setTitle("NFC Scanner · Share QR")
                .setView(wrapper)
                .setPositiveButton("Done", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not create QR code: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun vcardEscape(value: String): String = value.replace("\\", "\\\\")
        .replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    private fun updateShareButton() {
        if (!::shareButton.isInitialized) return
        shareButton.text = if (sharing) "STOP NFC SHARING" else "ACTIVATE NFC SHARING"
        if (::qrButton.isInitialized) qrButton.isEnabled = sharing && !sharePrefs.getString("qr_payload", "").isNullOrBlank()
    }

    override fun onTagDiscovered(tag: Tag) {
        if (writingTag) {
            writeNdefToTag(tag)
            return
        }
        val peerResult = tryReadPeer(tag)
        if (peerResult != null) {
            showReceivedContent(peerResult)
            return
        }
        val report = buildString {
            appendLine("GENERAL NFC SCAN")
            appendLine("Scanned: ${timestamp()}")
            appendLine("Tag / card ID: ${tag.id.toHex().ifBlank { "Not exposed by this device" }}")
            appendLine("\nDETECTED TECHNOLOGIES")
            tag.techList.map { it.substringAfterLast('.') }.distinct().forEach { appendLine("• $it") }
            appendLine("\nTECHNOLOGY DETAILS")
            append(readTechnologyDetails(tag))
            appendLine("\nNDEF DATA")
            append(readNdef(tag))
            appendLine("\nVEHICLE ACCESS NOTE")
            append("Some vehicle key cards use NFC-A and/or ISO-DEP smart-card communication. These technology names alone cannot identify a car key or establish vehicle compatibility. Secure credentials are protected and are not extracted by this reader.")
        }
        showScan(report)
    }

    private fun writeNdefToTag(tag: Tag) {
        val encoded = sharePrefs.getString("tag_write_ndef", null)
        if (encoded.isNullOrBlank()) {
            runOnUiThread { Toast.makeText(this, "No NDEF content prepared. Cancel and try again.", Toast.LENGTH_LONG).show() }
            return
        }
        val message = try { NdefMessage(Base64.decode(encoded, Base64.DEFAULT)) } catch (_: Exception) { null }
        if (message == null) {
            runOnUiThread { Toast.makeText(this, "Prepared NFC data is invalid.", Toast.LENGTH_LONG).show() }
            return
        }
        var result = ""
        try {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                try {
                    if (!ndef.isWritable) throw IllegalStateException("This NFC tag is read-only.")
                    val size = message.toByteArray().size
                    if (size > ndef.maxSize) throw IllegalStateException("Not enough space. Need $size bytes; tag has ${ndef.maxSize} bytes.")
                    ndef.writeNdefMessage(message)
                    result = "SUCCESS — NDEF data written. ${size} bytes used."
                } finally { try { if (ndef.isConnected) ndef.close() } catch (_: Exception) {} }
            } else {
                val formatable = NdefFormatable.get(tag) ?: throw IllegalStateException("This tag is not NDEF-writable or formatable.")
                formatable.connect()
                try {
                    formatable.format(message)
                    result = "SUCCESS — tag formatted and NDEF data written."
                } finally { try { if (formatable.isConnected) formatable.close() } catch (_: Exception) {} }
            }
        } catch (e: Exception) {
            result = "WRITE FAILED — ${e.message ?: e.javaClass.simpleName}"
        }
        val finalResult = result
        runOnUiThread {
            details.text = "NFC TAG WRITE\n${timestamp()}\nTag ID: ${tag.id.toHex()}\n$finalResult"
            writingTag = false
            writeTagButton.text = "WRITE TO PHYSICAL NFC TAG"
            refreshStatus()
            updateReaderMode()
            Toast.makeText(this, finalResult, Toast.LENGTH_LONG).show()
        }
    }

    private fun tryReadPeer(tag: Tag): String? {
        val iso = IsoDep.get(tag) ?: return null
        return try {
            iso.connect()
            iso.timeout = 5000
            val selectResponse = iso.transceive(SELECT_APDU)
            if (selectResponse.size < 2 ||
                selectResponse[selectResponse.size - 2] != 0x90.toByte() ||
                selectResponse.last() != 0x00.toByte()) {
                return null
            }
            val output = java.io.ByteArrayOutputStream()
            var offset = 0
            while (offset < 8192) {
                val le = CHUNK_SIZE
                val command = byteArrayOf(
                    0x80.toByte(), 0xB0.toByte(),
                    ((offset shr 8) and 0xFF).toByte(),
                    (offset and 0xFF).toByte(),
                    le.toByte()
                )
                val response = iso.transceive(command)
                if (response.size < 2) break
                val sw1 = response[response.size - 2]
                val sw2 = response[response.size - 1]
                val dataLength = response.size - 2
                if (dataLength > 0) {
                    output.write(response, 0, dataLength)
                    offset += dataLength
                }
                if (sw1 == 0x62.toByte() && sw2 == 0x82.toByte()) break
                if (sw1 != 0x90.toByte() || sw2 != 0x00.toByte() || dataLength == 0) break
                if (dataLength < le) break
            }
            val received = output.toByteArray()
            if (received.isEmpty()) null
            else String(received, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            try { if (iso.isConnected) iso.close() } catch (_: Exception) {}
        }
    }

    private fun showReceivedContent(raw: String) {
        runOnUiThread {
            val normalized = raw.trim()
            receivedActions.removeAllViews()
            receivedActions.visibility = View.GONE
            when {
                normalized.startsWith("BEGIN:VCARD", ignoreCase = true) -> {
                    val fields = parseVcard(normalized)
                    val display = buildString {
                        appendLine("CONTACT RECEIVED")
                        appendLine("Received: ${timestamp()}")
                        appendLine()
                        appendLine("Name: ${fields["name"].orEmpty().ifBlank { "Not provided" }}")
                        fields["phone"]?.takeIf { it.isNotBlank() }?.let { appendLine("Phone: $it") }
                        fields["email"]?.takeIf { it.isNotBlank() }?.let { appendLine("Email: $it") }
                        fields["org"]?.takeIf { it.isNotBlank() }?.let { appendLine("Organization: $it") }
                    }
                    details.text = display
                    addReceivedAction("CREATE CONTACT", 0xFF1684D8.toInt()) {
                        val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
                            putExtra(ContactsContract.Intents.Insert.NAME, fields["name"].orEmpty())
                            fields["phone"]?.takeIf { it.isNotBlank() }?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
                            fields["email"]?.takeIf { it.isNotBlank() }?.let { putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
                            fields["org"]?.takeIf { it.isNotBlank() }?.let { putExtra(ContactsContract.Intents.Insert.COMPANY, it) }
                        }
                        launchSafely(intent, "No contacts app is available to create a contact.")
                    }
                    receivedActions.visibility = View.VISIBLE
                }
                normalized.startsWith("http://", true) || normalized.startsWith("https://", true) -> {
                    details.text = "WEBSITE RECEIVED\nReceived: ${timestamp()}\n\n$normalized"
                    addReceivedAction("OPEN IN BROWSER", 0xFF1684D8.toInt()) {
                        launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)), "No browser is available to open this link.")
                    }
                    receivedActions.visibility = View.VISIBLE
                }
                else -> {
                    details.text = "MESSAGE RECEIVED\nReceived: ${timestamp()}\n\n$normalized"
                    addReceivedAction("OPEN IN NOTES / SHARE", 0xFF1684D8.toInt()) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Message received with NFC")
                            putExtra(Intent.EXTRA_TEXT, normalized)
                        }
                        launchSafely(Intent.createChooser(send, "Save or share this message"), "No compatible notes or sharing app is available.")
                    }
                    val embeddedUrl = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(normalized)?.value?.trimEnd('.', ',', ')', ']')
                    if (!embeddedUrl.isNullOrBlank()) {
                        addReceivedAction("OPEN MESSAGE LINK IN BROWSER", 0xFF1684D8.toInt()) {
                            launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(embeddedUrl)), "No browser is available to open this link.")
                        }
                    }
                    receivedActions.visibility = View.VISIBLE
                }
            }
            status.text = if (sharing) "SHARING ACTIVE — touch another phone" else "RECEIVED — choose an action below"
            vibrate()
            Toast.makeText(this, "NFC information received", Toast.LENGTH_SHORT).show()
            val old = prefs.getString("items", "") ?: ""
            val updated = (details.text.toString() + "\n\n────────────────────\n\n" + old).take(12000)
            prefs.edit().putString("items", updated).apply()
            history.text = updated
        }
    }

    private fun parseVcard(vcard: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        vcard.replace("\r", "").lines().forEach { line ->
            val separator = line.indexOf(':')
            if (separator <= 0) return@forEach
            val key = line.substring(0, separator).substringBefore(';').uppercase(Locale.ROOT)
            val value = line.substring(separator + 1).replace("\\n", "\n", true)
                .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")
            when (key) {
                "FN", "N" -> if (result["name"].isNullOrBlank()) result["name"] = value
                "TEL" -> if (result["phone"].isNullOrBlank()) result["phone"] = value
                "EMAIL" -> if (result["email"].isNullOrBlank()) result["email"] = value
                "ORG" -> result["org"] = value
            }
        }
        return result
    }

    private fun addReceivedAction(label: String, color: Int, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            setTextColor(-1)
            setBackgroundColor(color)
            setOnClickListener { action() }
        }
        receivedActions.addView(button, params(6))
    }

    private fun launchSafely(intent: Intent, error: String) {
        try { startActivity(intent) }
        catch (_: Exception) { Toast.makeText(this, error, Toast.LENGTH_LONG).show() }
    }

    private fun showScan(report: String) {
        runOnUiThread {
            receivedActions.visibility = View.GONE
            receivedActions.removeAllViews()
            details.text = report
            status.text = if (sharing) "SHARING ACTIVE — touch another phone" else "SCAN COMPLETE — ready for next NFC scan"
            vibrate()
            Toast.makeText(this, "NFC data received", Toast.LENGTH_SHORT).show()
            val old = prefs.getString("items", "") ?: ""
            val updated = (report + "\n\n────────────────────\n\n" + old).take(12000)
            prefs.edit().putString("items", updated).apply()
            history.text = updated
        }
    }


    /** Reports standard Android-exposed technology metadata without attempting
     * authentication, protected memory reads, key extraction or arbitrary APDUs.
     */
    private fun readTechnologyDetails(tag: Tag): String = buildString {
        NfcA.get(tag)?.let { tech ->
            appendLine("NFC-A:")
            appendLine("  ATQA: ${tech.atqa.toHex()}")
            appendLine("  SAK: %02X".format(tech.sak.toInt() and 0xFF))
            appendLine("  Max transceive: ${tech.maxTransceiveLength} bytes")
        }
        NfcB.get(tag)?.let { tech ->
            appendLine("NFC-B:")
            appendLine("  Application data: ${tech.applicationData.toHex()}")
            appendLine("  Protocol info: ${tech.protocolInfo.toHex()}")
        }
        NfcF.get(tag)?.let { tech ->
            appendLine("NFC-F:")
            appendLine("  System code: ${tech.systemCode.toHex()}")
            appendLine("  Manufacturer: ${tech.manufacturer.toHexPreview()}")
            appendLine("  Max transceive: ${tech.maxTransceiveLength} bytes")
        }
        NfcV.get(tag)?.let { tech ->
            appendLine("NFC-V:")
            appendLine("  DSF ID: %02X".format(tech.dsfId.toInt() and 0xFF))
            appendLine("  Response flags: %02X".format(tech.responseFlags.toInt() and 0xFF))
            appendLine("  Max transceive: ${tech.maxTransceiveLength} bytes")
        }
        IsoDep.get(tag)?.let { tech ->
            appendLine("ISO-DEP (ISO/IEC 14443-4 smart-card protocol):")
            appendLine("  Extended APDU: ${if (tech.isExtendedLengthApduSupported) "Supported" else "Not reported"}")
            appendLine("  Max transceive: ${tech.maxTransceiveLength} bytes")
            appendLine("  Timeout: ${tech.timeout} ms")
            try {
                tech.connect()
                val historical = tech.historicalBytes
                val hiLayer = tech.hiLayerResponse
                if (historical != null) appendLine("  Historical bytes: ${historical.toHexPreview()}")
                if (hiLayer != null) appendLine("  Higher-layer response: ${hiLayer.toHexPreview()}")
            } catch (e: Exception) {
                appendLine("  Optional protocol metadata unavailable: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                try { if (tech.isConnected) tech.close() } catch (_: Exception) {}
            }
        }
        MifareClassic.get(tag)?.let { tech ->
            appendLine("MIFARE Classic:")
            appendLine("  Variant: ${when (tech.type) { MifareClassic.TYPE_CLASSIC -> "Classic"; MifareClassic.TYPE_PLUS -> "Plus"; MifareClassic.TYPE_PRO -> "Pro"; else -> "Unknown" }}")
            appendLine("  Memory size: ${tech.size} bytes; sectors: ${tech.sectorCount}; blocks: ${tech.blockCount}")
            appendLine("  Protected sectors are not authenticated or read.")
        }
        MifareUltralight.get(tag)?.let { tech ->
            appendLine("MIFARE Ultralight:")
            appendLine("  Variant: ${when (tech.type) { MifareUltralight.TYPE_ULTRALIGHT -> "Ultralight"; MifareUltralight.TYPE_ULTRALIGHT_C -> "Ultralight C"; else -> "Unknown" }}")
            appendLine("  Max transceive: ${tech.maxTransceiveLength} bytes")
        }
        if (NdefFormatable.get(tag) != null) appendLine("NDEF formatable: Yes (not formatted or modified)")
        if (isEmpty()) append("Android did not expose additional protocol metadata for this tag.")
    }

    private fun readNdef(tag: Tag): String {
        val ndef = Ndef.get(tag)
            ?: return "NDEF: Not available\nTag detected, but Android did not expose an NDEF interface."
        return try {
            ndef.connect()
            val message = ndef.ndefMessage ?: ndef.cachedNdefMessage
            buildString {
                append("NDEF: ").append(if (message == null) "Supported, but no NDEF message is stored" else "Message found")
                append("\nTag type: ").append(ndef.type ?: "Unknown")
                append("\nMaximum capacity: ").append(ndef.maxSize).append(" bytes")
                append("\nWritable: ").append(if (ndef.isWritable) "Yes" else "No")
                append("\nRecords: ").append(message?.records?.size ?: 0)
                message?.records?.forEachIndexed { index, record ->
                    append("\n\nRECORD ").append(index + 1)
                    append("\nTNF: ").append(tnfName(record.tnf))
                    append("\nType: ").append(record.type.toString(Charsets.UTF_8).ifBlank { "(empty)" })
                    append("\nID: ").append(record.id.toHex().ifBlank { "(none)" })
                    append("\nContent:\n").append(decodeRecord(record))
                }
            }
        } catch (e: Exception) {
            "NDEF read failed: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            try { if (ndef.isConnected) ndef.close() } catch (_: Exception) {}
        }
    }

    private fun decodeRecord(record: NdefRecord): String {
        val payload = record.payload ?: byteArrayOf()
        return try {
            when {
                record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT) -> decodeText(payload)
                record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_URI) -> decodeUri(payload)
                record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_SMART_POSTER) ->
                    NdefMessage(payload).records.joinToString("\n") { decodeRecord(it) }
                record.tnf == NdefRecord.TNF_MIME_MEDIA -> {
                    val mime = record.type.toString(Charsets.UTF_8)
                    if (mime.contains("vcard")) "CONTACT CARD (vCard)\n${formatVCard(String(payload, Charsets.UTF_8))}"
                    else if (mime.startsWith("text/") || mime.contains("json"))
                        "MIME: $mime\n${String(payload, Charsets.UTF_8)}"
                    else "MIME: $mime\nBinary (${payload.size} bytes)\n${payload.toHexPreview()}"
                }
                record.tnf == NdefRecord.TNF_ABSOLUTE_URI -> record.type.toString(Charsets.UTF_8)
                record.tnf == NdefRecord.TNF_EMPTY -> "(Empty record)"
                else -> "Binary payload (${payload.size} bytes)\n${payload.toHexPreview()}"
            }
        } catch (_: Exception) { "Could not decode record. Raw: ${payload.toHexPreview()}" }
    }

    private fun formatVCard(raw: String): String {
        val fields = raw.replace("\r", "").lines().filter { it.isNotBlank() && !it.startsWith(" ") && !it.startsWith("\t") }
        val output = mutableListOf<String>()
        fields.forEach { line ->
            val split = line.indexOf(':')
            if (split <= 0) return@forEach
            val key = line.substring(0, split).substringBefore(';').uppercase(Locale.ROOT)
            val value = line.substring(split + 1).replace("\\n", "\n").replace("\\,", ",").replace("\\;", ";")
            when (key) {
                "FN", "N" -> output.add("Name: $value")
                "TEL" -> output.add("Phone: $value")
                "EMAIL" -> output.add("Email: $value")
                "ORG" -> output.add("Organization: $value")
                "TITLE" -> output.add("Title: $value")
                "ADR" -> output.add("Address: $value")
                "URL" -> output.add("Website: $value")
            }
        }
        return if (output.isEmpty()) raw else output.distinct().joinToString("\n")
    }

    private fun decodeText(p: ByteArray): String {
        if (p.isEmpty()) return "(Empty text)"
        val status = p[0].toInt() and 0xFF
        val langLen = status and 0x3F
        if (p.size < langLen + 1) return "Malformed text record"
        val lang = String(p, 1, langLen, Charsets.US_ASCII)
        val charset = if ((status and 0x80) != 0) Charsets.UTF_16 else Charsets.UTF_8
        return "Text ($lang):\n" + String(p, langLen + 1, p.size - langLen - 1, charset)
    }

    private fun decodeUri(p: ByteArray): String {
        if (p.isEmpty()) return "(Empty URI)"
        val prefixes = arrayOf("", "http://www.", "https://www.", "http://", "https://", "tel:", "mailto:")
        return prefixes.getOrElse(p[0].toInt() and 0xFF) { "" } + String(p, 1, p.size - 1, Charsets.UTF_8)
    }

    private fun tnfName(t: Short) = when (t) {
        NdefRecord.TNF_EMPTY -> "Empty"
        NdefRecord.TNF_WELL_KNOWN -> "Well Known"
        NdefRecord.TNF_MIME_MEDIA -> "MIME Media"
        NdefRecord.TNF_ABSOLUTE_URI -> "Absolute URI"
        NdefRecord.TNF_EXTERNAL_TYPE -> "External Type"
        NdefRecord.TNF_UNKNOWN -> "Unknown"
        else -> "Other ($t)"
    }

    private fun ByteArray.toHex() = joinToString(" ") { "%02X".format(it) }
    private fun ByteArray.toHexPreview(): String {
        val shown = take(256).toByteArray().toHex()
        return if (size > 256) "$shown … ($size bytes)" else shown
    }

    private fun timestamp() = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date())

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                    .vibrate(VibrationEffect.createOneShot(160, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(160, VibrationEffect.DEFAULT_AMPLITUDE))
                else { @Suppress("DEPRECATION") v.vibrate(160) }
            }
        } catch (_: Exception) {}
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setBackgroundColor(-1)
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun params(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
