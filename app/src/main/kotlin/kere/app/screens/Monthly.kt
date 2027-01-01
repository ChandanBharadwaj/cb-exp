package kere.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import kere.app.KereModel
import kere.app.Page
import kere.app.Tab
import kere.app.data.Balances
import kere.app.data.ImportPlan
import kere.app.data.sheetPayee
import kere.app.data.applyImport
import kere.app.data.lastImport
import kere.app.data.newAccounts
import kere.app.data.planImport
import kere.app.data.templateXlsx
import kere.app.data.undoImport
import kere.app.ui.Chevron
import kere.app.ui.Fold
import kere.app.ui.Gap
import kere.app.ui.H2
import kere.app.ui.Hint
import kere.app.ui.Ink
import kere.app.ui.ItemRow
import kere.app.ui.KeyValue
import kere.app.ui.Label
import kere.app.ui.Lead
import kere.app.ui.LinkButton
import kere.app.ui.LocalCalm
import kere.app.ui.MainButton
import kere.app.ui.PageFrame
import kere.app.ui.Pills
import kere.app.ui.QuietButton
import kere.app.ui.T
import kere.app.ui.Type
import kere.app.ui.Waiting
import kere.app.ui.blot
import kere.app.ui.colour
import kere.app.ui.landing
import kere.app.ui.press
import kere.importer.BalanceCheck
import kere.importer.Flow
import kere.importer.Period
import kere.importer.SheetReading
import kere.importer.SheetRow
import kere.importer.checkBalance
import kere.importer.readSheet
import kere.money.AccountKind
import kere.money.Category
import kere.money.ImportBatch
import kere.money.MonthState
import kere.money.PastMonth
import kere.money.Payment
import kere.money.Store
import kere.money.chooseCategory
import kere.money.count
import kere.money.grouped
import kere.money.key
import kere.money.monthName
import kere.money.monthState
import kere.money.pastMonths
import kere.money.patterns
import kere.money.rupees
import kere.money.spentByDay
import kere.money.thingsToChange
import kere.money.ym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.sqrt

private val UPLOAD = setOf("upload", "pick-file", "upload-mistakes", "upload-accounts", "upload-balances", "upload-preview", "upload-done")
private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val UNREADABLE = "That file could not be read. Your data has not changed."

/** A long list inside a fold shows this many rows and then says how many more there are. */
private const val MOST_SHOWN = 200
private val DAY_FIRST: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")
private val TABLE_LINE = Color(0xFFD9DCE3)
private val NO_SPENDING = Color(0xFFB3B7C1)

/** The file being read. Choosing another file stops the one before. */
private var readingJob: Job? = null

fun isMonthlyPage(id: String): Boolean = id in UPLOAD || id == "month-end" || id == "months"

@Composable
fun MonthlyPage(m: KereModel, page: Page) {
    when (page.id) {
        "upload" -> UploadStart(m)
        "pick-file" -> ReadingFile(m)
        "upload-mistakes" -> Mistakes(m)
        "upload-accounts" -> NewAccounts(m)
        "upload-balances" -> CheckBalances(m)
        "upload-preview" -> Preview(m)
        "upload-done" -> SheetAdded(m)
        "months" -> EarlierMonths(m)
        else -> MonthEnd(m, page.arg)
    }
}

private fun step(n: Int) = "Upload, step $n of 5"
private fun dayMonth(date: LocalDate) = "${date.dayOfMonth} ${monthName(date.ym)}"
private fun monthYear(month: YearMonth, today: LocalDate) = if (month.year == today.year) monthName(month) else "${monthName(month)} ${month.year}"
private fun leftWords(paise: Long) = if (paise < 0) "${rupees(paise)} over" else rupees(paise)
private fun spentWords(paise: Long) = if (paise < 0) "${rupees(paise)} back" else rupees(paise)

// ── Upload ──

