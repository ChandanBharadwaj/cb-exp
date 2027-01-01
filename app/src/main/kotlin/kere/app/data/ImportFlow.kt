package kere.app.data

import kere.importer.BalanceCheck
import kere.importer.Cell
import kere.importer.Flow
import kere.importer.Matching
import kere.importer.Period
import kere.importer.Recorded
import kere.importer.SheetRow
import kere.importer.checkBalance
import kere.importer.findTransfers
import kere.importer.matchRows
import kere.importer.rowKeys
import kere.importer.writeXlsx
import kere.money.AccountKind
import kere.money.Before
import kere.money.Category
import kere.money.ImportBatch
import kere.money.Origin
import kere.money.Payment
import kere.money.StatementCheck
import kere.money.Store
import kere.money.addAccount
import kere.money.addPayment
import kere.money.askAbout
import kere.money.chooseCategory
import kere.money.isOnlinePayee
import kere.money.payeeKey
import kere.money.rollMonth
import kere.money.ym
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** The opening and closing figures the owner copied from a statement. Both are optional. */
data class Balances(val openingPaise: Long?, val closingPaise: Long?)

/** What an import would do, worked out before anything is saved. */
data class ImportPlan(
    val fileName: String,
    val rows: List<SheetRow>,
    val keys: List<String>,
    val matching: Matching,
    /** Rows of this file that an earlier import already brought in. */
    val repeats: Int,
    val transfers: Set<SheetRow>,
    val unsureTransfers: Int,
    val checks: List<BalanceCheck>,
    val kinds: Map<String, AccountKind>,
    val periods: List<Period>,
) {
    val nothingNew: Boolean get() = matching.added.isEmpty() && matching.matched.isEmpty() && matching.toCheck.isEmpty()
}

private fun Store.importedKeys(): Set<String> = batches.filterNot { it.undone }.flatMap { it.rowKeys }.toSet()

/** Account names in the sheet that the app has not seen. The owner says what kind each one is. */
fun Store.newAccounts(rows: List<SheetRow>): List<String> = rows.map { it.account }.distinct().filter { name -> accounts.none { it.name.equals(name, ignoreCase = true) } }

fun Store.planImport(fileName: String, rows: List<SheetRow>, kinds: Map<String, AccountKind>, balances: Map<String, Balances>): ImportPlan {
    val keys = rowKeys(rows)
    val seen = importedKeys()
    val periods = rows.groupBy { it.account }.map { (account, all) -> Period(account, all.minOf { it.date }, all.maxOf { it.date }) }
    val from = rows.minOf { it.date }.minusDays(3)
    val to = rows.maxOf { it.date }.plusDays(3)
    val recorded = payments.filter { it.date in from..to && !it.fromCash && it.channel != "CASH" }
        .map { Recorded(it.id, it.date, it.payee, it.paise, if (it.out) Flow.OUT else Flow.IN, account(it.accountId)?.name) }
    val matching = matchRows(rows, recorded, periods, seen)
    val transfers = findTransfers(rows)
    val checks = balances.mapNotNull { (account, b) ->
        val period = periods.find { it.account == account } ?: return@mapNotNull null
        val kind = kinds[account] ?: accounts.find { it.name.equals(account, ignoreCase = true) }?.kind ?: AccountKind.BANK
        if (b.openingPaise == null || b.closingPaise == null) null
        else checkBalance(account, kere.importer.AccountKind.valueOf(kind.name), b.openingPaise, b.closingPaise, rows, period)
    }
    return ImportPlan(fileName, rows, keys, matching, keys.count { it in seen }, transfers.sure.flatMap { listOf(it.first, it.second) }.toSet(), transfers.unsure.size, checks, kinds, periods)
}

