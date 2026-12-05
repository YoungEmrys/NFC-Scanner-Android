package com.youngemrys.nfcscanner

import android.app.Activity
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
        page.addView(text("Read-only NFC tag detector", 14f, 0xFF64748B.toInt()))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(18), dp(24), dp(18), dp(24)); setBackgroundColor(-1)
        }
        panel.addView(text("◉", 58f, 0xFF1684D8.toInt(), false, true))
        status = text("Checking NFC…", 19f, 0xFF10243A.toInt(), true, true)
        panel.addView(status)
        panel.addView(text("Hold a compatible NFC tag near the back of your phone.", 14f, 0xFF64748B.toInt(), false, true))
        page.addView(panel, params(24))
        settingsButton = Button(this).apply {
            text = "NFC settings"
            setOnClickListener { try { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        }
        page.addView(settingsButton, params(14))
        page.addView(text("LATEST SCAN", 12f, 0xFF64748B.toInt(), true), params(24))
        details = text("No tag scanned yet.", 14f, 0xFF334155.toInt())
        details.setPadding(dp(16), dp(16), dp(16), dp(16)); details.setBackgroundColor(-1)
        page.addView(details, params(8))
        page.addView(text("RECENT SCANS", 12f, 0xFF64748B.toInt(), true), params(24))
        history = text(prefs.getString("items", "No scan history yet.") ?: "No scan history yet.", 14f, 0xFF334155.toInt())
        history.setPadding(dp(16), dp(16), dp(16), dp(16)); history.setBackgroundColor(-1)
        page.addView(history, params(8))
        page.addView(text("NFC detects compatible 13.56 MHz tags. UHF vehicle-plate RFID may require a separate reader. A failed read does not prove that a plate has no RFID chip.", 12f, 0xFF64748B.toInt()), params(20))
        setContentView(scroll)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume(); refreshStatus()
        val nfc = adapter ?: return
        if (!nfc.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        try { nfc.enableReaderMode(this, this, flags, null) } catch (_: Exception) { status.text = "Unable to start NFC scanning" }
    }
    override fun onPause() {
        try { adapter?.disableReaderMode(this) } catch (_: Exception) {}
        super.onPause()
    }
    private fun refreshStatus() {
        when {
            adapter == null -> { status.text = "NFC hardware not found"; settingsButton.isEnabled = false }
            adapter?.isEnabled == false -> { status.text = "NFC is turned off"; settingsButton.isEnabled = true }
            else -> { status.text = "Ready to scan"; settingsButton.isEnabled = true }
        }
    }
    override fun onTagDiscovered(tag: Tag) {
        val uid = tag.id.joinToString("") { "%02X".format(it) }
        val techs = tag.techList.map { it.substringAfterLast('.') }.distinct()
        val ndefText = readNdef(tag) ?: "No readable NDEF message (tag may use another protocol or be protected)."
        val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date())
        val report = "Detected: $stamp\nTag UID: ${uid.ifBlank { "Unavailable" }}\nTechnologies: ${techs.joinToString(", ")}\nNDEF: $ndefText"
        runOnUiThread {
            status.text = "NFC TAG DETECTED"; details.text = report; vibrate()
            Toast.makeText(this, "NFC tag detected", Toast.LENGTH_SHORT).show()
            val updated = (report + "\n────────────\n" + (prefs.getString("items", "") ?: "")).take(6000)
            prefs.edit().putString("items", updated).apply(); history.text = updated
        }
    }
    private fun readNdef(tag: Tag): String? = try {
        val ndef = Ndef.get(tag) ?: return null
        ndef.connect()
        val msg = ndef.ndefMessage
        ndef.close()
        msg?.records?.joinToString("\n") { String(it.payload, Charsets.UTF_8).take(300) } ?: "NDEF supported; no message stored."
    } catch (_: Exception) { "NDEF read unavailable" }

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE)) else { @Suppress("DEPRECATION") v.vibrate(180) }
            }
        } catch (_: Exception) {}
    }
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false, center: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); if (bold) setTypeface(null, Typeface.BOLD); if (center) gravity = Gravity.CENTER
    }
    private fun params(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
