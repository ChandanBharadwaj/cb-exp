package kere.capture

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertIs

internal const val GOOGLE_MESSAGES = "com.google.android.apps.messaging"
internal const val GMAIL = "com.google.android.gm"
internal const val PHONEPE = "com.phonepe.app"
internal const val GOOGLE_PAY = "com.google.android.apps.nbu.paisa.user"
internal const val IMOBILE = "com.csam.icici.bank.imobile"
internal const val UNKNOWN_APP = "com.example.chat"

internal val india: ZoneId = ZoneId.of("Asia/Kolkata")

/** Epoch milliseconds of a local date and time in India, such as "2026-12-30T14:06:00". */
internal fun millis(localDateTime: String): Long =
    LocalDateTime.parse(localDateTime).atZone(india).toInstant().toEpochMilli()

/** All sample alerts arrive at this time unless a test says otherwise. */
internal val ALERT_TIME = millis("2026-12-30T14:06:00")

internal fun sms(body: String, sender: String = "AD-BANKIN", atMillis: Long = ALERT_TIME) =
    RawAlert(GOOGLE_MESSAGES, sender, body, atMillis, fromMessageList = true)

internal fun email(body: String, sender: String, atMillis: Long = ALERT_TIME) =
    RawAlert(GMAIL, sender, body, atMillis, notificationKey = "0|$GMAIL|1|null|10123")

internal fun fromApp(packageName: String, title: String, body: String, atMillis: Long = ALERT_TIME, id: Int = 7) =
    RawAlert(packageName, title, body, atMillis, notificationKey = "0|$packageName|$id|null|10123")

internal fun read(alert: RawAlert): Reading = readAlert(alert, india)

internal fun paid(alert: RawAlert): ParsedPayment = assertIs<Reading.Payment>(read(alert)).payment

internal fun ignoredReason(alert: RawAlert): String = assertIs<Reading.Ignored>(read(alert)).reason
