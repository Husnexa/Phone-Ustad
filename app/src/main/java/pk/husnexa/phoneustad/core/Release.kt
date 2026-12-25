package pk.husnexa.phoneustad.core

/** One published version of the app. What the server says is not trusted: [of] accepts only the expected shape. */
data class Release(val version: String, val url: String, val size: Long, val sha256: String?) {
    companion object {
        const val MAX_SIZE = 60_000_000L
        private val versionShape = Regex("[vV]?(\\d{1,4}(?:\\.\\d{1,4}){0,3})")
        private val shaShape = Regex("sha256:([0-9a-f]{64})")
        private val fileShape = Regex("[A-Za-z0-9._/-]{1,200}\\.apk")

        /** [places]: the only addresses a file may come from. */
        fun of(tag: String, url: String, size: Long, digest: String?, places: List<String>): Release? {
            val version = versionShape.matchEntire(tag)?.groupValues?.get(1) ?: return null
            val files = places.firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return null
            if (!fileShape.matches(url.drop(files.length)) || ".." in url) return null
            if (size !in 1..MAX_SIZE) return null
            return Release(version, url, size, digest?.let { shaShape.matchEntire(it)?.groupValues?.get(1) ?: return null })
        }

        /** Compares the numbers, so 0.10 is newer than 0.9. Text after a dash is ignored. */
        fun isNewer(a: String, than: String): Boolean {
            val x = numbers(a); val y = numbers(than)
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = (x.getOrNull(i) ?: 0) - (y.getOrNull(i) ?: 0)
                if (d != 0) return d > 0
            }
            return false
        }
        private fun numbers(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    }
}
