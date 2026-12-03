package com.example.podsbattery

data class PodsState(
    val model: String,
    val left: Int, val right: Int, val case: Int,
    val leftCharging: Boolean, val rightCharging: Boolean, val caseCharging: Boolean
) {
    private fun p(v: Int) = if (v < 0) "--" else "$v%"
    fun describe(): String =
        "$model\nL ${p(left)}${if (leftCharging) " ⚡" else ""}   " +
        "R ${p(right)}${if (rightCharging) " ⚡" else ""}   " +
        "Case ${p(case)}${if (caseCharging) " ⚡" else ""}"
}

/** Parses Apple "proximity pairing" BLE advertisements (company id 0x004C). */
object PodsParser {
    fun parse(d: ByteArray): PodsState? {
        if (d.size < 27 || d[0] != 0x07.toByte()) return null
        fun b(i: Int) = d[i].toInt() and 0xFF
        val modelId = (b(3) shl 8) or b(4)
        val model = when (modelId) {
            0x0220 -> "AirPods (1st gen)"
            0x0F20 -> "AirPods (2nd gen)"
            0x1320 -> "AirPods (3rd gen)"
            0x0E20 -> "AirPods Pro"
            0x1420 -> "AirPods Pro 2"
            0x2420 -> "AirPods Pro 2 (USB-C)"
            0x0A20 -> "AirPods Max"
            else -> "AirPods"
        }
        val flipped = ((b(5) shr 4) and 0x02) == 0
        val hi = b(6) shr 4
        val lo = b(6) and 0x0F
        val left = if (flipped) hi else lo
        val right = if (flipped) lo else hi
        val flags = b(7) shr 4
        val case = b(7) and 0x0F
        fun pct(n: Int) = if (n > 10) -1 else n * 10
        return PodsState(
            model, pct(left), pct(right), pct(case),
            leftCharging = (flags and (if (flipped) 0x01 else 0x02)) != 0,
            rightCharging = (flags and (if (flipped) 0x02 else 0x01)) != 0,
            caseCharging = (flags and 0x04) != 0
        )
    }
}