@Composable
private fun UploadStart(m: KereModel) {
    val last = m.store.lastImport()
    val sub = if (last != null) "Last upload: ${uploadDay(m, last)}" else "Check this month against your statements"
    PageFrame(m, "Upload your sheet", sub, foot = { MainButton("Choose a file") { chooseFile(m) } }) {
        Lead("Put your bank and card statements into one Excel file. Kere finds what it missed.")
        H2("The sheet needs these columns")
        ColumnsTable(m.today)
        Hint(".xlsx or .csv, up to 5,000 rows and 10 MB. The order of the columns does not matter.")
        Gap(8.dp)
        Hint("The file stays on this phone. Nothing changes until you confirm.")
        LinkButton("Save an empty sheet to fill in") {
            m.device.saveFile("Kere sheet.xlsx", XLSX, templateXlsx(m.today)) { saved -> m.say(if (saved) "Empty sheet saved" else "The sheet was not saved.") }
        }
        if (last != null) {
            H2("Last upload")
            ItemRow(last.fileName, "${uploadDay(m, last).replaceFirstChar(Char::uppercase)}, ${count(last.rowCount, "row")}, ${last.addedIds.size} added")
            LinkButton("Undo the last upload", bad = true) { m.change("Upload undone") { undoImport(last.id) } }
        }
    }
}

/** "today", or the day an upload was made, such as "5 January". */
private fun uploadDay(m: KereModel, batch: ImportBatch): String {
    val day = Instant.ofEpochMilli(batch.importedAt).atZone(m.device.zone).toLocalDate()
    return if (day == m.today) "today" else dayMonth(day)
}

/** The five columns with two example rows. It scrolls sideways, so large text is never cut off. */
@Composable
private fun ColumnsTable(today: LocalDate) {
    val day = today.withDayOfMonth(1).format(DAY_FIRST)
    val columns = listOf(
        "Date" to listOf(day, day), "Description" to listOf("Ramesh Kumar", "Refund"), "Money out" to listOf("650", ""),
        "Money in" to listOf("", "299"), "Account" to listOf("HDFC 1234", "HDFC 1234"),
    )
    Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState())) {
        for ((name, cells) in columns) Column(Modifier.width(IntrinsicSize.Max)) {
            TableCell(name, head = true)
            cells.forEach { TableCell(it, head = false) }
        }
    }
}

@Composable
private fun TableCell(text: String, head: Boolean) {
    val style = (if (head) Type.label else Type.body).copy(fontSize = 15.sp, lineHeight = 19.5.sp)
    Box(Modifier.fillMaxWidth().background(if (head) Ink.well else Ink.paper).border(0.5.dp, TABLE_LINE).padding(horizontal = 12.dp, vertical = 8.dp)) {
        T(text.ifEmpty { " " }, style, maxLines = 1)
    }
}

/** Opens the phone's file picker and starts reading what was chosen. Backing out changes nothing. */
private fun chooseFile(m: KereModel) = m.device.pickFile { name, bytes ->
    if (name.isEmpty() && bytes == null) return@pickFile
    val up = m.upload
    readingJob?.cancel()
    up.fileName = name.ifEmpty { "your file" }
    up.rows = emptyList()
    up.errors = emptyList()
    up.refused = null
    up.kinds.clear()
    up.balances.clear()
    up.plan = null
    up.batchId = null
    up.reading = true
    if (m.pages.lastOrNull()?.id == "upload-mistakes") m.replace("pick-file") else m.open("pick-file")
    val today = m.today
    readingJob = m.viewModelScope.launch {
        val read = if (bytes == null) null else withContext(Dispatchers.Default) { runCatching { readSheet(bytes, today) }.getOrNull() }
        when (read) {
            null -> up.refused = UNREADABLE
            is SheetReading.Errors -> up.errors = read.errors
            is SheetReading.Rows -> if (read.rows.isEmpty()) up.refused = "That file has no rows to add. Your data has not changed." else up.rows = read.rows
        }
        up.reading = false
    }
}

