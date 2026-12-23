package app.subtrack.detection

import java.security.MessageDigest

/** Dedupe key of an auto-detected transaction: sha-256(normalized text | package | minute bucket). Raw text is not kept. */
object TransactionHash {
    private val SPACES = Regex("""\s+""")

    fun normalizeText(text: String): String = text.lowercase().replace('ё', 'е').replace(SPACES, " ").trim()

    fun compute(text: String, sourcePackage: String, timestampMillis: Long): String {
        val input = normalizeText(text) + "|" + sourcePackage + "|" + (timestampMillis / 60_000L)
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
