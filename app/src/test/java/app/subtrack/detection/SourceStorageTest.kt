package app.subtrack.detection

import app.subtrack.domain.model.SpendCategory
import app.subtrack.domain.model.Transaction
import app.subtrack.domain.model.TxSource
import app.subtrack.domain.model.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SourceStorageTest {

    @get:Rule val folder = TemporaryFolder()

    private val wallet = "com.google.android.apps.walletnfcrel"
    private val bank = "kz.tsb.app24"
    private val t0 = 1_700_000_000_000L
    private val sec = 1_000L

    /** The repository's table, in memory. */
    private class Rows : DetectedInserter.Table {
        val all = ArrayList<Transaction>()
        private var lastId = 0L
        override suspend fun similar(tx: Transaction, window: Long) = all.filter {
            it.type == tx.type && it.currency == tx.currency && it.amount == tx.amount &&
                kotlin.math.abs(it.timestamp - tx.timestamp) <= window
        }

        override suspend fun insert(tx: Transaction): Long {
            if (all.any { it.rawHash == tx.rawHash }) return -1
            val id = ++lastId
            all += tx.copy(id = id)
            return id
        }

        override suspend fun update(tx: Transaction) {
            all[all.indexOfFirst { it.id == tx.id }] = tx
        }
    }

    private val rows = Rows()
    private val inserter = DetectedInserter(ReportLedger(InMemoryBalanceStore()))

    private fun report(app: String, at: Long, key: String, merchant: String = "Test Minimarket") = runBlocking {
        val text = if (app == wallet) "$merchant 1 050 ₸" else "Вы оплатили 1 050₸ в $merchant"
        inserter.add(
            rows,
            Transaction(
                type = TxType.EXPENSE, amount = 1050.0, currency = "KZT", merchant = merchant,
                category = SpendCategory.OTHER, timestamp = at, source = TxSource.NOTIFICATION, sourceApp = app,
                rawHash = TransactionHash.compute(text, app, at, key),
            ),
            key, setOf("Расход"),
        )
    }

    @Test fun wallet_and_bank_make_one_operation_in_either_order() {
        for ((first, second) in listOf(wallet to bank, bank to wallet)) {
            for (gap in listOf(0L, 5 * sec, 150 * sec)) {
                rows.all.clear()
                report(first, t0, "a$gap$first")
                report(second, t0 + gap, "b$gap$first")
                assertEquals("$first then $second after $gap", 1, rows.all.size)
                assertEquals(bank, rows.all.single().sourceApp) // the bank's record is the richer one
                rows.all.clear()
            }
        }
    }

    @Test fun two_equal_purchases_from_both_sources_are_two_operations() {
        val orders = listOf(
            listOf(wallet, bank, wallet, bank),
            listOf(wallet, wallet, bank, bank),
            listOf(bank, bank, wallet, wallet),
        )
        for ((n, order) in orders.withIndex()) {
            rows.all.clear()
            order.forEachIndexed { i, app -> report(app, t0 + n * 10_000_000 + i * 10 * sec, "k$n-$i") }
            assertEquals(order.toString(), 2, rows.all.size)
        }
    }

    @Test fun two_equal_purchases_from_one_source_both_stay() {
        report(bank, t0, "k1")
        report(bank, t0 + 20 * sec, "k2")
        assertEquals(2, rows.all.size)
    }

    @Test fun a_repost_of_one_notification_is_not_a_second_purchase() {
        report(bank, t0, "k1")
        report(bank, t0, "k1")
        report(bank, t0 + 40 * sec, "k1")
        assertEquals(1, rows.all.size)
    }

    @Test fun different_shops_from_two_sources_stay_apart() {
        report(wallet, t0, "a", "Magnum")
        report(bank, t0 + sec, "b", "Small")
        assertEquals(2, rows.all.size)
    }

    @Test fun merged_operation_remembers_both_sources() {
        report(wallet, t0, "a")
        report(bank, t0 + sec, "b")
        assertEquals(setOf(wallet, bank), inserter.ledger.sources(rows.all.single().id))
    }

    @Test fun either_source_alone_still_records() {
        report(wallet, t0, "a")
        report(bank, t0 + 10_000_000, "b")
        assertEquals(listOf(wallet, bank), rows.all.map { it.sourceApp })
    }

    @Test fun diagnostics_is_off_by_default_keeps_twenty_for_a_week_and_deletes_on_off() {
        val file = File(folder.root, "d.json")
        val store = DiagnosticsStore(file)
        val now = System.currentTimeMillis()
        fun miss(i: Int, at: Long) = MissedMessage(bank, at, MissReason.NO_OPERATION, "text $i")
        store.add(miss(0, now), now)
        assertTrue(store.state.value.entries.isEmpty() && !file.exists())
        store.setEnabled(true)
        repeat(25) { store.add(miss(it, now), now) }
        assertEquals(20, store.state.value.entries.size)
        assertEquals("text 24", DiagnosticsStore(file).state.value.entries.first().text)
        store.prune(now + DiagnosticsStore.MAX_AGE_MS + 1)
        assertTrue(store.state.value.entries.isEmpty())
        store.add(miss(1, now), now)
        store.setEnabled(false)
        assertTrue(store.state.value.entries.isEmpty() && !file.exists())
    }

    @Test fun every_known_bank_is_visible_in_the_manifest() {
        val manifest = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .map(::File).first { it.exists() }.readText()
        // The launcher intent makes every bank app visible, whatever its package.
        assertTrue(Regex("""android\.intent\.action\.MAIN"\s*/>\s*<category android:name="android\.intent\.category\.LAUNCHER"\s*/>\s*</intent>""")
            .containsMatchIn(manifest.substringAfter("<queries>").substringBefore("</queries>")))
        PaymentSources.VERIFIED.forEach { assertTrue(it, "<package android:name=\"$it\" />" in manifest) }
    }
}
