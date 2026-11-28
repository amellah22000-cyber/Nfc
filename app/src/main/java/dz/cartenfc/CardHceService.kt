package dz.cartenfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/** Émule une étiquette NFC Type 4 (NDEF) contenant ma carte de visite (vCard). */
class CardHceService : HostApduService() {

    private var selected = 0 // 0 = rien, 1 = CC, 2 = NDEF

    private val ok = byteArrayOf(0x90.toByte(), 0x00)
    private val notFound = byteArrayOf(0x6A, 0x82.toByte())

    private fun ndefFile(): ByteArray {
        val vcard = getSharedPreferences("card", MODE_PRIVATE).getString("vcard", "") ?: ""
        val msg = NdefMessage(NdefRecord.createMime("text/vcard", vcard.toByteArray(Charsets.UTF_8)))
        val b = msg.toByteArray()
        return byteArrayOf((b.size shr 8).toByte(), b.size.toByte()) + b
    }

    private fun capabilityContainer(ndefSize: Int): ByteArray = byteArrayOf(
        0x00, 0x0F, 0x20, 0x00, 0x3B, 0x00, 0x34,
        0x04, 0x06, 0xE1.toByte(), 0x04,
        (ndefSize shr 8).toByte(), ndefSize.toByte(),
        0x00, 0xFF.toByte()
    )

    override fun processCommandApdu(apdu: ByteArray, extras: Bundle?): ByteArray {
        if (apdu.size < 4) return notFound
        val ins = apdu[1].toInt() and 0xFF

        // SELECT
        if (ins == 0xA4) {
            val p1 = apdu[2].toInt() and 0xFF
            if (p1 == 0x04) { // SELECT par AID
                val aid = byteArrayOf(0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01)
                val sent = apdu.copyOfRange(5, minOf(apdu.size, 5 + 7))
                return if (sent.contentEquals(aid)) { selected = 0; ok } else notFound
            }
            if (apdu.size >= 7) { // SELECT par ID de fichier
                val id = ((apdu[5].toInt() and 0xFF) shl 8) or (apdu[6].toInt() and 0xFF)
                return when (id) {
                    0xE103 -> { selected = 1; ok }
                    0xE104 -> { selected = 2; ok }
                    else -> notFound
                }
            }
            return notFound
        }

        // READ BINARY
        if (ins == 0xB0) {
            val offset = ((apdu[2].toInt() and 0xFF) shl 8) or (apdu[3].toInt() and 0xFF)
            var le = if (apdu.size > 4) apdu[4].toInt() and 0xFF else 256
            if (le == 0) le = 256
            val ndef = ndefFile()
            val file = when (selected) {
                1 -> capabilityContainer(ndef.size)
                2 -> ndef
                else -> return notFound
            }
            if (offset > file.size) return notFound
            val end = minOf(file.size, offset + le)
            return file.copyOfRange(offset, end) + ok
        }
        return notFound
    }

    override fun onDeactivated(reason: Int) { selected = 0 }
}
