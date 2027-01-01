package kere.app

import kere.app.data.Balances
import kere.app.data.applyImport
import kere.app.data.exportXlsx
import kere.app.data.newAccounts
import kere.app.data.planImport
import kere.app.data.templateXlsx
import kere.app.data.undoImport
import kere.importer.Flow
import kere.importer.SheetReading
import kere.importer.SheetRow
import kere.importer.readSheet
import kere.money.AccountKind
import kere.money.Category
import kere.money.Origin
import kere.money.Sample
import kere.money.Store
import kere.money.addAccount
import kere.money.addPayment
import kere.money.monthState
import kere.money.setPlan
import kere.money.ym
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The sheet example in section 16 of the spec, carried through plan, save and undo. */
class ImportFlowTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun day(d: Int) = LocalDate.of(2027, 1, d)
    private fun row(n: Int, d: Int, text: String, rupees: Long, account: String, flow: Flow = Flow.OUT) = SheetRow(n, day(d), text, rupees * 100, flow, account)

    private val recorded: Store = run {
        var s = Store().setPlan(day(1).ym, 1_00_000_00, 0).addAccount("HDFC 1234", AccountKind.BANK, "HDFC", "1234").addAccount("ICICI 9876", AccountKind.CARD, "ICICI", "9876")
        val hdfc = s.accounts[0].id
        val icici = s.accounts[1].id
        s = s.addPayment(Sample.payment("Ramesh Kirana", 650, day(5)).copy(accountId = hdfc))
        s = s.addPayment(Sample.payment("Tea Stall", 20, day(5)))
        s = s.addPayment(Sample.payment("Amazon Pay In", 899, day(9)).copy(accountId = icici))
        s.addPayment(Sample.payment("Croma", 8_499, day(12)).copy(accountId = hdfc))
    }
    private val rows = listOf(
        row(2, 1, "Opening marker", 1, "HDFC 1234", Flow.IN), row(3, 5, "Ramesh Kumar", 650, "HDFC 1234"), row(4, 5, "Tea Stall", 20, "HDFC 1234"), row(5, 5, "Tea Stall", 20, "HDFC 1234"),
        row(6, 11, "Amazon", 899, "ICICI 9876"), row(7, 20, "Bus Pass", 500, "HDFC 1234"), row(8, 31, "Closing marker", 1, "HDFC 1234", Flow.IN),
    )
    private val today = day(31)

    @Test fun `three matched, new rows added, one to check, then undone exactly`() {
        val plan = recorded.planImport("january.xlsx", rows, emptyMap(), emptyMap())
        assertEquals(3, plan.matching.matched.size)
        assertEquals(listOf("Croma"), plan.matching.toCheck.map { it.payee })
        assertEquals(listOf("Opening marker", "Tea Stall", "Bus Pass", "Closing marker"), plan.matching.added.map { it.description })
        val (after, batch) = recorded.applyImport(plan, emptyMap(), 0, zone)
        assertEquals(recorded.payments.size + 4, after.payments.size)
        assertTrue(after.payments.first { it.payee == "Croma" }.toCheck)
        assertEquals("the tea stall payment gets its account", "HDFC 1234", after.account(after.payments.first { it.payee == "Tea Stall" }.accountId)?.name)
        assertEquals(Origin.SHEET, after.payments.last().origin)
        assertEquals(recorded.monthState(today).spentPaise + 520_00, after.monthState(today).spentPaise)
        val undone = after.undoImport(batch)
        assertEquals(recorded.payments, undone.payments)
        assertEquals(recorded.monthState(today), undone.monthState(today))
    }

    @Test fun `the same file again adds nothing`() {
        val first = recorded.planImport("january.xlsx", rows, emptyMap(), emptyMap())
        val (after, _) = recorded.applyImport(first, emptyMap(), 0, zone)
        val again = after.planImport("january.xlsx", rows, emptyMap(), emptyMap())
        assertEquals(rows.size, again.repeats)
        assertTrue(again.matching.added.isEmpty())
        val (twice, _) = after.applyImport(again, emptyMap(), 0, zone)
        assertEquals(after.payments, twice.payments)
    }

    @Test fun `a new account is asked about, created, and removed again by undo`() {
        val more = rows + row(9, 14, "Metro recharge", 300, "Paytm Wallet")
        assertEquals(listOf("Paytm Wallet"), recorded.newAccounts(more))
        val plan = recorded.planImport("january.xlsx", more, mapOf("Paytm Wallet" to AccountKind.WALLET), emptyMap())
        val (after, batch) = recorded.applyImport(plan, emptyMap(), 0, zone)
        assertEquals(AccountKind.WALLET, after.accounts.last().kind)
        assertEquals(Category.TRANSPORT, after.payments.first { it.payee == "Metro recharge" }.category)
        assertEquals(recorded.accounts, after.undoImport(batch).accounts)
    }

    @Test fun `balances are checked when both are given`() {
        val balances = mapOf("HDFC 1234" to Balances(10_000_00, 10_000_00 - 1_190_00 + 2_00))
        val plan = recorded.planImport("january.xlsx", rows, emptyMap(), balances)
        assertEquals("HDFC 1234 matches its statement.", plan.checks.single().message)
        val off = recorded.planImport("january.xlsx", rows, emptyMap(), mapOf("HDFC 1234" to Balances(10_000_00, 8_000_00)))
        assertTrue(off.checks.single().message.startsWith("HDFC 1234 is off by ₹"))
        assertTrue(recorded.planImport("january.xlsx", rows, emptyMap(), mapOf("HDFC 1234" to Balances(10_000_00, null))).checks.isEmpty())
        val (after, _) = recorded.applyImport(plan, balances, 0, zone)
        assertEquals(0, after.batches.single().checks.single().differencePaise)
    }

    @Test fun `the export reads back as the same payments, and the template adds nothing`() {
        val rowsBack = (readSheet(Sample.store.exportXlsx(withPlaces = false), Sample.today) as SheetReading.Rows).rows
        assertEquals(Sample.store.payments.size, rowsBack.size)
        assertEquals(Sample.store.payments.sumOf { it.paise }, rowsBack.sumOf { it.paise })
        assertEquals(setOf(""), rowsBack.map { it.account }.toSet().ifEmpty { setOf("") }.let { if (it.all(String::isEmpty)) setOf("") else it })
        assertTrue((readSheet(templateXlsx(Sample.today), Sample.today) as SheetReading.Rows).rows.isEmpty())
        assertNull(Sample.store.payments.firstOrNull { it.accountId != null })
    }
}
