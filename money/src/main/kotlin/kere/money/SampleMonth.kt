package kere.money

import java.time.LocalDate

/** The made-up month from section 16 of the spec, with each category's total split into payments. */
object SampleMonth {
    val today: LocalDate = LocalDate.of(2027, 1, 19)

    val ugadi = Festival("Ugadi", LocalDate.of(2027, 4, 7), 12_000_00, 4_000_00, 4_000_00)

    val input = MonthInput(
        today = today,
        incomePaise = 1_20_000_00,
        savingsPaise = 25_000_00,
        festivals = listOf(ugadi),
        bills = listOf(
            DueBill("Rent", 28_000_00, 1, paid = true),
            DueBill("EMI", 9_500_00, 5, paid = true),
            DueBill("Insurance", 3_500_00, 25, paid = false),
            DueBill("Maintenance", 3_000_00, 5, paid = true),
            DueBill("Electricity", 2_300_00, 22, paid = false),
            DueBill("Broadband", 1_000_00, 10, paid = true),
            DueBill("Mobile", 700_00, 28, paid = false),
        ),
        spends = listOf(
            spend("BigBasket", Category.GROCERIES, 2_450, 3),
            spend("Ramesh Kirana", Category.GROCERIES, 640, 6),
            spend("Nandini", Category.GROCERIES, 310, 8),
            spend("BigBasket", Category.GROCERIES, 1_980, 11),
            spend("Ramesh Kirana", Category.GROCERIES, 720, 15),
            spend("Blinkit", Category.GROCERIES, 1_150, 17),
            spend("Swiggy", Category.FOOD_DELIVERY, 720, 2),
            spend("Zomato", Category.FOOD_DELIVERY, 940, 4),
            spend("Swiggy", Category.FOOD_DELIVERY, 1_180, 7),
            spend("Zomato", Category.FOOD_DELIVERY, 860, 9),
            spend("Swiggy", Category.FOOD_DELIVERY, 1_420, 13),
            spend("Zomato", Category.FOOD_DELIVERY, 640, 16),
            spend("Swiggy", Category.FOOD_DELIVERY, 1_080, 18),
            spend("Amazon", Category.SHOPPING, 1_402, 9),
            spend("Myntra", Category.SHOPPING, 3_299, 12),
            spend("Decathlon", Category.SHOPPING, 699, 16),
            spend("Namma Metro", Category.TRANSPORT, 1_000, 2),
            spend("Uber", Category.TRANSPORT, 385, 5),
            spend("Uber", Category.TRANSPORT, 465, 10),
            spend("HP Petrol", Category.TRANSPORT, 1_500, 14),
            spend("Uber", Category.TRANSPORT, 560, 17),
            spend("Vidyarthi Bhavan", Category.EATING_OUT, 420, 4),
            spend("Toit", Category.EATING_OUT, 1_650, 9),
            spend("Third Wave Coffee", Category.EATING_OUT, 330, 11),
            spend("Truffles", Category.EATING_OUT, 500, 18),
        ),
    )

    private fun spend(payee: String, category: Category, rupees: Long, day: Int) =
        Spend(payee, category, rupees * 100, today.withDayOfMonth(day))
}
