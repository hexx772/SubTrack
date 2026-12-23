package app.subtrack.detection

import android.content.Context
import android.content.Intent
import app.subtrack.appContainer
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind

object ShareIntentHandler {
    private const val MERCHANT_FALLBACK_LENGTH = 40
    private const val RAW_TEXT_LIMIT = 500

    /**
     * Parses text shared into the app (ACTION_SEND text/plain) and stores a SHARED_TEXT suggestion.
     * @return the new DetectedCharge id, or null if nothing usable was found or it is a duplicate.
     */
    suspend fun handle(context: Context, intent: Intent): Long? {
        if (intent.action != Intent.ACTION_SEND) return null
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return null
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }

        val parsed = ChargeParser.parse(text, subject, lenient = true) ?: return null
        if (parsed.amount == null && parsed.service == null) return null

        val merchant = parsed.service?.name
            ?: parsed.merchant
            ?: (subject ?: text).lineSequence().firstOrNull { it.isNotBlank() }
                ?.trim()?.take(MERCHANT_FALLBACK_LENGTH)?.trim()
            ?: return null

        return context.applicationContext.appContainer.detectedChargeRepository.add(
            DetectedCharge(
                merchant = merchant,
                serviceKey = parsed.service?.key,
                amount = parsed.amount,
                currency = parsed.currency,
                rawText = text.take(RAW_TEXT_LIMIT),
                kind = DetectionKind.SHARED_TEXT,
            ),
        )
    }
}
