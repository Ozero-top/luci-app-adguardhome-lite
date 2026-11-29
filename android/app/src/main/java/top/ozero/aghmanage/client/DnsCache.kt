package top.ozero.aghmanage.client

/**
 * 手机端 DNS 应答缓存。
 *
 * 只缓存未被截断且 TTL 有效的应答，命中时由调用方改写事务 ID，
 * 避免同一个 socket 复用场景下把旧 ID 的报文回给新请求。
 */
object DnsCache {

    private const val MAX_ENTRIES = 512
    private const val MAX_TTL_SECONDS = 600

    private class Entry(val payload: ByteArray, val expireAt: Long)

    private val entries = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
            size > MAX_ENTRIES
    }

    private val lock = Any()

    fun key(name: String, type: Int): String = "$type|${name.lowercase()}"

    fun get(key: String): ByteArray? = synchronized(lock) {
        val entry = entries[key] ?: return null
        if (entry.expireAt <= System.currentTimeMillis()) {
            entries.remove(key)
            return null
        }
        entry.payload
    }

    fun put(key: String, payload: ByteArray, ttlSeconds: Int) {
        if (ttlSeconds <= 0) return
        val ttl = ttlSeconds.coerceAtMost(MAX_TTL_SECONDS)
        val entry = Entry(
            payload.copyOf(),
            System.currentTimeMillis() + ttl * 1000L
        )
        synchronized(lock) { entries[key] = entry }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
