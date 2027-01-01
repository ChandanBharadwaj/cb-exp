package kere.importer

import kotlin.test.Test
import kotlin.test.assertEquals

class SheetReaderTest {

    @Test
    fun `reads the example row of the spec`() {
        val rows = rowsOf(readSheet(csv("05-01-2027,Ramesh Kumar,650,,HDFC 1234"), TODAY))

        assertEquals(listOf(SheetRow(2, january(5), "Ramesh Kumar", 65_000, Flow.OUT, "HDFC 1234")), rows)
    }

    @Test
    fun `text dates are read day first except year first`() {
        val rows = rowsOf(
            readSheet(
                csv(
                    "05/01/2027,Slashes,1,,A",
                    "05-01-2027,Dashes,1,,A",
                    "2027-01-05,Year first,1,,A",
                    "5/1/2027,Short,1,,A",
                ),
                TODAY,
            ),
        )

        assertEquals(List(4) { january(5) }, rows.map { it.date })
    }

    @Test
    fun `today is not in the future but tomorrow is`() {
        assertEquals(1, rowsOf(readSheet(csv("31-01-2027,Today,1,,A"), TODAY)).size)
        assertEquals(
            listOf("Row 2: the date is in the future. Day and month may be swapped."),
            messagesOf(readSheet(csv("01-02-2027,Tomorrow,1,,A"), TODAY)),
        )
    }