/** Where the upload goes once the file has been read. */
private fun afterReading(m: KereModel): String = when {
    m.upload.refused != null || m.upload.errors.isNotEmpty() -> "upload-mistakes"
    m.store.newAccounts(m.upload.rows).isNotEmpty() -> "upload-accounts"
    else -> "upload-balances"
}

@Composable
private fun ReadingFile(m: KereModel) {
    val up = m.upload
    LaunchedEffect(up.reading) { if (!up.reading && m.pages.lastOrNull()?.id == "pick-file") m.replace(afterReading(m)) }
    PageFrame(m, "Reading your sheet", step(1), 1 / 5f) { Waiting("Reading ${up.fileName}") }
}

@Composable
private fun Mistakes(m: KereModel) {
    val up = m.upload
    val rows = up.errors.mapNotNull { it.rowNumber }.distinct().size
    val lead = when {
        up.refused != null -> up.refused.orEmpty()
        rows == 1 -> "Nothing was added. Fix this row and upload it again."
        rows > 1 -> "Nothing was added. Fix these ${grouped(rows.toLong())} rows and upload it again."
        else -> "Nothing was added."
    }
    PageFrame(m, "This file needs fixing", up.fileName, foot = { MainButton("Choose a file again") { chooseFile(m) } }) {
        Lead(lead)
        Capped(up.errors) { e ->
            if (e.rowNumber == null) T(e.message, Type.label, Modifier.padding(vertical = 8.dp))
            else ItemRow("Row ${e.rowNumber}", e.message.substringAfter(": ").replaceFirstChar(Char::uppercase))
        }
    }
}

@Composable
private fun NewAccounts(m: KereModel) {
    val up = m.upload
    val names = remember(m.store.accounts, up.rows) { m.store.newAccounts(up.rows) }
    val kinds = listOf(AccountKind.BANK to "Bank", AccountKind.CARD to "Card", AccountKind.WALLET to "Wallet")
    PageFrame(
        m, if (names.size > 1) "New accounts" else "New account", step(2), 2 / 5f,
        foot = { MainButton("Continue", enabled = names.all { it in up.kinds }) { m.open("upload-balances") } },
    ) {
        Lead(if (names.size > 1) "Kere has not seen these accounts before. What is each one?" else "Kere has not seen this account before. What is it?")
        for (name in names) {
            H2(name)
            Pills(kinds, up.kinds[name], Modifier.padding(top = 8.dp)) { up.kinds[name] = it }
        }
        Gap()
        Hint("For a card, a purchase adds to what you owe. Kere needs to know which way to count.")
    }
}

@Composable
private fun CheckBalances(m: KereModel) {
    val up = m.upload
    val accounts = remember(up.rows) { up.rows.groupBy { it.account } }
    fun preview(withBalances: Boolean) {
        if (up.rows.isEmpty()) return
        if (!withBalances) up.balances.clear()
        up.plan = m.store.planImport(up.fileName, up.rows, up.kinds.toMap(), up.balances.toMap())
        up.roomBefore = m.month.roomPaise
        m.open("upload-preview")
    }
    PageFrame(m, "Check the balances", step(3), 3 / 5f, foot = { MainButton("Continue") { preview(true) }; QuietButton("Skip") { preview(false) } }) {
        Hint("Optional. Copy these from your statements, and Kere checks that nothing is missing.")
        for ((name, rows) in accounts) AccountBalances(m, name, rows)
        Gap()
        Hint("A difference does not stop the upload.")
    }
}