/** Saves an import as one step. Returns the new record and the batch's id, which undoes it. */
fun Store.applyImport(plan: ImportPlan, balances: Map<String, Balances>, now: Long, zone: ZoneId): Pair<Store, Long> {
    var s = this
    val newAccounts = mutableListOf<Long>()
    for (name in newAccounts(plan.rows)) {
        newAccounts += s.nextId
        s = s.addAccount(name, plan.kinds[name] ?: AccountKind.BANK, last4 = name.takeLastWhile { it.isDigit() }.takeLast(4))
    }
    fun accountId(name: String) = s.accounts.first { it.name.equals(name, ignoreCase = true) }.id
    val changed = mutableListOf<Before>()
    for ((row, rec) in plan.matching.matched) {
        val p = s.payment(rec.id) ?: continue
        changed += Before(p.id, p.accountId, p.toCheck)
        s = s.copy(payments = s.payments.map { if (it.id == p.id) it.copy(accountId = it.accountId ?: accountId(row.account), toCheck = false) else it })
    }
    for (rec in plan.matching.toCheck) {
        val p = s.payment(rec.id) ?: continue
        if (!p.toCheck) { changed += Before(p.id, p.accountId, false); s = s.copy(payments = s.payments.map { if (it.id == p.id) it.copy(toCheck = true) else it }) }
    }
    val added = mutableListOf<Long>()
    for (row in plan.matching.added) {
        val out = row.flow == Flow.OUT
        s = s.rollMonth(row.date)
        val id = s.nextId
        val category = if (row in plan.transfers) Category.TRANSFER else s.chooseCategory(sheetPayee(row.description), out, row.paise, planIncomePaise = s.plan(row.date.ym)?.incomePaise ?: 0)
        s = s.addPayment(
            Payment(
                id = 0, at = row.date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), day = row.date.toEpochDay(), paise = row.paise, out = out,
                rawPayee = row.description, payeeKey = payeeKey(sheetPayee(row.description)), payee = sheetPayee(row.description), category = category,
                accountId = accountId(row.account), origin = Origin.SHEET, online = isOnlinePayee(row.description),
            ),
        ).askAbout(id, now)
        added += id
    }
    val checks = plan.checks.mapNotNull { c ->
        val period = plan.periods.find { it.account == c.account } ?: return@mapNotNull null
        val b = balances[c.account] ?: return@mapNotNull null
        StatementCheck(accountId(c.account), period.from.toEpochDay(), period.to.toEpochDay(), b.openingPaise ?: 0, b.closingPaise ?: 0, c.differencePaise)
    }
    val batch = ImportBatch(s.nextId, plan.fileName, now, plan.rows.size, plan.keys, added, changed, newAccounts, checks)
    return s.copy(nextId = s.nextId + 1, batches = s.batches + batch) to batch.id
}

/** Puts back exactly what an import changed: added payments go, matched ones get their old state. */
fun Store.undoImport(batchId: Long): Store {
    val b = batches.find { it.id == batchId && !it.undone } ?: return this
    val before = b.changed.associateBy { it.paymentId }
    return copy(
        payments = payments.filterNot { it.id in b.addedIds }.map { p -> before[p.id]?.let { p.copy(accountId = it.accountId, toCheck = it.toCheck) } ?: p },
        questions = questions.filterNot { it.paymentId in b.addedIds },
        accounts = accounts.filterNot { a -> a.id in b.newAccountIds && payments.none { it.accountId == a.id && it.id !in b.addedIds && before[it.id] == null } },
        batches = batches.map { if (it.id == batchId) it.copy(undone = true) else it },
    )
}

fun Store.lastImport(): ImportBatch? = batches.lastOrNull { !it.undone }

/** Every payment as a sheet: the five import columns, then Category and Note, and the place name if asked for. */
fun Store.exportXlsx(withPlaces: Boolean): ByteArray {
    val header = listOf("Date", "Description", "Money out", "Money in", "Account", "Category", "Note") + if (withPlaces) listOf("Place") else emptyList()
    fun money(paise: Long) = Cell.Number(BigDecimal.valueOf(paise, 2))
    val rows = payments.sortedWith(compareBy({ it.day }, { it.id })).map { p ->
        listOf(
            Cell.Date(p.date), Cell.Text(p.payee), if (p.out) money(p.paise) else Cell.Empty, if (p.out) Cell.Empty else money(p.paise),
            Cell.Text(account(p.accountId)?.name ?: ""), Cell.Text(p.category.label), Cell.Text(p.note),
        ) + if (withPlaces) listOf(Cell.Text(place(p.placeId)?.shown ?: "")) else emptyList()
    }
    return writeXlsx(header, rows)
}

private val upiCodes = setOf("UPI", "DR", "CR", "P2M", "P2A", "P2P", "PAYMENT", "COLLECT", "PAY", "IMPS", "NEFT")

/**
 * The payee in a statement line. A UPI line such as "UPI/ZEPTO/636500000004" names the payee among codes, so the name is
 * picked out and matches what the alert for the same payee was called. Any other line is kept whole.
 */
fun sheetPayee(description: String): String {
    val text = description.trim()
    if (!text.startsWith("UPI", ignoreCase = true)) return text
    val name = text.split('/', '-', ':').map { it.trim() }.firstOrNull { part -> part.count { it.isLetter() } >= 2 && part.uppercase() !in upiCodes && '@' !in part } ?: return text
    return if (name == name.uppercase()) name.lowercase().split(' ').filter { it.isNotEmpty() }.joinToString(" ") { it.replaceFirstChar(Char::titlecase) } else name
}

/** Three rows that show the owner how to lay the sheet out. Rows that start with EXAMPLE are skipped on import. */
fun templateXlsx(today: LocalDate): ByteArray = writeXlsx(
    listOf("Date", "Description", "Money out", "Money in", "Account"),
    listOf(
        listOf(Cell.Date(today.withDayOfMonth(1)), Cell.Text("EXAMPLE Ramesh Kumar"), Cell.Number(BigDecimal("650")), Cell.Empty, Cell.Text("HDFC 1234")),
        listOf(Cell.Date(today.withDayOfMonth(1)), Cell.Text("EXAMPLE Refund"), Cell.Empty, Cell.Number(BigDecimal("299")), Cell.Text("HDFC 1234")),
    ),
)
