package top.ozero.aghmanage.client

/** 极简 DNS 报文解析 / 构造，只处理查询问题段与错误响应。 */
object DnsPacket {

    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3

    class Query(
        val id: Int,
        val flags: Int,
        val name: String,
        val type: Int,
        val questionEnd: Int,
        val payload: ByteArray
    )

    fun parse(payload: ByteArray): Query? {
        if (payload.size < 12) return null
        val questions = u16(payload, 4)
        if (questions < 1) return null

        var pos = 12
        val name = StringBuilder()
        var labels = 0
        while (pos < payload.size) {
            val length = payload[pos].toInt() and 0xff
            pos++
            if (length == 0) break
            if (length and 0xc0 != 0) return null
            if (length > 63 || pos + length > payload.size || labels++ > 32) return null
            if (name.isNotEmpty()) name.append('.')
            name.append(String(payload, pos, length, Charsets.US_ASCII))
            pos += length
        }
        if (pos + 4 > payload.size) return null

        val type = u16(payload, pos)
        return Query(
            id = u16(payload, 0),
            flags = u16(payload, 2),
            name = name.toString(),
            type = type,
            questionEnd = pos + 4,
            payload = payload
        )
    }

    /** 生成 NXDOMAIN / SERVFAIL 响应，保留原问题段。 */
    fun errorResponse(query: Query, rcode: Int): ByteArray {
        val flags = (query.flags and 0x0100) or 0x8080 or (rcode and 0x0f)
        val out = ByteArray(query.questionEnd)
        System.arraycopy(query.payload, 0, out, 0, 12)
        out[2] = (flags ushr 8).toByte()
        out[3] = flags.toByte()
        for (i in 6..11) out[i] = 0
        System.arraycopy(query.payload, 12, out, 12, query.questionEnd - 12)
        return out
    }

    /** TC 置位表示响应被截断，此时不应缓存。 */
    fun isTruncated(payload: ByteArray): Boolean =
        payload.size >= 4 && (payload[2].toInt() and 0x02) != 0

    /** 缓存命中时把旧报文的事务 ID 改写为当前请求的 ID。 */
    fun withId(payload: ByteArray, id: Int): ByteArray {
        if (payload.size < 2) return payload
        val out = payload.copyOf()
        out[0] = (id ushr 8).toByte()
        out[1] = id.toByte()
        return out
    }

    /** 返回应答段中的最小 TTL（秒），无法解析或无应答时返回 0。 */
    fun minTtl(payload: ByteArray): Int {
        if (payload.size < 12) return 0
        val questions = u16(payload, 4)
        val answers = u16(payload, 6)
        var pos = 12
        repeat(questions) {
            pos = skipName(payload, pos) + 4
            if (pos > payload.size) return 0
        }
        var min = Int.MAX_VALUE
        repeat(answers) {
            if (pos >= payload.size) return if (min == Int.MAX_VALUE) 0 else min
            pos = skipName(payload, pos)
            if (pos + 10 > payload.size) return if (min == Int.MAX_VALUE) 0 else min
            val ttl = ((payload[pos + 4].toInt() and 0xff) shl 24) or
                ((payload[pos + 5].toInt() and 0xff) shl 16) or
                ((payload[pos + 6].toInt() and 0xff) shl 8) or
                (payload[pos + 7].toInt() and 0xff)
            val rdLength = u16(payload, pos + 8)
            if (ttl < min) min = ttl
            pos += 10 + rdLength
        }
        return if (min == Int.MAX_VALUE) 0 else min
    }

    private fun skipName(bytes: ByteArray, start: Int): Int {
        var pos = start
        while (pos < bytes.size) {
            val length = bytes[pos].toInt() and 0xff
            if (length == 0) return pos + 1
            if (length and 0xc0 == 0xc0) return (pos + 2).coerceAtMost(bytes.size)
            pos += 1 + length
        }
        return bytes.size
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)
}