/** The two balances of one account, with the result of the check as soon as both are in. */
@Composable
private fun AccountBalances(m: KereModel, name: String, rows: List<SheetRow>) {
    val up = m.upload
    val kind = up.kinds[name] ?: m.store.accounts.find { it.name.equals(name, ignoreCase = true) }?.kind ?: AccountKind.BANK
    val period = Period(name, rows.minOf { it.date }, rows.maxOf { it.date })
    var opening by rememberSaveable(name) { mutableStateOf(balanceText(up.balances[name]?.openingPaise)) }
    var closing by rememberSaveable(name) { mutableStateOf(balanceText(up.balances[name]?.closingPaise)) }
    fun keep() {
        val typed = Balances(balancePaise(opening), balancePaise(closing))
        if (typed.openingPaise == null && typed.closingPaise == null) up.balances.remove(name) else up.balances[name] = typed
    }
    val start = if (kind == AccountKind.CARD) "Owed at start" else "Opening"
    val end = if (kind == AccountKind.CARD) "Owed at end" else "Closing"
    H2(name)
    Hint(if (period.from == period.to) dayMonth(period.to) else if (period.from.ym == period.to.ym) "${period.from.dayOfMonth} to ${dayMonth(period.to)}" else "${dayMonth(period.from)} to ${dayMonth(period.to)}")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Label(start); BalanceField(opening, "$name, $start") { opening = it; keep() } }
        Column(Modifier.weight(1f)) { Label(end); BalanceField(closing, "$name, $end") { closing = it; keep() } }
    }
    val typed = up.balances[name]
    val check = if (typed?.openingPaise != null && typed.closingPaise != null) checkBalance(name, kere.importer.AccountKind.valueOf(kind.name), typed.openingPaise, typed.closingPaise, rows, period) else null
    Column(Modifier.heightIn(min = 34.dp).padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        if (check != null) CheckLine(check) else if (typed != null) Hint("Fill in both to check this account.")
    }
}

@Composable
private fun CheckLine(check: BalanceCheck) = T(check.message, Type.label, Modifier.padding(vertical = 3.dp), color = if (check.differencePaise != 0L) Ink.warn else null)

/** What is typed in a balance box: digits, and a point with up to two digits of paise after it. */
private fun cleanBalance(typed: String): String {
    val kept = typed.filter { it.isDigit() || it == '.' }
    val whole = kept.substringBefore('.').trimStart('0').take(9)
    val paise = if ('.' in kept) "." + kept.substringAfter('.').filter(Char::isDigit).take(2) else ""
    return if (whole.isEmpty() && paise.isEmpty()) (if (kept.isEmpty()) "" else "0") else whole.ifEmpty { "0" } + paise
}

/** The paise of what [cleanBalance] lets through, or null for an empty box. */
private fun balancePaise(text: String): Long? =
    if (text.isEmpty()) null else text.substringBefore('.').toLong() * 100 + text.substringAfter('.', "").padEnd(2, '0').toLong()

private fun balanceText(paise: Long?): String = when {
    paise == null -> ""
    paise % 100 == 0L -> (paise / 100).toString()
    else -> "${paise / 100}.${(paise % 100).toString().padStart(2, '0')}"
}

/** A small rupee box that also takes paise, because statement balances have them. */
@Composable
private fun BalanceField(text: String, label: String, onChange: (String) -> Unit) {
    val style = Type.money.copy(fontSize = 24.sp, lineHeight = 28.sp)
    var focused by remember { mutableStateOf(false) }
    val edge = if (focused) Ink.go else Ink.ink
    Row(Modifier.fillMaxWidth().drawBehind { drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height), 3.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
        T("₹", style, Modifier.alignByBaseline())
        val shown = if (text.isEmpty()) "" else grouped(text.substringBefore('.').toLong()) + text.drop(text.substringBefore('.').length)
        BasicTextField(
            // The caret stays at the end, as in the other amount boxes, so the commas never move it.
            value = TextFieldValue(shown, TextRange(shown.length)),
            onValueChange = { onChange(cleanBalance(it.text)) },
            modifier = Modifier.weight(1f).alignByBaseline().heightIn(min = 54.dp).padding(start = 3.dp).semantics { contentDescription = label }.onFocusChanged { focused = it.isFocused },
            textStyle = style, singleLine = true, cursorBrush = SolidColor(Ink.go),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (text.isEmpty()) T("0", style, color = Color(0xFF8D919C)); inner() } },
        )
    }
}

