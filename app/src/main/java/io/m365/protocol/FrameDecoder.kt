package io.m365.protocol

class FrameDecoder {
    private val bytes = ArrayList<Int>(40)

    fun clear() = bytes.clear()

    fun push(chunk: ByteArray, expected: Block): List<Map<ScooterRegisterMap, Double?>> {
        val result = mutableListOf<Map<ScooterRegisterMap, Double?>>()
        if (chunk.size > 512) {
            clear()
            return result
        }
        val header = listOf(85, 170, expected.size + 2, expected.reply, 1, expected.start)
        for (b in chunk) {
            bytes.add(b.toInt() and 255)
            while (bytes.isNotEmpty()) {
                if ((0 until minOf(6, bytes.size)).any { bytes[it] != header[it] }) {
                    bytes.removeAt(0)
                    continue
                }
                if (bytes.size < expected.size + 8) break
                val n = bytes.size - 2
                if ((bytes.subList(2, n).sum() xor 65535) != bytes[n] + 256 * bytes[n + 1]) {
                    bytes.removeAt(0)
                    continue
                }
                val payload = bytes.subList(6, n)
                result +=
                    ScooterRegisterMap.entries
                        .filter { it.block == expected }
                        .associateWith { it.decode(payload) }
                clear()
            }
        }
        return result
    }
}
