package com.youngemrys.nfcscanner

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.content.Context

/** Private NFC Scanner-to-NFC Scanner HCE protocol.
 * The NFC Forum NDEF AID is deliberately not registered here: registering the
 * shared standard NDEF AID caused service-selection conflicts with other apps
 * (observed on Samsung). Universal camera-compatible sharing is provided by QR.
 */
class NfcHceService : HostApduService() {
    companion object {
        private val PRIVATE_AID = byteArrayOf(0xF0.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte(), 0x01)
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        private val SW_CONDITIONS = byteArrayOf(0x69.toByte(), 0x85.toByte())
        private val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D.toByte(), 0x00)
        private val SW_WRONG_LENGTH = byteArrayOf(0x67.toByte(), 0x00)
        private val SW_END_OF_FILE = byteArrayOf(0x62.toByte(), 0x82.toByte())
    }

    private var selected = false

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        if (commandApdu.size < 4) return SW_WRONG_LENGTH
        val cla = commandApdu[0].toInt() and 0xFF
        val ins = commandApdu[1].toInt() and 0xFF

        if (cla == 0x00 && ins == 0xA4 && commandApdu.size >= 5 && commandApdu[2] == 0x04.toByte()) {
            val lc = commandApdu[4].toInt() and 0xFF
            if (commandApdu.size < 5 + lc) return SW_WRONG_LENGTH
            val aid = commandApdu.copyOfRange(5, 5 + lc)
            selected = aid.contentEquals(PRIVATE_AID) && isSharingActive()
            return if (selected) SW_OK else SW_NOT_FOUND
        }

        if (!selected || !isSharingActive()) return SW_CONDITIONS
        if (cla != 0x80 || ins != 0xB0) return SW_INS_NOT_SUPPORTED
        if (commandApdu.size < 5) return SW_WRONG_LENGTH

        val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
        val requestedLength = commandApdu[4].toInt() and 0xFF
        if (requestedLength == 0) return SW_WRONG_LENGTH
        val payload = getSharedPreferences("hce_share", Context.MODE_PRIVATE)
            .getString("payload", "")?.toByteArray(Charsets.UTF_8) ?: byteArrayOf()
        if (offset >= payload.size) return SW_END_OF_FILE
        val end = minOf(payload.size, offset + requestedLength)
        return payload.copyOfRange(offset, end) + SW_OK
    }

    override fun onDeactivated(reason: Int) { selected = false }

    private fun isSharingActive(): Boolean =
        getSharedPreferences("hce_share", Context.MODE_PRIVATE).getBoolean("active", false)
}