@Composable
private fun Preview(m: KereModel) {
    val plan = m.upload.plan ?: return
    val added = plan.matching.added
    PageFrame(m, "Before it is added", step(4), 4 / 5f, foot = {
        if (plan.nothingNew) MainButton("Done") { leaveUpload(m) }
        else MainButton(if (added.isEmpty()) "Confirm" else "Add ${count(added.size, "payment")}") { confirmUpload(m, plan) }
    }) {
        T(count(plan.rows.size, "row"), Type.big)
        if (plan.nothingNew) {
            Lead("Nothing new in this file.")
            if (plan.repeats > 0) Hint("Every row was in an earlier upload.")
        } else {
            PreviewGroups(m, plan)
            plan.checks.forEach { CheckLine(it) }
            if (added.isNotEmpty()) LeftAfter(m, plan)
        }
    }
}

/** Each group of rows, closed or open, as the import will treat it. */
@Composable
private fun PreviewGroups(m: KereModel, plan: ImportPlan) {
    val matching = plan.matching
    val skipped = remember(plan) {
        val used = (matching.matched.map { it.first.rowNumber } + matching.added.map { it.rowNumber }).toSet()
        plan.rows.filter { it.rowNumber !in used }
    }
    Fold("${matching.matched.size} already recorded") {
        if (matching.matched.isEmpty()) Hint("Nothing in this file was recorded before.")
        Capped(matching.matched) { (row, known) -> ItemRow(known.payee, "${dayMonth(row.date)}, ${m.store.payment(known.id)?.category?.label.orEmpty().lowercase()}", rupees(known.paise)) }
    }
    Fold("${matching.added.size} new", open = matching.added.isNotEmpty()) {
        if (matching.added.isEmpty()) Hint("Nothing new in this file.")
        Capped(matching.added) { row -> ItemRow(sheetPayee(row.description), "${dayMonth(row.date)}, ${m.store.guess(plan, row).label.lowercase()}", rupees(row.paise)) }
    }
    Fold("${matching.toCheck.size} to check", open = matching.toCheck.isNotEmpty()) {
        if (matching.toCheck.isEmpty()) Hint("Everything recorded is in the sheet.")
        Capped(matching.toCheck) { known -> ItemRow(known.payee, "${dayMonth(known.date)}. Recorded, but not in the sheet", rupees(known.paise)) }
    }
    if (skipped.isNotEmpty()) Fold("${skipped.size} from an earlier upload") {
        Hint("These rows are skipped, so nothing counts twice.")
        Capped(skipped) { RowLine(it) }
    }
    if (plan.transfers.isNotEmpty()) Fold("${count(plan.transfers.size / 2, "transfer")} between your accounts") {
        Hint("Money moved between your own accounts is not spending.")
        Capped(plan.transfers.sortedBy { it.rowNumber }) { RowLine(it) }
    }
    if (plan.unsureTransfers > 0) Hint("Some rows could be transfers between your accounts, but more than one pair fits. They are added as payments, and you can change them.", Modifier.padding(top = 10.dp))
}

@Composable
private fun RowLine(row: SheetRow) = ItemRow(row.description, "${dayMonth(row.date)}, ${row.account}, ${if (row.flow == Flow.OUT) "money out" else "money in"}", rupees(row.paise))

/** A list that stops after [MOST_SHOWN] lines and says how many are left, so a sheet of thousands of rows still opens at once. */
@Composable
private fun <V> Capped(items: List<V>, line: @Composable (V) -> Unit) {
    items.take(MOST_SHOWN).forEach { line(it) }
    if (items.size > MOST_SHOWN) Hint("And ${grouped((items.size - MOST_SHOWN).toLong())} more.")
}

