package com.youngemrys.nfcscanner

import android.app.Activity
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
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
import android.widget.*
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private var adapter: NfcAdapter? = null
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var history: TextView
    private lateinit var settingsButton: Button
    private val prefs by lazy { getSharedPreferences("scan_history", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = NfcAdapter.getDefaultAdapter(this)

        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(28))
            setBackgroundColor(0xFFF4F7FB.toInt())
        }
        scroll.addView(page)
        page.addView(text("NFC Scanner", 28f, 0xFF10243A.toInt(), true))
        page.addView(text("Automatic NDEF reader", 14f, 0xFF64748B.toInt()))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(24), dp(18), dp(24))
            setBackgroundColor(-1)
        }
        panel.addView(text("◉", 58f, 0xFF1684D8.toInt(), false, true))
        status = text("Checking NFC…", 19f, 0xFF10243A.toInt(), true, true)
        panel.addView(status)
        panel.addView(text("Bring an NFC tag close to the back of your phone. It will be scanned automatically while this screen is open.", 14f, 0xFF64748B.toInt(), false, true))
        page.addView(panel, params(24))

        settingsButton = Button(this).apply {
            text = "NFC settings"
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
        }
        page.addView(settingsButton, params(14))
        page.addView(text("LATEST SCAN", 12f, 0xFF64748B.toInt(), true), params(24))
        details = text("No tag scanned yet.", 14f, 0xFF334155.toInt())
        details.setPadding(dp(16), dp(16), dp(16), dp(16))
        details.setBackgroundColor(-1)
        page.addView(details, params(8))
        page.addView(text("RECENT SCANS", 12f, 0xFF64748B.toInt(), true), params(24))
        history = text(prefs.getString("items", "No scan history yet.") ?: "No scan history yet.", 14f, 0xFF334155.toInt())
        history.setPadding(dp(16), dp(16), dp(16), dp(16))
        history.setBackgroundColor(-1)
        page.addView(history, params(8))
        page.addView(text("The app reads supported NFC/NDEF records. Some tags use proprietary, protected or non-NDEF formats and may not expose file contents.", 12f, 0xFF64748B.toInt()), params(20))
        setContentView(scroll)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        val nfc = adapter ?: return
        if (!nfc.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        try {
            nfc.enableReaderMode(this, this, flags, null)
        } catch (_: Exception) {
            status.text = "Unable to start NFC scanning"
        }
    }

    override fun onPause() {
        try { adapter?.disableReaderMode(this) } catch (_: Exception) {}
        super.onPause()
    }

    private fun refreshStatus() {
        when {
            adapter == null -> {
                status.text = "NFC hardware not found"
                settingsButton.isEnabled = false
            }
            adapter?.isEnabled == false -> {
                status.text = "NFC is turned off"
                settingsButton.isEnabled = true
            }
            else -> {
                status.text = "Ready — touch an NFC tag"
                settingsButton.isEnabled = true
            }
        }
    }

    override fun onTagDiscovered(tag: Tag) {
        val uid = tag.id.joinToString("") { "%02X".format(it) }
        val techs = tag.techList.map { it.substringAfterLast('.') }.distinct()
        val ndef = readNdef(tag)
        val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date())
        val report = buildString {
            append("Scanned: ").append(stamp)
            append("\nTag UID: ").append(uid.ifBlank { "Unavailable" })
            append("\nTechnologies: ").append(techs.joinToString(", ").ifBlank { "Unavailable" })
            append("\n\n").append(ndef)
        }

        runOnUiThread {
            status.text = "TAG READ — ready for next tag"
            details.text = report
            vibrate()
            Toast.makeText(this, "NFC tag scanned", Toast.LENGTH_SHORT).show()
            val old = prefs.getString("items", "") ?: ""
            val updated = (report + "\n\n────────────────────\n\n" + old).take(12000)
            prefs.edit().putString("items", updated).apply()
            history.text = updated
        }
    }

    private fun readNdef(tag: Tag): String {
        val ndef = Ndef.get(tag)
            ?: return "NDEF: Not available\nThis tag was detected, but Android did not expose an NDEF interface for it."
        return try {
            ndef.connect()
            val message = ndef.ndefMessage ?: ndef.cachedNdefMessage
            val capacity = ndef.maxSize
            val writable = if (ndef.isWritable) "Yes" else "No"
            val type = ndef.type ?: "Unknown"
            val records = message?.records ?: emptyArray()
            buildString {
                append("NDEF: ").append(if (message == null) "Supported, but no NDEF message is stored" else "Message found")
                append("\nTag type: ").append(type)
                append("\nMaximum capacity: ").append(capacity).append(" bytes")
                append("\nWritable: ").append(writable)
                append("\nRecords: ").append(records.size)
                records.forEachIndexed { index, record ->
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
                record.tnf == NdefRecord.TNF_WELL_KNOWN &&
                    record.type.contentEquals(NdefRecord.RTD_TEXT) -> decodeTextRecord(payload)

                record.tnf == NdefRecord.TNF_WELL_KNOWN &&
                    record.type.contentEquals(NdefRecord.RTD_URI) -> decodeUriRecord(payload)

                record.tnf == NdefRecord.TNF_WELL_KNOWN &&
                    record.type.contentEquals(NdefRecord.RTD_SMART_POSTER) -> {
                    val nested = NdefMessage(payload)
                    "Smart Poster:\n" + nested.records.joinToString("\n") { decodeRecord(it) }
                }

                record.tnf == NdefRecord.TNF_MIME_MEDIA -> decodeMime(record.type.toString(Charsets.UTF_8), payload)

                record.tnf == NdefRecord.TNF_ABSOLUTE_URI ->
                    "URI: ${record.type.toString(Charsets.UTF_8)}"

                record.tnf == NdefRecord.TNF_EXTERNAL_TYPE ->
                    "External type: ${record.type.toString(Charsets.UTF_8)}\nPayload: ${payloadPreview(payload)}"

                record.tnf == NdefRecord.TNF_EMPTY -> "(Empty record)"

                else -> "Binary payload (${payload.size} bytes)\nHex: ${payloadPreview(payload)}"
            }
        } catch (e: Exception) {
            "Could not decode this record: ${e.message ?: "unknown format"}\nRaw payload: ${payloadPreview(payload)}"
        }
    }

    private fun decodeTextRecord(payload: ByteArray): String {
        if (payload.isEmpty()) return "(Empty text payload)"
        val statusByte = payload[0].toInt() and 0xFF
        val languageLength = statusByte and 0x3F
        if (payload.size < 1 + languageLength) return "Malformed NDEF text record\nHex: ${payloadPreview(payload)}"
        val language = String(payload, 1, languageLength, Charsets.US_ASCII)
        val textBytes = payload.copyOfRange(1 + languageLength, payload.size)
        val charset = if ((statusByte and 0x80) != 0) Charsets.UTF_16 else Charsets.UTF_8
        return "Text ($language):\n${String(textBytes, charset)}"
    }

    private fun decodeUriRecord(payload: ByteArray): String {
        if (payload.isEmpty()) return "(Empty URI payload)"
        val prefixes = arrayOf(
            "", "http://www.", "https://www.", "http://", "https://",
            "tel:", "mailto:", "ftp://anonymous:anonymous@", "ftp://ftp.",
            "ftps://", "sftp://", "smb://", "nfs://", "ftp://",
            "dav://", "news:", "telnet://", "imap:", "rtsp://",
            "urn:", "pop:", "sip:", "sips:", "tftp:", "btspp://",
            "btl2cap://", "btgoep://", "tcpobex://", "irdaobex://",
            "file://", "urn:epc:id:", "urn:epc:tag:", "urn:epc:pat:",
            "urn:epc:raw:", "urn:epc:", "urn:nfc:"
        )
        val prefixIndex = payload[0].toInt() and 0xFF
        val prefix = prefixes.getOrElse(prefixIndex) { "" }
        val uri = prefix + String(payload, 1, payload.size - 1, Charsets.UTF_8)
        return "URI:\n$uri"
    }

    private fun decodeMime(mimeType: String, payload: ByteArray): String {
        val lower = mimeType.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("text/") ->
                "MIME type: $mimeType\n${String(payload, Charsets.UTF_8)}"
            lower.contains("vcard") || lower.contains("vcf") ->
                "Contact (vCard):\n${String(payload, Charsets.UTF_8)}"
            lower.contains("json") ->
                "JSON payload:\n${String(payload, Charsets.UTF_8)}"
            else ->
                "MIME type: $mimeType\nBinary payload (${payload.size} bytes)\nHex: ${payloadPreview(payload)}"
        }
    }

    private fun tnfName(tnf: Short): String = when (tnf) {
        NdefRecord.TNF_EMPTY -> "Empty"
        NdefRecord.TNF_WELL_KNOWN -> "Well Known"
        NdefRecord.TNF_MIME_MEDIA -> "MIME Media"
        NdefRecord.TNF_ABSOLUTE_URI -> "Absolute URI"
        NdefRecord.TNF_EXTERNAL_TYPE -> "External Type"
        NdefRecord.TNF_UNKNOWN -> "Unknown"
        NdefRecord.TNF_UNCHANGED -> "Unchanged"
        else -> "Reserved ($tnf)"
    }

    private fun ByteArray.toHex(): String =
        joinToString(" ") { "%02X".format(it) }

    private fun payloadPreview(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "(empty)"
        val shown = bytes.take(256).toByteArray().toHex()
        return if (bytes.size > 256) "$shown … (${bytes.size} bytes total)" else shown
    }

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                    .vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(180)
                }
            }
        } catch (_: Exception) {}
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false, center: Boolean = false) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            if (center) gravity = Gravity.CENTER
        }

    private fun params(top: Int) = LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = dp(top)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
