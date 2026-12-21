package io.m365.protocol

enum class Evidence {
    VERIFIED_STANDARD,
    VERIFIED_SHFW,
    OPTIONAL_UNVERIFIED,
    UNAVAILABLE,
}

enum class Block(val target: Int, val reply: Int, val start: Int, val size: Int) {
    DRIVE(0x20, 0x23, 0xb0, 32),
    BATTERY(0x22, 0x25, 0x31, 10);

    fun request(): ByteArray {
        val body = listOf(3, target, 1, start, size)
        val check = body.sum() xor 65535
        return (listOf(85, 170) + body + listOf(check, check shr 8))
            .map { it.toByte() }
            .toByteArray()
    }
}

enum class Format {
    U8,
    U16,
    I16,
    U32,
}

enum class ScooterRegisterMap(
    val block: Block,
    val address: Int,
    val type: Format,
    val multiplier: Double,
    val unit: String,
    val range: ClosedFloatingPointRange<Double>,
) {
    SOC(Block.DRIVE, 0xb4, Format.U16, 1.0, "%", 0.0..100.0),
    SPEED(Block.DRIVE, 0xb5, Format.U16, .001, "km/h", 0.0..65.535),
    ODO(Block.DRIVE, 0xb7, Format.U32, .001, "km", 0.0..4294967.295),
    FRAME(Block.DRIVE, 0xbb, Format.U16, .1, "°C", 0.0..130.0),
    CURRENT(Block.BATTERY, 0x33, Format.I16, .01, "A", -100.0..100.0),
    VOLTAGE(Block.BATTERY, 0x34, Format.U16, .01, "V", 20.0..45.0),
    CELL(Block.BATTERY, 0x35, Format.U8, 1.0, "°C", -20.0..100.0);

    val evidence = Evidence.VERIFIED_STANDARD
    val source =
        "M365 1.3.4 · CamiAlfa/M365-BLE-PROTOCOL@ade00c3 protocolo + m365_register_map.h; see PROTOCOL.md"

    fun decode(data: List<Int>): Double? {
        val i = (address - block.start) * 2
        val u = data[i] + 256 * data[i + 1]
        val value =
            when (type) {
                Format.U8 -> data[i] - 20.0
                Format.U16 -> u.toDouble()
                Format.I16 -> u.toShort().toDouble()
                Format.U32 -> u + 65536.0 * data[i + 2] + 16777216.0 * data[i + 3]
            } * multiplier
        return value.takeIf { it in range }
    }
}

fun interface AuthenticationAdapter {
    fun accepts(plaintextConfirmed: Boolean): Boolean
}

object LegacyOnly : AuthenticationAdapter {
    override fun accepts(plaintextConfirmed: Boolean) = plaintextConfirmed
}
