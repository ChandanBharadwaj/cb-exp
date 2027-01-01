package kere.money

import java.time.LocalDate

/** The made-up month from section 16 of the spec. It is also the data shown in build step 1. */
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
            Spend("BigBasket", Category.GROCERIES, 4_150_00, LocalDate.of(2027, 1, 3)),
            Spend("Ramesh Kirana", Category.GROCERIES, 1_850_00, LocalDate.of(2027, 1, 9)),
            Spend("Nandini", Category.GROCERIES, 1_250_00, LocalDate.of(2027, 1, 16)),
            Spend("Swiggy", Category.FOOD_DELIVERY, 3_920_00, LocalDate.of(2027, 1, 8)),
            Spend("Zomato", Category.FOOD_DELIVERY, 2_920_00, LocalDate.of(2027, 1, 15)),
            Spend("Myntra", Category.SHOPPING, 5_400_00, LocalDate.of(2027, 1, 12)),
            Spend("Uber", Category.TRANSPORT, 2_410_00, LocalDate.of(2027, 1, 14)),
            Spend("Namma Metro", Category.TRANSPORT, 1_500_00, LocalDate.of(2027, 1, 2)),
            Spend("Vidyarthi Bhavan", Category.EATING_OUT, 2_900_00, LocalDate.of(2027, 1, 17)),
        ),
    )
}
