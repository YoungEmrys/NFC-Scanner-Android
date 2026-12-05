package com.youngemrys.nfcscanner

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.content.Context
import android.util.Base64

/**
 * Emulates both the app's original private APDU protocol and an NFC Forum
 * Type 4 Tag NDEF application. This lets standards-compliant NFC readers
 * discover the shared NDEF message without installing NFC Scanner.
 */
class NfcHceService : HostApduService() {
    companion object {
        private val PRIVATE_AID = byteArrayOf(0xF0.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte(), 0x01)
        private val NDEF_AID = byteArrayOf(0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01)
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        private val SW_CONDITIONS = byteArrayOf(0x69.toByte(), 0x85.toByte())
        private val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D.toByte(), 0x00)
        private val SW_WRONG_LENGTH = byteArrayOf(0x67.toByte(), 0x00)
        private val SW_END_OF_FILE = byteArrayOf(0x62.toByte(), 0x82.toByte())
        private val CC_FILE = byteArrayOf(
            0x00, 0x0F,             // CCLEN
            0x20,                  // Mapping version 2.0
            0x00, 0x3B,            // MLe
            0x00, 0x34,            // MLc
            0x04, 0x06,            // NDEF File Control TLV, length
            0xE1.toByte(), 0x04,   // NDEF file identifier
            0x00, 0x00,            // Maximum NDEF file size (filled dynamically)
            0x00                   // Read access: free; write access: denied
        )
    }

    private enum class Mode { NONE, PRIVATE, NDEF }
    private enum class File { NONE, CC, NDEF }
    private var mode = Mode.NONE
    private var selectedFile = File.NONE

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        if (commandApdu.size < 4) return SW_WRONG_LENGTH
        val cla = commandApdu[0].toInt() and 0xFF
        val ins = commandApdu[1].toInt() and 0xFF

        // SELECT by DF name: original private AID or NFC Forum Type 4 NDEF AID.
        if (cla == 0x00 && ins == 0xA4 && commandApdu.size >= 5 && commandApdu[2] == 0x04.toByte()) {
            val lc = commandApdu[4].toInt() and 0xFF
            if (commandApdu.size < 5 + lc) return SW_WRONG_LENGTH
            val aid = commandApdu.copyOfRange(5, 5 + lc)
            if (!isSharingActive()) {
                mode = Mode.NONE
                return SW_CONDITIONS
            }
            mode = when {
                aid.contentEquals(PRIVATE_AID) -> Mode.PRIVATE
                aid.contentEquals(NDEF_AID) && getNdefFile().isNotEmpty() -> Mode.NDEF
                else -> Mode.NONE
            }
            selectedFile = File.NONE
            return if (mode == Mode.NONE) SW_NOT_FOUND else SW_OK
        }

        if (!isSharingActive() || mode == Mode.NONE) return SW_CONDITIONS
        if (commandApdu.size < 5) return SW_WRONG_LENGTH

        // SELECT FILE for Type 4 Tag capability container or NDEF file.
        if (mode == Mode.NDEF && cla == 0x00 && ins == 0xA4 && commandApdu[2] == 0x00.toByte()) {
            if (commandApdu.size < 7) return SW_WRONG_LENGTH
            selectedFile = when {
                commandApdu[5] == 0xE1.toByte() && commandApdu[6] == 0x03.toByte() -> File.CC
                commandApdu[5] == 0xE1.toByte() && commandApdu[6] == 0x04.toByte() -> File.NDEF
                else -> File.NONE
            }
            return if (selectedFile == File.NONE) SW_NOT_FOUND else SW_OK
        }

        // READ BINARY for Type 4 Tag files.
        if (mode == Mode.NDEF && cla == 0x00 && ins == 0xB0) {
            if (selectedFile == File.NONE) return SW_CONDITIONS
            val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
            val le = (commandApdu[4].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val fileBytes = if (selectedFile == File.CC) capabilityContainer() else getNdefFile()
            if (offset >= fileBytes.size) return SW_END_OF_FILE
            val end = minOf(fileBytes.size, offset + le)
            return fileBytes.copyOfRange(offset, end) + SW_OK
        }

        // Original private protocol retained for NFC Scanner-to-NFC Scanner.
        if (mode == Mode.PRIVATE) {
            if (cla != 0x80 || ins != 0xB0) return SW_INS_NOT_SUPPORTED
            val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
            val requestedLength = commandApdu[4].toInt() and 0xFF
            if (requestedLength == 0) return SW_WRONG_LENGTH
            val payload = getSharedPreferences("hce_share", Context.MODE_PRIVATE)
                .getString("payload", "")?.toByteArray(Charsets.UTF_8) ?: byteArrayOf()
            if (offset >= payload.size) return SW_END_OF_FILE
            val end = minOf(payload.size, offset + requestedLength)
            return payload.copyOfRange(offset, end) + SW_OK
        }
        return SW_INS_NOT_SUPPORTED
    }

    private fun capabilityContainer(): ByteArray {
        val ndefLength = getNdefMessage().size + 2
        val cc = CC_FILE.clone()
        cc[11] = ((ndefLength shr 8) and 0xFF).toByte()
        cc[12] = (ndefLength and 0xFF).toByte()
        return cc
    }

    private fun getNdefFile(): ByteArray {
        val message = getNdefMessage()
        if (message.isEmpty() || message.size > 0xFFFD) return byteArrayOf()
        return byteArrayOf(((message.size shr 8) and 0xFF).toByte(), (message.size and 0xFF).toByte()) + message
    }

    private fun getNdefMessage(): ByteArray {
        val encoded = getSharedPreferences("hce_share", Context.MODE_PRIVATE)
            .getString("ndef_message", null) ?: return byteArrayOf()
        return try { Base64.decode(encoded, Base64.DEFAULT) } catch (_: Exception) { byteArrayOf() }
    }

    override fun onDeactivated(reason: Int) {
        mode = Mode.NONE
        selectedFile = File.NONE
    }

    private fun isSharingActive(): Boolean =
        getSharedPreferences("hce_share", Context.MODE_PRIVATE).getBoolean("active", false)
}
