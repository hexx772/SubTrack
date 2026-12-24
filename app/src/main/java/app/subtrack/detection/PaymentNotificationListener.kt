package app.subtrack.detection

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.subtrack.R
import app.subtrack.appContainer
import app.subtrack.domain.SpendCategorizer
import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import app.subtrack.domain.MoneyFormatter
import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.AmountSource
import app.subtrack.domain.model.AppSettings
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind
import app.subtrack.domain.model.SubscriptionStatus
import app.subtrack.work.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Opt-in listener that parses bank / wallet / store notifications and feeds the Detected inbox.
 * Raw notification text is never logged and never leaves the device.
 */
class PaymentNotificationListener : NotificationListenerService() {

    private var scope: CoroutineScope = newScope()
    private val recurringDetector by lazy { RecurringDetector(applicationContext) }
    private val resolver by lazy { TransactionResolver(BalanceTracker(PrefsBalanceStore(applicationContext))) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ensureScope()
    }

    override fun onListenerDisconnected() {
        scope.cancel()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        val flags = notification.flags
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val channelId = notification.channelId
        val category = notification.category

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val lineList = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty()
        val lines = lineList.joinToString("\n").ifEmpty { null }
        val messages = readMessages(extras)
        val now = System.currentTimeMillis()
        val explicitTime = EventTime.explicit(notification.`when`, lastMessageTime(extras))
        if (EventTime.isStale(explicitTime, now)) return // re-post of an old message (update / listener reconnect)
        val eventTime = EventTime.resolve(explicitTime, sbn.postTime, now)

        val body = listOfNotNull(bigText ?: text, lines)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val fields = NotificationFields(title, text, bigText, lineList, messages)
        val candidateText = fields.candidates().joinToString("\n")
        if (candidateText.isBlank()) return

        val sourcePackage = sbn.packageName.orEmpty()
        if (!PaymentSources.isWhitelisted(sourcePackage) && !ChargeParser.looksLikeCharge(candidateText) &&
            !ChargeParser.looksLikeTransaction(candidateText) && !ChargeParser.hasMoney(candidateText)
        ) {
            return
        }

        val key = sbn.key
        ensureScope().launch {
            try {
                process(
                    sourcePackage, key, channelId, category, title, body, fields,
                    eventTime,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Detection must never crash the listener; raw text is intentionally not logged.
            }
        }
    }

    /** Own timestamp of the latest MessagingStyle message, or null. */
    private fun lastMessageTime(extras: android.os.Bundle): Long? = try {
        extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.filterIsInstance<android.os.Bundle>()?.lastOrNull()
            ?.getLong("time", 0L)?.takeIf { it > 0 }
    } catch (e: Exception) {
        null
    }

    /** Texts of a MessagingStyle notification (SMS apps, messengers), oldest first. */
    private fun readMessages(extras: android.os.Bundle): List<String> {
        val raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return try {
            // Message bundles carry the body under "text"; parsed manually because the platform helper needs API 30.
            raw.filterIsInstance<android.os.Bundle>()
                .mapNotNull { it.getCharSequence("text")?.toString() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun process(
        sourcePackage: String,
        notificationKey: String?,
        channelId: String?,
        category: String?,
        title: String?,
        body: String,
        fields: NotificationFields,
        postTime: Long,
    ) {
        val container = applicationContext.appContainer
        val settings = container.settingsRepository.current()

        // The user's choice about this app always wins.
        val choice = container.sourceRepository.choice(sourcePackage)
        if (choice != null && !choice.on) return
        val known = SourceApps.isKnownBank(applicationContext, sourcePackage)
        val records = choice?.on == true || known

        // v4: marketing channels / categories are never operations.
        if (NotificationMeta.isPromotional(channelId, category)) {
            if (records) noteMiss(sourcePackage, postTime, fields, MissReason.AD)
            return
        }

        // v4: "this is not an operation" rules the user taught (package + channel + text shape).
        val shapeHash = NotificationShape.hash(fields.candidates().joinToString("\n"))
        if (shapeHash != null &&
            AmountRuleMatcher.isIgnored(container.amountRuleRepository.ignoreRules(), sourcePackage, channelId, shapeHash)
        ) return

        // Spending tracking (v2) is independent of subscription detection; a failure here must not block the latter.
        if (settings.spendingTrackingEnabled) {
            try {
                val eligible = choice == null && !known && SourceApps.mayBeBank(applicationContext, sourcePackage)
                val chat = category == Notification.CATEGORY_MESSAGE || category == Notification.CATEGORY_EMAIL ||
                    fields.messages.isNotEmpty()
                when (SourcePolicy.action(choice, known, eligible)) {
                    SourcePolicy.Action.RECORD -> {
                        // An app that added itself keeps needing an operation word.
                        val bare = !chat && choice?.auto != true &&
                            SourceApps.allowsBare(applicationContext, sourcePackage)
                        val recorded = recordTransaction(
                            sourcePackage, notificationKey, channelId, shapeHash, fields, postTime, settings,
                            bare = bare,
                        )
                        // A parsed operation that was not stored (type switched off) is not a parsing problem.
                        if (!recorded && ChargeParser.parseTransaction(fields.legacyBody(), fields.title) == null) {
                            val reason = MessageChecks.missReason(fields.candidates().joinToString("\n"))
                            if (reason != null) noteMiss(sourcePackage, postTime, fields, reason)
                        }
                    }
                    SourcePolicy.Action.AUTO_ADD ->
                        if (!chat && MessageChecks.looksLikeBankOperation(fields)) {
                            recordTransaction(
                                sourcePackage, notificationKey, channelId, shapeHash, fields, postTime, settings,
                                autoAdd = true,
                            )
                        }
                    SourcePolicy.Action.SKIP -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("SubTrackTx", "recordTransaction failed: " + e.javaClass.simpleName)
            }
        }

        if (!settings.notificationDetectionEnabled || body.isBlank()) return

        val parsed = ChargeParser.parse(body, title) ?: return
        val service = parsed.service
        val merchant = service?.name ?: parsed.merchant ?: return
        val merchantKey = RecurringRules.merchantKey(merchant)

        val alreadyTracked = container.subscriptionRepository.getAll().any { sub ->
            sub.status != SubscriptionStatus.CANCELLED &&
                ((service != null && sub.serviceKey == service.key) ||
                    RecurringRules.merchantKey(sub.name) == merchantKey)
        }
        if (alreadyTracked) return

        val amount = parsed.amount
        val currency = parsed.currency
        val subscriptionLike = parsed.isLikelySubscription &&
            (amount != null || (service != null && ChargeParser.hasSubscriptionWords(body)))

        val shouldAdd = when {
            subscriptionLike -> true
            amount != null && currency != null ->
                recurringDetector.recordAndCheck(merchant, amount, currency)
            else -> false
        }
        if (!shouldAdd) return

        val id = container.detectedChargeRepository.add(
            DetectedCharge(
                merchant = merchant,
                serviceKey = service?.key,
                amount = amount,
                currency = currency,
                sourceApp = sourcePackage,
                rawText = body.take(RAW_TEXT_LIMIT),
                kind = DetectionKind.NOTIFICATION,
            ),
        ) ?: return

        val amountText = if (amount != null && currency != null) {
            runCatching { MoneyFormatter.format(amount, currency) }.getOrNull()
        } else {
            null
        }
        NotificationHelper.postDetected(applicationContext, id, merchant, amountText)
    }

    /** Keeps the message for the opt-in diagnostics list (a no-op while it is off). Never logged. */
    private fun noteMiss(sourcePackage: String, time: Long, fields: NotificationFields, reason: MissReason) {
        val text = fields.candidates().joinToString("\n")
        // One-time codes and login notices are never kept.
        if (MessageChecks.missReason(text) == null) return
        applicationContext.appContainer.diagnostics.add(MissedMessage(sourcePackage, time, reason, text))
    }

    /**
     * Resolves the notification into a money movement (v3 amount recovery, see [TransactionResolver]) and stores it
     * without raw text; duplicates are dropped by the repository. An amount-less purchase is stored with
     * `needsAmount` and the user is asked for the amount; a re-post of the same notification key that now carries an
     * amount fills that row in instead of inserting a second one.
     */
    private suspend fun recordTransaction(
        sourcePackage: String,
        notificationKey: String?,
        channelId: String?,
        shapeHash: String?,
        fields: NotificationFields,
        postTime: Long,
        settings: AppSettings,
        bare: Boolean = false,
        /** Unknown app with a strong match: it joins the list, switched on, and the user is told once. */
        autoAdd: Boolean = false,
    ): Boolean = txLock.withLock {
        val container = applicationContext.appContainer
        val repo = container.transactionRepository
        val now = System.currentTimeMillis()
        pruneExpiredPending(now)

        val rules = container.amountRuleRepository.amountRules()
        val resolution = resolver.resolve(
            fields, sourcePackage, postTime, settings.trackExpenses, settings.trackIncome, rules, bare = bare,
        )
        val pending = notificationKey?.let { PENDING[it] }

        if (resolution is Resolution.None) return@withLock false

        if (resolution is Resolution.NeedsAmount && pending != null &&
            sameMerchant(pending.merchant, resolution.merchant)
        ) {
            return@withLock true // the same notification, updated but still without an amount
        }

        if (resolution is Resolution.Resolved && pending != null && notificationKey != null) {
            val row = repo.get(pending.id)
            val compatible = resolution.merchant == null || sameMerchant(pending.merchant, resolution.merchant)
            if (row != null && row.needsAmount && row.type == resolution.type && compatible) {
                repo.setAmount(pending.id, resolution.amount, resolution.currency, resolution.amountSource)
                resolution.rule?.let { container.amountRuleRepository.markUsed(it.id) }
                PENDING.remove(notificationKey)
                NotificationHelper.cancelAmountPrompt(applicationContext, pending.id)
                return@withLock true
            }
            PENDING.remove(notificationKey)
        }

        val type: TxType
        val amount: Double
        val currency: String
        val merchantOrNull: String?
        val service: app.subtrack.domain.catalog.KnownService?
        val needsAmount: Boolean
        var amountSource = AmountSource.PARSED
        var ruleHit: AmountRule? = null
        when (resolution) {
            is Resolution.Resolved -> {
                type = resolution.type; amount = resolution.amount; currency = resolution.currency
                merchantOrNull = resolution.merchant; service = resolution.service; needsAmount = false
                amountSource = resolution.amountSource; ruleHit = resolution.rule
            }
            is Resolution.NeedsAmount -> {
                type = TxType.EXPENSE; amount = 0.0; currency = resolution.currencyHint ?: settings.baseCurrency
                merchantOrNull = resolution.merchant; service = resolution.service; needsAmount = true
            }
            Resolution.None -> return@withLock false
        }

        val merchant = merchantOrNull
            ?: getString(if (type == TxType.EXPENSE) R.string.tx_default_expense else R.string.tx_default_income)
        val merchantKey = RecurringRules.merchantKey(merchant)

        val linked = if (type == TxType.EXPENSE) {
            container.subscriptionRepository.getAll().firstOrNull { sub ->
                sub.status != SubscriptionStatus.CANCELLED &&
                    ((service != null && sub.serviceKey == service.key) ||
                        (merchantKey.isNotEmpty() && RecurringRules.merchantKey(sub.name) == merchantKey))
            }
        } else {
            null
        }

        val fullText = fields.candidates().joinToString("\n")
        var category = if (linked != null) {
            SpendCategory.SUBSCRIPTIONS
        } else {
            SpendCategorizer.categorize(merchant, fullText, type, isKnownSubscription = false)
        }
        if (category == SpendCategory.OTHER && service != null && type == TxType.EXPENSE) {
            category = SpendCategorizer.fromServiceCategory(service.category)
        }
        ruleHit?.category?.let { if (linked == null) category = it }

        val tx = Transaction(
            type = type,
            amount = amount,
            currency = currency,
            merchant = merchant,
            category = category,
            timestamp = postTime,
            source = TxSource.NOTIFICATION,
            sourceApp = sourcePackage,
            subscriptionId = linked?.id,
            rawHash = TransactionHash.compute(fullText, sourcePackage, postTime, notificationKey.orEmpty()),
            needsAmount = needsAmount,
            sourceChannel = channelId?.take(CHANNEL_MAX),
            shapeHash = shapeHash,
            amountSource = amountSource,
        )
        if (autoAdd) {
            // Only what the message itself says: no guessed or remembered amounts for an app nobody vouched for.
            if (needsAmount || amountSource != AmountSource.PARSED) return@withLock false
            if (container.sourceRepository.autoAdd(sourcePackage, postTime)) {
                NotificationHelper.postSourceAdded(
                    applicationContext, sourcePackage, SourceApps.label(applicationContext, sourcePackage),
                )
            }
        }
        val generic = GENERIC_NAMES.mapTo(HashSet()) { getString(it) }
        val id = repo.insertDetected(tx, notificationKey, generic)
        if (id != null && ruleHit != null) container.amountRuleRepository.markUsed(ruleHit.id)
        if (id != null && needsAmount) {
            if (notificationKey != null) PENDING[notificationKey] = Pending(id, merchant, now)
            NotificationHelper.postAmountPrompt(applicationContext, id, merchant, currency)
        }
        true
    }

    private fun sameMerchant(a: String, b: String?): Boolean =
        b != null && RecurringRules.merchantKey(a) == RecurringRules.merchantKey(b)

    private fun pruneExpiredPending(now: Long) {
        PENDING.entries.removeAll { now - it.value.createdAt > PENDING_MS }
    }

    private fun ensureScope(): CoroutineScope {
        if (!scope.isActive) scope = newScope()
        return scope
    }

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** An amount-less row waiting for the same notification to be updated with an amount. */
    private class Pending(val id: Long, val merchant: String, val createdAt: Long)

    private companion object {
        val GENERIC_NAMES = listOf(R.string.tx_default_expense, R.string.tx_default_income)
        const val RAW_TEXT_LIMIT = 300
        const val CHANNEL_MAX = 100
        const val PENDING_MS = 3L * 60 * 1000

        /** sbn.key -> amount-less transaction; static because the service object may be recreated. */
        val PENDING = java.util.concurrent.ConcurrentHashMap<String, Pending>()
        val txLock = kotlinx.coroutines.sync.Mutex()
    }
}
