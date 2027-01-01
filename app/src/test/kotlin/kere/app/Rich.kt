package kere.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kere.importer.Cell
import kere.importer.writeXlsx
import kere.money.Sample
import kere.money.Spot
import kere.money.Store
import kere.money.addPayment
import kere.money.attachSpot
import kere.money.renamePlace
import kere.money.setArea
import kere.money.setPlan
import kere.money.ym
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate

/** The sample month with more around it: places in Bengaluru, a finished December, and a sheet to upload. Test data only. */
object Rich {
    private val spots = mapOf(
        "Ramesh Kirana" to Triple(12.9352, 77.6245, "Koramangala"), "Nandini" to Triple(12.9349, 77.6251, "Koramangala"),
        "Truffles" to Triple(12.9719, 77.6009, "Ashok Nagar"), "Toit" to Triple(12.9792, 77.6408, "Indiranagar"),
        "Vidyarthi Bhavan" to Triple(12.9450, 77.5714, "Basavanagudi"), "Decathlon" to Triple(12.9166, 77.6101, "BTM Layout"),
        "HP Petrol" to Triple(12.9260, 77.6229, "Koramangala"), "Third Wave Coffee" to Triple(12.9784, 77.6412, "Indiranagar"),
    )

    val store: Store = run {
        var s = Sample.store
        for (p in Sample.store.payments) {
            val (lat, lon, area) = spots[p.payee] ?: continue
            s = s.attachSpot(p.id, Spot(lat, lon, 18f, p.at))
            val place = s.place(s.payment(p.id)!!.placeId!!)!!
            if (place.area.isEmpty()) s = s.setArea(place.id, area)
        }
        s = s.renamePlace(s.places.first { it.area == "Koramangala" }.id, "Home")
        val december = LocalDate.of(2026, 12, 1)
        s = s.setPlan(december.ym, 1_20_000_00, 25_000_00)
        val earlier = listOf(
            Triple("BigBasket", 6_200L, 3), Triple("Swiggy", 1_350L, 4), Triple("Zomato", 1_100L, 11), Triple("Swiggy", 1_650L, 18), Triple("Uber", 2_400L, 9),
            Triple("Myntra", 8_900L, 14), Triple("Netflix", 499L, 5), Triple("Spotify", 199L, 5), Triple("Toit", 3_100L, 19), Triple("Amazon", 9_472L, 22),
            Triple("Ramesh Kirana", 4_000L, 26), Triple("HP Petrol", 3_000L, 28),
        )
        for ((payee, rupees, day) in earlier) s = s.addPayment(Sample.payment(payee, rupees, december.withDayOfMonth(day)))
        s
    }

    private fun row(day: Int, text: String, out: String?, into: String?, account: String) = listOf(
        Cell.Date(Sample.today.withDayOfMonth(day)), Cell.Text(text), out?.let { Cell.Number(BigDecimal(it)) } ?: Cell.Empty,
        into?.let { Cell.Number(BigDecimal(it)) } ?: Cell.Empty, Cell.Text(account),
    )
    private val header = listOf("Date", "Description", "Money out", "Money in", "Account")

    /** Three rows Kere already has, two it missed, and one on an account it has not seen. */
    val sheet: ByteArray = writeXlsx(header, listOf(
        row(3, "UPI/BIGBASKET/636500000001", "2450", null, "HDFC 1234"), row(6, "UPI/RAMESH KIRANA/636500000002", "640", null, "HDFC 1234"),
        row(8, "UPI/NANDINI/636500000003", "310", null, "HDFC 1234"), row(10, "UPI/ZEPTO/636500000004", "265", null, "HDFC 1234"),
        row(12, "UPI/NAMMA YATRI/636500000005", "180", null, "HDFC 1234"), row(13, "POS CROMA BANGALORE", "1299", null, "Axis 4321"),
    ))

    /** The same sheet with two rows that cannot be read. */
    val badSheet: ByteArray = writeXlsx(header, listOf(
        row(3, "UPI/BIGBASKET/636500000001", "2450", null, "HDFC 1234"), row(4, "Both columns", "100", "100", "HDFC 1234"), row(5, "No account", "90", null, ""),
    ))

    /** A plain square with its address drawn on it, in place of a map picture from the network. */
    fun tile(url: String): ByteArray {
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(232, 236, 228))
        val line = Paint().apply { color = Color.rgb(190, 198, 186); strokeWidth = 2f; style = Paint.Style.STROKE }
        canvas.drawRect(0f, 0f, 256f, 256f, line); canvas.drawLine(0f, 90f, 256f, 150f, line); canvas.drawLine(120f, 0f, 90f, 256f, line)
        canvas.drawText(url.substringAfter("org/").removeSuffix(".png"), 12f, 28f, Paint().apply { color = Color.rgb(120, 128, 118); textSize = 18f })
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
