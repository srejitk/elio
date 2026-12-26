package io.github.srejitk.elio.ble

/** Parses a BLE Heart Rate Measurement (0x2A37) value. */
object HrParser {
    fun parse(value: ByteArray): Int? {
        if (value.size < 2) return null
        val wide = (value[0].toInt() and 0x01) != 0
        val bpm = if (wide) {
            if (value.size < 3) return null
            (value[1].toInt() and 0xFF) or ((value[2].toInt() and 0xFF) shl 8)
        } else {
            value[1].toInt() and 0xFF
        }
        return if (bpm > 0) bpm else null
    }
}
