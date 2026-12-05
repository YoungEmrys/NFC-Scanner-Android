package com.youngemrys.nfcscanner

import android.app.Activity
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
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
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private var adapter: NfcAdapter? = null
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var history: TextView
    private lateinit var titleInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var shareButton: Button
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
        sharePanel.addView(text("CREATE & SHARE A MESSAGE", 12f, 0xFF1684D8.toInt(), true))
        titleInput = EditText(this).apply {
            hint = "Message title"
            setSingleLine(true)
            setText(sharePrefs.getString("title", "Hello from NFC"))
        }
        sharePanel.addView(titleInput, params(8))
        messageInput = EditText(this).apply {
            hint = "Write your message"
            minLines = 3
            gravity = Gravity.TOP
            setText(sharePrefs.getString("message", "This message was transferred using NFC."))
        }
        sharePanel.addView(messageInput, params(8))
        urlInput = EditText(this).apply {
            hint = "Optional website URL"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(sharePrefs.getString("url", ""))
        }
        sharePanel.addView(urlInput, params(8))
        shareButton = Button(this).apply {
            setOnClickListener { toggleSharing() }
        }
        sharePanel.addView(shareButton, params(12))
        sharePanel.addView(text("Keep this screen open and the phone unlocked while sharing. The receiving phone must have NFC enabled and this app open in Read Mode.", 12f, 0xFF64748B.toInt()), params(8))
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

        page.addView(text("RECENT SCANS", 12f, 0xFF64748B.toInt(), true), params(22))
        history = text(prefs.getString("items", "No scan history yet.") ?: "No scan history yet.", 14f, 0xFF334155.toInt())
        history.setPadding(dp(15), dp(15), dp(15), dp(15))
        history.setBackgroundColor(-1)
        page.addView(history, params(8))

        page.addView(text("Phone-to-phone sharing uses Android Host Card Emulation (HCE). It transfers the text and optional URL entered above; it does not transfer arbitrary files or photos.", 12f, 0xFF64748B.toInt()), params(18))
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
            if (!sharing && nfc.isEnabled) {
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
            else -> "READY — scan an NFC tag, card or compatible device"
        }
        settingsButton.isEnabled = adapter != null
    }

    private fun toggleSharing() {
        if (adapter == null) {
            Toast.makeText(this, "This phone does not have NFC hardware.", Toast.LENGTH_LONG).show()
            return
        }
        if (adapter?.isEnabled != true) {
            Toast.makeText(this, "Turn on NFC first.", Toast.LENGTH_LONG).show()
            return
        }
        if (!sharing) {
            val title = titleInput.text.toString().trim()
            val message = messageInput.text.toString().trim()
            val url = urlInput.text.toString().trim()
            if (message.isBlank() && url.isBlank()) {
                Toast.makeText(this, "Enter a message or URL first.", Toast.LENGTH_SHORT).show()
                return
            }
            val payload = buildString {
                append("Title: ").append(title.ifBlank { "NFC Message" })
                if (message.isNotBlank()) append("\n\n").append(message)
                if (url.isNotBlank()) append("\n\nWebsite: ").append(url)
            }
            sharePrefs.edit()
                .putString("title", title)
                .putString("message", message)
                .putString("url", url)
                .putString("payload", payload)
                .putBoolean("active", true)
                .apply()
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

    private fun updateShareButton() {
        if (!::shareButton.isInitialized) return
        shareButton.text = if (sharing) "STOP NFC SHARING" else "ACTIVATE NFC SHARING"
    }

    override fun onTagDiscovered(tag: Tag) {
        val peerResult = tryReadPeer(tag)
        if (peerResult != null) {
            showScan(peerResult)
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
            else "PHONE-TO-PHONE NFC MESSAGE\nReceived: ${timestamp()}\n\n${String(received, Charsets.UTF_8)}"
        } catch (_: Exception) {
            null
        } finally {
            try { if (iso.isConnected) iso.close() } catch (_: Exception) {}
        }
    }

    private fun showScan(report: String) {
        runOnUiThread {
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
                    if (mime.startsWith("text/") || mime.contains("vcard") || mime.contains("json"))
                        "MIME: $mime\n${String(payload, Charsets.UTF_8)}"
                    else "MIME: $mime\nBinary (${payload.size} bytes)\n${payload.toHexPreview()}"
                }
                record.tnf == NdefRecord.TNF_ABSOLUTE_URI -> record.type.toString(Charsets.UTF_8)
                record.tnf == NdefRecord.TNF_EMPTY -> "(Empty record)"
                else -> "Binary payload (${payload.size} bytes)\n${payload.toHexPreview()}"
            }
        } catch (_: Exception) { "Could not decode record. Raw: ${payload.toHexPreview()}" }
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