    @Test
    fun `header names match without regard to capitals, spaces or order, and extra columns are ignored`() {
        val file = """
            Notes,  ACCOUNT ,money   IN,Money Out,description,Balance, date
            hello,HDFC 1234,,650,Ramesh Kumar,"9,350",05-01-2027
        """.trimIndent().toByteArray()

        assertEquals(
            listOf(SheetRow(2, january(5), "Ramesh Kumar", 65_000, Flow.OUT, "HDFC 1234")),
            rowsOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `one amount column is enough`() {
        val file = "Date,Description,Money in,Account\n05-01-2027,Salary,50000,HDFC 1234".toByteArray()

        assertEquals(
            listOf(SheetRow(2, january(5), "Salary", 5_000_000, Flow.IN, "HDFC 1234")),
            rowsOf(readSheet(file, TODAY)),
        )
    }

    @Test
    fun `quoted fields, doubled quotes, line breaks in quotes, CRLF and a byte order mark are understood`() {
        val text = "\uFEFFDate,Description,Money out,Money in,Account\r\n" +
            "05-01-2027,\"Sharma, \"\"Tea\"\" Stall\",\"1,200.50\",,HDFC 1234\r\n" +
            "06-01-2027,\"Two\nlines\",,20,\"HDFC 1234\"\r\n"

        assertEquals(
            listOf(
                SheetRow(2, january(5), "Sharma, \"Tea\" Stall", 120_050, Flow.OUT, "HDFC 1234"),
                SheetRow(3, january(6), "Two\nlines", 2_000, Flow.IN, "HDFC 1234"),
            ),
            rowsOf(readSheet(text.toByteArray(), TODAY)),
        )
    }

    @Test
    fun `amounts written as text with commas and currency marks become exact paise`() {
        val rows = rowsOf(
            readSheet(
                csv(
                    "05-01-2027,a,\"₹1,20,000.50\",,A",
                    "05-01-2027,b,Rs. 650,,A",
                    "05-01-2027,c,Rs650.5,,A",
                    "05-01-2027,d,INR 899.00,,A",
                    "05-01-2027,e, 20 ,,A",
                    "05-01-2027,f,rs 0.07,,A",
                    "05-01-2027,g,1234567890123.45,,A",
                    "05-01-2027,h,10.005,,A",
                ),
                TODAY,
            ),
        )

        assertEquals(
            listOf(12_000_050L, 65_000L, 65_050L, 89_900L, 2_000L, 7L, 123_456_789_012_345L, 1_001L),
            rows.map { it.paise },
        )
    }

    @Test
    fun `a zero beside an amount counts as an empty cell`() {
        val rows = rowsOf(readSheet(csv("05-01-2027,Out,650,0.00,A", "05-01-2027,In,0,20,A"), TODAY))

        assertEquals(listOf(Flow.OUT to 65_000L, Flow.IN to 2_000L), rows.map { it.flow to it.paise })
    }

    @Test
    fun `empty rows and EXAMPLE rows are skipped and row numbers stay as Excel shows them`() {
        val rows = rowsOf(
            readSheet(
                csv(
                    "05-01-2027,EXAMPLE Ramesh Kumar,650,,HDFC 1234",
                    "",
                    "not a date,example row with nothing right,,,",
                    ",,,,",
                    " , ,,, ",
                    "05-01-2027,Tea Stall,20,,HDFC 1234",
                ),
                TODAY,
            ),
        )

        assertEquals(listOf(SheetRow(7, january(5), "Tea Stall", 2_000, Flow.OUT, "HDFC 1234")), rows)
    }

    @Test
    fun `account names lose extra spaces and an empty description is allowed`() {
        val rows = rowsOf(readSheet(csv("05-01-2027,,20,,  HDFC   1234 "), TODAY))

        assertEquals(listOf(SheetRow(2, january(5), "", 2_000, Flow.OUT, "HDFC 1234")), rows)
    }

    @Test
    fun `every kind of row error has the message of the spec`() {
        val reading = readSheet(
            csv(
                "32-01-2027,Bad date,650,,HDFC 1234",
                "05-02-2027,Future,650,,HDFC 1234",
                "05-01-2027,Both,650,20,HDFC 1234",
                "05-01-2027,None,,,HDFC 1234",
                "05-01-2027,Zero,0,,HDFC 1234",
                "05-01-2027,Negative,,-5,HDFC 1234",
                "05-01-2027,No account,650,,",
                "05-01-2027,Fine,650,,HDFC 1234",
            ),
            TODAY,
        )

        assertEquals(
            listOf(
                RowError(2, "Row 2: the date cannot be read."),
                RowError(3, "Row 3: the date is in the future. Day and month may be swapped."),
                RowError(4, "Row 4: use Money out or Money in, not both."),
                RowError(5, "Row 5: the amount is missing."),
                RowError(6, "Row 6: the amount must be above 0."),
                RowError(7, "Row 7: the amount must be above 0."),
                RowError(8, "Row 8: the account is missing."),
            ),
            (reading as SheetReading.Errors).errors,
        )
    }

    @Test
    fun `a file with one bad row imports nothing`() {
        val reading = readSheet(
            csv("05-01-2027,Fine,650,,HDFC 1234", "5 Jan,Bad,20,,HDFC 1234", "06-01-2027,Fine,20,,HDFC 1234"),
            TODAY,
        )

        assertEquals(listOf("Row 3: the date cannot be read."), messagesOf(reading))
    }

    @Test
    fun `a row can have several errors and unreadable dates include two-digit years and month first text`() {
        val reading = readSheet(csv("05-01-27,x,abc,,", "01/13/2027,y,1,,A", ",z,1,,A"), TODAY)

        assertEquals(
            listOf(
                "Row 2: the date cannot be read.",
                "Row 2: the amount is missing.",
                "Row 2: the account is missing.",
                "Row 3: the date cannot be read.",
                "Row 4: the date cannot be read.",
            ),
            messagesOf(reading),
        )
    }

    @Test
    fun `missing columns are named and stop the reading`() {
        val oneMissing = "Description,Money out,Money in,Account\nRamesh,650,,HDFC 1234".toByteArray()
        val allMissing = "When,What\nyesterday,tea".toByteArray()

        assertEquals(
            listOf(RowError(null, "The Date column is missing.")),
            (readSheet(oneMissing, TODAY) as SheetReading.Errors).errors,
        )
        assertEquals(
            listOf(
                "The Date column is missing.",
                "The Description column is missing.",
                "The Money out column is missing.",
                "The Money in column is missing.",
                "The Account column is missing.",
            ),
            messagesOf(readSheet(allMissing, TODAY)),
        )
    }

    @Test
    fun `files that are not a sheet are refused`() {
        val oldExcel = listOf(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1).map { it.toByte() }.toByteArray()
        val withNul = "Date,Description\u0000,Money out,Money in,Account".toByteArray()

        for (file in listOf(ByteArray(0), oldExcel, withNul)) {
            assertEquals(listOf(RowError(null, UNREADABLE)), (readSheet(file, TODAY) as SheetReading.Errors).errors)
        }
    }

    @Test
    fun `a file of 10 MB is read and one byte more is refused`() {
        fun file(bytes: Int): ByteArray {
            val empty = csv("05-01-2027,,20,,HDFC 1234")
            return csv("05-01-2027,${"x".repeat(bytes - empty.size)},20,,HDFC 1234")
        }
        val limit = 10 * 1024 * 1024

        assertEquals(limit, file(limit).size)
        assertEquals(1, rowsOf(readSheet(file(limit), TODAY)).size)
        assertEquals(listOf(UNREADABLE), messagesOf(readSheet(file(limit + 1), TODAY)))
    }

    @Test
    fun `5,000 rows are read and 5,001 are refused`() {
        fun file(rows: Int) = csv(*Array(rows) { "05-01-2027,Tea Stall,20,,HDFC 1234" })

        assertEquals(5_000, rowsOf(readSheet(file(5_000), TODAY)).size)
        assertEquals(listOf(UNREADABLE), messagesOf(readSheet(file(5_001), TODAY)))
    }
}
