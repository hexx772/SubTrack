package app.subtrack.data.db

import app.subtrack.domain.model.AmountRule
import app.subtrack.domain.model.BillingCycle
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.Subscription
import app.subtrack.domain.model.Transaction

fun SubscriptionEntity.toDomain() = Subscription(
    id = id, name = name, serviceKey = serviceKey, price = price, currency = currency,
    cycle = BillingCycle(cycleCount, cycleUnit), startDate = startDate, category = category,
    color = color, status = status, isTrial = isTrial, trialEndDate = trialEndDate,
    remindDaysBefore = remindDaysBefore, paymentMethod = paymentMethod, url = url, notes = notes,
    source = source, createdAt = createdAt,
)

fun Subscription.toEntity() = SubscriptionEntity(
    id = id, name = name, serviceKey = serviceKey, price = price, currency = currency,
    cycleCount = cycle.count, cycleUnit = cycle.unit, startDate = startDate, category = category,
    color = color, status = status, isTrial = isTrial, trialEndDate = trialEndDate,
    remindDaysBefore = remindDaysBefore, paymentMethod = paymentMethod, url = url, notes = notes,
    source = source, createdAt = createdAt,
)

fun DetectedChargeEntity.toDomain() = DetectedCharge(
    id = id, merchant = merchant, serviceKey = serviceKey, amount = amount, currency = currency,
    detectedAt = detectedAt, sourceApp = sourceApp, rawText = rawText, kind = kind, status = status,
)

fun DetectedCharge.toEntity() = DetectedChargeEntity(
    id = id, merchant = merchant, serviceKey = serviceKey, amount = amount, currency = currency,
    detectedAt = detectedAt, sourceApp = sourceApp, rawText = rawText, kind = kind, status = status,
)

fun TransactionEntity.toDomain() = Transaction(
    id = id, type = type, amount = amount, currency = currency, merchant = merchant, category = category,
    timestamp = timestamp, note = note, source = source, sourceApp = sourceApp, subscriptionId = subscriptionId,
    rawHash = rawHash, needsAmount = needsAmount,
    sourceChannel = sourceChannel, shapeHash = shapeHash, amountSource = amountSource,
)

fun Transaction.toEntity() = TransactionEntity(
    id = id, type = type, amount = amount, currency = currency, merchant = merchant, category = category,
    timestamp = timestamp, note = note, source = source, sourceApp = sourceApp, subscriptionId = subscriptionId,
    rawHash = rawHash, needsAmount = needsAmount,
    sourceChannel = sourceChannel, shapeHash = shapeHash, amountSource = amountSource,
)

fun AmountRuleEntity.toDomain() = AmountRule(
    id = id, kind = kind, merchantKey = merchantKey, sourcePackage = sourcePackage, channelId = channelId,
    shapeHash = shapeHash, label = label, amount = amount, currency = currency, category = category,
    createdAt = createdAt, useCount = useCount,
)

fun AmountRule.toEntity() = AmountRuleEntity(
    id = id, kind = kind, merchantKey = merchantKey, sourcePackage = sourcePackage, channelId = channelId,
    shapeHash = shapeHash, label = label, amount = amount, currency = currency, category = category,
    createdAt = createdAt, useCount = useCount,
)
