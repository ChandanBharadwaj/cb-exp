package kere.money

import java.time.LocalDate
import java.time.ZoneOffset

/** The made-up month from section 16 of the spec. Used by tests only: it is never in the app. */
object Sample {
    val today: LocalDate = LocalDate.of(2027, 1, 19)

    private val bills = listOf(
        Triple("Rent", 28_000L, 1) to true, Triple("EMI", 9_500L, 5) to true, Triple("Insurance", 3_500L, 25) to false,
        Triple("Maintenance", 3_000L, 5) to true, Triple("Electricity", 2_300L, 22) to false, Triple("Broadband", 1_000L, 10) to true,
        Triple("Mobile", 700L, 28) to false,
    )

    private val spends = listOf(
        Triple("BigBasket", 2_450L, 3), Triple("Ramesh Kirana", 640L, 6), Triple("Nandini", 310L, 8), Triple("BigBasket", 1_980L, 11),
        Triple("Ramesh Kirana", 720L, 15), Triple("Blinkit", 1_150L, 17),
        Triple("Swiggy", 720L, 2), Triple("Zomato", 940L, 4), Triple("Swiggy", 1_180L, 7), Triple("Zomato", 860L, 9), Triple("Swiggy", 1_420L, 13),
        Triple("Zomato", 640L, 16), Triple("Swiggy", 1_080L, 18),
        Triple("Amazon", 1_402L, 9), Triple("Myntra", 3_299L, 12), Triple("Decathlon", 699L, 16),
        Triple("Namma Metro", 1_000L, 2), Triple("Uber", 385L, 5), Triple("Uber", 465L, 10), Triple("HP Petrol", 1_500L, 14), Triple("Uber", 560L, 17),
        Triple("Vidyarthi Bhavan", 420L, 4), Triple("Toit", 1_650L, 9), Triple("Third Wave Coffee", 330L, 11), Triple("Truffles", 500L, 18),
    )

    private val categories = mapOf("Toit" to Category.EATING_OUT, "Truffles" to Category.EATING_OUT, "Vidyarthi Bhavan" to Category.EATING_OUT)

    fun millis(date: LocalDate, hour: Int = 13): Long = date.atTime(hour, 0).toEpochSecond(ZoneOffset.ofHoursMinutes(5, 30)) * 1000

    fun payment(payee: String, rupees: Long, date: LocalDate, category: Category? = null, out: Boolean = true, origin: Origin = Origin.ALERT) = Payment(
        id = 0, at = millis(date), day = date.toEpochDay(), paise = rupees * 100, out = out, rawPayee = payee, payeeKey = payeeKey(payee), payee = payee,
        category = category ?: categories[payee] ?: Store().chooseCategory(payee, out, rupees * 100), origin = origin,
    )

    /** Setup done on 1 January, Ugadi planned with ₹12,000, seven bills of which four are paid, and 25 payments. */
    val store: Store = run {
        val first = today.withDayOfMonth(1)
        var s = freshStore().setPlan(first.ym, 1_20_000_00, 25_000_00)
        s = s.copy(settings = s.settings.copy(setupDone = true, startedDay = first.toEpochDay()))
        s = s.addAccount("HDFC 1234", AccountKind.BANK, "HDFC", "1234").addAccount("ICICI 9876", AccountKind.CARD, "ICICI", "9876")
        for ((b, _) in bills) s = s.saveBill(null, b.first, b.second * 100, b.third, 1, "", first)
        val ugadi = s.festivals.first { it.name == "Ugadi" }
        s = s.saveFestival(ugadi.id, ugadi.name, ugadi.date, 12_000_00, true, first)
        for ((b, paid) in bills) if (paid) s = s.setBillPaid(s.bills.first { it.name == b.first }.id, first.ym, true)
        for ((payee, rupees, day) in spends) s = s.addPayment(payment(payee, rupees, today.withDayOfMonth(day)))
        s
    }
}