/** The category a new row will get, by the same rule the import uses. */
private fun Store.guess(sheet: ImportPlan, row: SheetRow): Category =
    if (row in sheet.transfers) Category.TRANSFER
    else chooseCategory(sheetPayee(row.description), row.flow == Flow.OUT, row.paise, planIncomePaise = plan(row.date.ym)?.incomePaise ?: 0)

/** What would be left this month, found by trying the import on a copy. Nothing is saved. */
@Composable
private fun LeftAfter(m: KereModel, plan: ImportPlan) {
    val store = m.store
    val today = m.today
    val after by produceState<Long?>(null, plan, store, today) {
        val balances = m.upload.balances.toMap()
        val now = m.device.now()
        val zone = m.device.zone
        value = withContext(Dispatchers.Default) { store.applyImport(plan, balances, now, zone).first.monthState(today).roomPaise }
    }
    after?.let { KeyValue(if (it < 0) "Over after this" else "Left after this", rupees(it), total = true) }
}

private fun leaveUpload(m: KereModel) { m.pages.removeAll { it.id in UPLOAD } }

/** Saves the import as one step and shows the result. A second tap does nothing. */
private fun confirmUpload(m: KereModel, plan: ImportPlan) {
    val up = m.upload
    if (up.batchId != null) return
    var batch: Long? = null
    m.edit { applyImport(plan, up.balances.toMap(), m.device.now(), m.device.zone).also { batch = it.second }.first }
    up.batchId = batch
    leaveUpload(m)
    m.open("upload-done")
}

@Composable
private fun SheetAdded(m: KereModel) {
    val up = m.upload
    val batch = m.store.batches.find { it.id == up.batchId && !it.undone }
    val added = batch?.addedIds.orEmpty().mapNotNull(m.store::payment)
    val toCheck = if (batch == null) 0 else up.plan?.matching?.toCheck?.size ?: 0
    PageFrame(m, "Sheet added", step(5), 1f, foot = { MainButton("Done") { m.closePages(); m.go(Tab.HOME) } }) {
        T(if (added.isEmpty()) "Nothing new" else "${grouped(added.size.toLong())} added", Type.big)
        Lead(addedWords(added))
        val now = m.month.roomPaise
        if (now == up.roomBefore) Hint("The number on top has not changed.")
        else {
            KeyValue("Left before this upload", leftWords(up.roomBefore))
            KeyValue("Left now", leftWords(now), strong = true)
        }
        Gap(8.dp)
        if (batch != null) up.plan?.checks?.forEach { CheckLine(it) }
        if (toCheck > 0) LinkButton(if (toCheck == 1) "See the payment to check" else "See the $toCheck payments to check") {
            m.closePages()
            m.filter = "To check"
            m.go(Tab.PAYMENTS)
        }
        if (batch != null) LinkButton("Undo this upload", bad = true) {
            m.change("Upload undone") { undoImport(batch.id) }
            m.replace("upload")
        }
    }
}

/** The rupees of the payments an upload added, in a sentence. */
private fun addedWords(added: List<Payment>): String {
    val out = added.filter { it.out }.sumOf { it.paise }
    val back = added.filterNot { it.out }.sumOf { it.paise }
    return when {
        added.isEmpty() -> "Every row was already recorded."
        back == 0L -> "${rupees(out)} that Kere had missed."
        out == 0L -> "${rupees(back)} of money in that Kere had missed."
        else -> "${rupees(out)} out and ${rupees(back)} in that Kere had missed."
    }
}

// ── Month end ──

