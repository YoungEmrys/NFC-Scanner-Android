package com.youngemrys.nfcscanner

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.content.Context

class NfcHceService : HostApduService() {
    companion object {
        private val AID = byteArrayOf(
            0xF0.toByte(), 0x12, 0x34, 0x56, 0x78, 0x90.toByte(), 0x01
        )
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        private val SW_CONDITIONS_NOT_SATISFIED = byteArrayOf(0x69.toByte(), 0x85.toByte())
        private val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D.toByte(), 0x00.toByte())
        private val SW_WRONG_LENGTH = byteArrayOf(0x67.toByte(), 0x00.toByte())
        private val SW_END_OF_FILE = byteArrayOf(0x62.toByte(), 0x82.toByte())
    }

    private var selected = false

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        if (commandApdu.size >= 5 &&
            commandApdu[0] == 0x00.toByte() &&
            commandApdu[1] == 0xA4.toByte() &&
            commandApdu[2] == 0x04.toByte()) {
            val lc = commandApdu[4].toInt() and 0xFF
            if (commandApdu.size < 5 + lc) return SW_WRONG_LENGTH
            val requestedAid = commandApdu.copyOfRange(5, 5 + lc)
            selected = requestedAid.contentEquals(AID)
            return if (selected) {
                if (isSharingActive()) SW_OK else SW_CONDITIONS_NOT_SATISFIED
            } else SW_NOT_FOUND
        }

        if (!selected || !isSharingActive()) return SW_CONDITIONS_NOT_SATISFIED
        if (commandApdu.size < 5) return SW_WRONG_LENGTH

        val cla = commandApdu[0].toInt() and 0xFF
        val ins = commandApdu[1].toInt() and 0xFF
        if (cla != 0x80 || ins != 0xB0) return SW_INS_NOT_SUPPORTED

        val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or
            (commandApdu[3].toInt() and 0xFF)
        val requestedLength = commandApdu[4].toInt() and 0xFF
        if (requestedLength == 0) return SW_WRONG_LENGTH

        val payload = getSharedPreferences("hce_share", Context.MODE_PRIVATE)
            .getString("payload", "")?.toByteArray(Charsets.UTF_8) ?: byteArrayOf()

        if (offset >= payload.size) return SW_END_OF_FILE
        val end = minOf(payload.size, offset + requestedLength)
        val data = payload.copyOfRange(offset, end)
        return data + SW_OK
    }

    override fun onDeactivated(reason: Int) {
        selected = false
    }

    private fun isSharingActive(): Boolean =
        getSharedPreferences("hce_share", Context.MODE_PRIVATE).getBoolean("active", false)
}
