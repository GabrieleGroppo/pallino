@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.sharing.QrCode

/** JS boundary: the QR code of [text]; [mask] (0–7) forces a mask, for tests. Throws for a text over [mostQrBytes]. */
@JsExport
class QrImage(text: String, mask: Int?) {
    private val code = QrCode.of(text, mask)
    val size = code.size
    val version = code.version

    fun dark(x: Int, y: Int): Boolean = code[x, y]
}

@JsExport
fun mostQrBytes(): Int = QrCode.MAX_BYTES