@Composable
private fun MonthEnd(m: KereModel, arg: String) {
    // Noting that this page was seen changes the settings only, so the month is not worked out a second time.
    val data = m.store.copy(settings = m.store.settings.copy(seenMonthEnd = ""))
    val today = m.today
    val past = remember(data, today) { data.pastMonths(today) }
    val month = remember(arg, past, today) { runCatching { YearMonth.parse(arg) }.getOrNull() ?: past.firstOrNull()?.month ?: today.ym.minusMonths(1) }
    val state = remember(data, month) { data.monthState(month.atEndOfMonth()) }
    val name = monthName(month)
    val justEnded = month == today.ym.minusMonths(1)
    LaunchedEffect(month) {
        if (month < today.ym && month.key > m.store.settings.seenMonthEnd) m.edit { copy(settings = settings.copy(seenMonthEnd = month.key)) }
    }
    val sub = if (state.spentPaise < 0) "${rupees(state.spentPaise)} more came back than was spent" else "${rupees(state.spentPaise)} spent"
    val foot: (@Composable ColumnScope.() -> Unit)? = if (justEnded) ({ MainButton("Upload $name’s sheet") { m.open("upload") } }) else null
    PageFrame(m, if (justEnded) "$name is done" else "$name ${month.year}", sub, foot = foot) {
        if (state.paymentCount == 0) Lead("No payments were recorded in $name.")
        else {
            DayDrops(month, remember(data, month) { data.spentByDay(month) })
            MonthFigures(state, past.find { it.month == month.minusMonths(1) })
            ThingsToChange(data, month)
            H2("What repeats")
            val patterns = remember(data, month, today) { data.patterns(month, today) }
            when {
                past.size < 2 -> Hint("Patterns appear after two full months.")
                patterns.isEmpty() -> Hint("Nothing stood out in $name.")
                else -> patterns.forEach { T(it.text, Type.label, Modifier.padding(vertical = 7.dp)) }
            }
            WhereItWent(state)
        }
        if (month.plusMonths(1) == today.ym) ComingNext(m.month)
    }
}

/** One ink drop for each day, laid out as a calendar that starts on Monday. Tapping a drop names the day below. */
@Composable
private fun DayDrops(month: YearMonth, days: List<Long>) {
    var picked by rememberSaveable(month.key) { mutableStateOf(-1) }
    val top = days.max().coerceAtLeast(1)
    val blanks = month.atDay(1).dayOfWeek.value - 1
    val name = monthName(month)
    fun words(day: Int) = if (days[day] > 0) rupees(days[day]) else "nothing spent"
    Column(Modifier.widen(8.dp)) {
        Row(Modifier.clearAndSetSemantics { }) { for (letter in "MTWTFSS") T(letter.toString(), Type.hint, Modifier.weight(1f), align = TextAlign.Center) }
        key(month) {
            for (week in 0 until (blanks + days.size + 6) / 7) Row {
                for (column in 0..6) {
                    val day = week * 7 + column - blanks
                    if (day !in days.indices) Spacer(Modifier.weight(1f))
                    else Drop(day, if (days[day] > 0) 0.22f + 0.78f * sqrt(days[day].toFloat() / top) else 0.1f, days[day] > 0, day == picked, "${day + 1} $name, ${words(day)}") { picked = day }
                }
            }
        }
    }
    val chosen = picked in days.indices
    T(
        if (chosen) "${picked + 1} $name: ${words(picked)}" else "Each drop is a day. A bigger drop is a day you spent more. Tap one.",
        if (chosen) Type.label else Type.hint, Modifier.padding(top = 6.dp, bottom = 8.dp).heightIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** One day. It falls into place after the days before it, and is as large as its share of the biggest day. */
@Composable
private fun RowScope.Drop(day: Int, share: Float, spent: Boolean, on: Boolean, label: String, onPick: () -> Unit) {
    val calm = LocalCalm.current
    val land = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (land.value < 1f) {
            delay(25L * day)
            land.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val colour = when { on -> Ink.red; spent -> Ink.ink; else -> NO_SPENDING }
    Box(Modifier.weight(1f).aspectRatio(1f).press(label, onClick = onPick).semantics { selected = on }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize(0.86f).graphicsLayer { translationY = -60.dp.toPx() * (1f - land.value); alpha = land.value.coerceIn(0f, 1f) }) {
            blot(colour, share * land.value, day * 37f)
            // The chosen day also gets a ring, so it is not marked by colour alone.
            if (on) drawCircle(Ink.ink, size.minDimension / 2, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Lets the picture reach a little past the page's side padding, so each day is wide enough to tap. */
private fun Modifier.widen(by: Dp) = layout { measurable, constraints ->
    val width = constraints.maxWidth + 2 * by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-by.roundToPx(), 0) }
}

@Composable
private fun MonthFigures(state: MonthState, before: PastMonth?) {
    KeyValue("Spent", spentWords(state.spentPaise))
    KeyValue(if (state.roomPaise < 0) "Over" else "Left over", rupees(state.roomPaise))
    KeyValue("Saved", rupees(state.savingsPaise))
    if (before != null) {
        val more = state.spentPaise - before.spentPaise
        KeyValue("Against ${monthName(before.month)}", if (more == 0L) "The same" else "${rupees(more)} ${if (more < 0) "less" else "more"}")
    }
}

@Composable
private fun ThingsToChange(data: Store, month: YearMonth) {
    val things = remember(data, month) { data.thingsToChange(month) }
    if (things.isEmpty()) return
    H2("${listOf("One thing", "Two things", "Three things")[things.size - 1]} you could change")
    things.forEach { ItemRow(it.title, it.detail, rupees(it.paise)) }
}

@Composable
private fun WhereItWent(state: MonthState) {
    val top = state.categories.maxOfOrNull { it.spentPaise } ?: return
    H2("Where it went")
    for (c in state.categories) ItemRow(c.category.label, count(c.count, "payment"), rupees(c.spentPaise), dot = c.category.colour(), dotScale = 0.3f + 0.7f * sqrt(c.spentPaise.toFloat() / top))
}

/** Bills and festivals of the month that has just begun. */
@Composable
private fun ComingNext(now: MonthState) {
    val bills = if (now.bills.isEmpty()) "No bills" else "${count(now.bills.size, "bill")} for ${rupees(now.fixedPaidPaise + now.fixedDuePaise)}"
    H2("Coming in ${monthName(now.month)}")
    Hint(bills + (if (now.festivalPaise > 0) ", and ${rupees(now.festivalPaise)} kept aside for festivals" else "") + ".")
    for (line in now.festivals.filter { it.festival.date.ym == now.month }) Hint("${line.festival.name} is on ${dayMonth(line.festival.date)}.")
}

// ── Earlier months ──

@Composable
private fun EarlierMonths(m: KereModel) {
    val past = remember(m.store, m.today) { m.store.pastMonths(m.today) }
    val top = past.maxOfOrNull { it.spentPaise }?.coerceAtLeast(1) ?: 1
    PageFrame(m, "Earlier months", past.lastOrNull()?.let { "Since ${monthYear(it.month, m.today)}" }.orEmpty()) {
        if (past.isEmpty()) {
            Lead("No finished months yet.")
            Hint("When ${monthName(m.today.ym)} ends, it appears here.")
        }
        for (month in past) MonthRow(month, monthYear(month.month, m.today), month.spentPaise.toFloat() / top) { m.open("month-end", month.month.key) }
    }
}

/** One finished month: what was left, a bar as long as its share of the largest month, and what was spent. */
@Composable
private fun MonthRow(month: PastMonth, name: String, share: Float, onClick: () -> Unit) {
    var poured by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { poured = true }
    val bar by animateFloatAsState(if (poured) share else 0f, landing(), label = "month")
    val left = if (month.leftOverPaise < 0) "${rupees(month.leftOverPaise)} over" else "${rupees(month.leftOverPaise)} left over"
    Row(
        Modifier.fillMaxWidth().press(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            T(name, Type.rowName)
            T("$left, ${rupees(month.savedPaise)} saved", Type.hint)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth(bar.coerceIn(0f, 1f)).height(9.dp).background(Ink.ink, RoundedCornerShape(5.dp, 6.dp, 5.dp, 4.dp)))
        }
        T(spentWords(month.spentPaise), Type.amount, maxLines = 1)
        Chevron()
    }
}
