package kere.capture

/*
 * ============================================================================================
 * SAMPLE ALERT TEXTS. EVERY VALUE HERE IS MADE UP.
 *
 * The names, amounts, account digits, card digits, references and phone numbers are invented.
 * The wording follows the usual formats of each bank and app from general knowledge.
 * It has NOT been checked against real alerts. Before the alert reader is trusted, each format
 * must be compared with the owner's own alerts (numbers masked) and corrected here.
 * ============================================================================================
 */
internal object Fixtures {

    // ---- Spec section 16, Alerts table ----
    const val HDFC_UPI_SENT = "Sent Rs.650.00 From HDFC Bank A/C *1234 To RAMESH KUMAR On 30/12/26 Ref 636512345678"
    const val ICICI_UPI_DEBIT =
        "ICICI Bank Acct XX123 debited for Rs 650.00 on 30-Dec-26; RAMESH KUMAR credited. UPI:636512345678."
    const val ICICI_CARD_SPENT =
        "INR 899.00 spent using ICICI Bank Card XX9876 on 30-Dec-26 on AMAZON PAY IN. Avl Limit: INR 1,20,000.00."
    const val SBI_UPI_DEBIT =
        "Dear UPI user A/C X1234 debited by 150.0 on date 30Dec26 trf to RAJESH STORES Refno 636512345678."
    const val GPAY_PAID_YOU = "Ravi K paid you ₹200.00"
    const val OTP_FOR_PURCHASE = "482913 is your OTP for Rs 500 at Amazon"
    const val HDFC_MANDATE_UPCOMING = "Rs.500 will be debited from A/c XX1234 on 05-01-27 for NETFLIX mandate"
    const val UPI_PAYMENT_FAILED = "Your payment of ₹500 to Zomato failed"

    // ---- ICICI Bank ----
    const val ICICI_UPI_DEBIT_WITH_WARNING =
        "ICICI Bank Acct XX123 debited for Rs 650.00 on 30-Dec-26; RAMESH KUMAR credited. UPI:636512345678. " +
            "Call 18002662 for dispute. SMS BLOCK 123 to 9215676766."
    const val ICICI_UPI_CREDIT =
        "Dear Customer, Acct XX123 is credited with Rs 650.00 on 30-Dec-26 from RAMESH KUMAR. " +
            "UPI:636512345678-ICICI Bank."
    const val ICICI_CARD_SPENT_WITH_WARNING =
        "INR 899.00 spent using ICICI Bank Card XX9876 on 30-Dec-26 on AMAZON PAY IN. " +
            "Avl Limit: INR 1,20,000.00. If not you, call 1800 2662/SMS BLOCK 9876 to 9215676766."
    const val ICICI_NEFT_CREDIT =
        "ICICI Bank Account XX123 credited:Rs. 50,000.00 on 30-Dec-26. Info NEFT-HDFCN52026123012345-ACME CORP. " +
            "Available Balance is Rs. 75,000.00."
    const val ICICI_ACH_DEBIT =
        "ICICI Bank Acc XX123 debited Rs. 649.00 on 30-Dec-26 InfoACH*NETFLIX.Avl Bal Rs. 5,000.00." +
            "To dispute call 18002662 or SMS BLOCK 123 to 9215676766"
    const val ICICI_IMOBILE_TITLE = "ICICI Bank"
    const val ICICI_IMOBILE_DEBIT =
        "Your A/c XX123 is debited with INR 650.00 on 30-Dec-26 towards RAMESH KUMAR. UPI Ref no. 636512345678."
    const val ICICI_EMAIL_SENDER = "ICICI Bank Credit Cards"
    const val ICICI_EMAIL_CARD_USED =
        "Transaction alert for your ICICI Bank Credit Card. Dear Customer, Your ICICI Bank Credit Card XX9876 " +
            "has been used for a transaction of INR 899.00 on Dec 30, 2026 at 14:05:33. Info: AMAZON PAY IN. " +
            "The Available Credit Limit on your card is INR 1,20,000.00."
    const val ICICI_EMAIL_ACCOUNT_DEBIT =
        "Dear Customer, your ICICI Bank Account XX123 has been debited with INR 650.00 on 30-Dec-26. " +
            "Info: UPI-636512345678-RAMESH KUMAR. The Available Balance is INR 5,000.00."

    // ---- State Bank of India and SBI Card ----
    const val SBI_UPI_DEBIT_WITH_WARNING =
        "Dear UPI user A/C X1234 debited by 150.0 on date 30Dec26 trf to RAJESH STORES Refno 636512345678. " +
            "If not u? call 1800111109. -SBI"
    const val SBI_USER_DEBIT =
        "Dear SBI User, your A/c X1234-debited by Rs500.0 on 30Dec26 transfer to RAMESH KUMAR Ref No 636512345678. " +
            "If not done by u, fwd this SMS to 9223008333/Call 1800111109 or 09449112211 to block UPI -SBI"
    const val SBI_USER_CREDIT =
        "Dear SBI User, your A/c X1234-credited by Rs.200 on 30Dec26 transfer from RAVI K Ref No 636512345679 -SBI"
    const val SBI_UPI_CREDIT =
        "Dear UPI user A/C X1234 credited by 200.0 on date 30Dec26 trf from RAVI K Refno 636512345679. -SBI"
    const val SBI_DEPOSIT_CREDIT =
        "Your A/C XXXXX001234 Credited INR 5,000.00 on 30/12/26 -Deposit by transfer from Mr. RAVI K. " +
            "Avl Bal INR 12,345.67-SBI"
    const val SBI_CARD_SPENT =
        "Rs.899.00 spent on your SBI Credit Card ending 9876 at AMAZON on 30/12/26. " +
            "Trxn. not done by you? Report at https://sbicard.com/Dispute"
    const val SBI_ATM_WITHDRAWAL =
        "Dear Customer, Rs.2000 withdrawn at SBI ATM S1BW000123 from A/cX1234 on 30Dec26 Transaction Number 1234. " +
            "Available Balance Rs.12345.67. If not withdrawn by you, forward this SMS to 9223008333/" +
            "call 1800111109 to block your card."
    const val SBI_DEBIT_CARD_PURCHASE =
        "Dear Customer, thank you for using your SBI Debit Card XX9876 for a purchase worth Rs 899.00 " +
            "on POS 123456 at AMAZON txn# 636512345678."

    // ---- Axis Bank ----
    const val AXIS_UPI_DEBIT =
        "INR 650.00 debited\nA/c no. XX1234\n30-12-26, 14:05:33\nUPI/P2M/636512345678/RAMESH KUMAR\n" +
            "Not you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank"
    const val AXIS_UPI_DEBIT_OLDER =
        "Debit INR 650.00\nA/c no. XX1234\n30-12-26 14:05:33\nUPI/P2M/636512345678/RAMESH KUMAR\n" +
            "SMS BLOCKUPI Cust ID to 919951860002, if not you - Axis Bank"
    const val AXIS_UPI_CREDIT_OLDER =
        "Credit INR 200.00\nA/c no. XX1234\n30-12-26 14:05:33\nUPI/P2A/636512345679/RAVI K\nAxis Bank"
    const val AXIS_UPI_CREDIT =
        "INR 200.00 credited\nA/c no. XX1234\n30-12-26, 14:05:33 IST\nUPI/P2A/636512345679/RAVI K/HDFC Bank\nAxis Bank"
    const val AXIS_UPI_CREDIT_ONE_LINE =
        "INR 200.00 credited to A/c no. XX1234 on 30-12-26 at 14:05:33 IST. " +
            "Info- UPI/P2A/636512345679/RAVI K/HDFC Bank. Avl Bal- INR 5000.00 - Axis Bank"
    const val AXIS_CARD_SPENT =
        "Spent INR 899 Axis Bank Card no. XX9876 30-12-26 14:05:33 IST AMAZON Avl Limit: INR 120000 " +
            "Not you? SMS BLOCK 9876 to 919951860002"
    const val AXIS_CARD_SPENT_LINES =
        "Spent\nCard no. XX9876\nINR 899\n30-12-26 14:05:33\nAMAZON\nAvl Lmt INR 120000\n" +
            "SMS BLOCK 9876 to 919951860002, if not you - Axis Bank"

    // ---- HDFC Bank ----
    const val HDFC_UPI_DEBIT_TO_UPI_ID =
        "HDFC Bank: Rs 650.00 debited from a/c **1234 on 30-12-26 to VPA ramesh@okicici(UPI Ref No 636512345678). " +
            "Not you? Call on 18002586161 to report"
    const val HDFC_UPI_RECEIVED =
        "Received Rs.200.00 from Ravi K in your HDFC Bank A/c XX1234. UPI Ref: 636512345679"
    const val HDFC_UPI_DEBIT_ID_AND_NAME =
        "HDFC Bank: Rs 650.00 debited from a/c **1234 on 30-12-26 to VPA ramesh@okicici RAMESH KUMAR " +
            "(UPI Ref No 636512345678)"

    // ---- PhonePe and Google Pay notifications ----
    const val PHONEPE_TITLE = "PhonePe"
    const val GPAY_TITLE = "Google Pay"
    const val PHONEPE_PAID_TO = "Paid ₹250 to Ramesh Kirana"
    const val PHONEPE_AMOUNT_PAID_TO = "₹250 paid to Ramesh Kirana"
    const val PHONEPE_PAID_TWENTY = "Paid ₹20 to City Parking"
    const val GPAY_YOU_PAID = "You paid ₹250.00 to Ramesh Kirana"
    const val GPAY_RECEIVED_FROM = "You received ₹200 from Ravi K"
    const val GPAY_SENT_YOU = "Ravi K has sent you ₹200"
    const val PAYMENT_SUCCESSFUL = "Payment of ₹250.00 to Ramesh Kirana successful"
    const val PAYMENT_SUCCESSFUL_NO_AMOUNT = "Payment to Ramesh Kirana successful"
    const val PAID_TO_DARWIN = "Paid ₹250 to Darwin Stores"
    const val PAID_TO_MIXED_CASE_NAME = "Paid ₹250 to McDonald's"

    // ---- Bank email that repeats a PhonePe payment, for the duplicate tests ----
    const val BANK_EMAIL_UPI_DEBIT =
        "Dear Customer, your ICICI Bank Account XX123 has been debited with INR 250.00 on 30-Dec-26. " +
            "Info: UPI-636512345681-RAMESH KIRANA STORES."
    const val BANK_SMS_UPI_DEBIT =
        "ICICI Bank Acct XX123 debited for Rs 250.00 on 30-Dec-26; RAMESH KIRANA STORES credited. UPI:636512345681."

    // ---- One-time codes ----
    const val OTP_FOR_CARD =
        "OTP for txn of INR 500.00 at AMAZON on ICICI Bank Card XX9876 is 482913. Valid for 5 mins. " +
            "Do not share OTP with anyone."
    const val OTP_WARNING_FIRST = "Do not share OTP with anyone. 482913 is your OTP for Rs 500 at Amazon"
    const val OTP_ALSO_SENT_BY_EMAIL = "482913 is your OTP. It was also sent to your email."
    const val ONE_TIME_PASSWORD = "Your one-time password for net banking login is 482913."
    const val VERIFICATION_CODE = "482913 is your verification code for Kere Pay."
    const val UPI_PIN_CHANGED = "Your UPI PIN was changed on 30-12-26."
    const val DEBIT_WITH_OTP_WARNING =
        "Rs 650.00 debited from A/c XX1234 on 30-12-26 to RAMESH KUMAR. UPI Ref 636512345678. " +
            "Never share your OTP or UPI PIN with anyone."
    const val DEBIT_THAT_NAMES_UPI_PIN =
        "Rs 650.00 debited from A/c XX1234 to RAMESH KUMAR for a UPI PIN approved payment"
    const val HIDDEN_BY_ANDROID = "Sensitive notification content hidden"

    // ---- Offers ----
    const val OFFER_LOAN = "You have a pre-approved personal loan of Rs 5,00,000 from ICICI Bank. Apply now."
    const val OFFER_UP_TO = "Shop today and save up to ₹500 on groceries with PhonePe."
    const val OFFER_WIN = "Spent Rs 5,000 this month? You could win a trip to Goa."
    const val OFFER_COUPON = "Your coupon for Rs 100 is credited. Use code SAVE100."

    // ---- Bills and reminders ----
    const val CARD_BILL_DUE = "Your SBI Card bill of Rs 5,000.00 is due on 05/01/27. Minimum amount due Rs 250.00."
    const val CARD_STATEMENT =
        "Statement generated for ICICI Bank Card XX9876. Total amount due INR 12,345.00, due date 15-Jan-27."
    const val BILL_OVERDUE = "Your electricity bill of Rs 1,450 is overdue. Pay today to avoid a late fee."

    // ---- Upcoming payments ----
    const val ICICI_AUTOPAY_UPCOMING =
        "Dear Customer, Rs 649.00 will be debited from your ICICI Bank Account XX123 on 05-Jan-27 " +
            "towards Netflix for AutoPay."
    const val AXIS_MANDATE_SCHEDULED =
        "INR 649.00 is scheduled for debit on 05-01-27 towards NETFLIX UPI mandate. Axis Bank"
    const val REFUND_NOT_YET_BACK =
        "Refund of Rs 899.00 initiated by AMAZON. It will be credited to your account in 5-7 working days."

    // ---- Failed payments ----
    const val CARD_DECLINED =
        "Transaction of INR 899.00 on Axis Bank Card XX9876 at AMAZON was declined due to insufficient limit."
    const val UPI_UNSUCCESSFUL = "Your UPI transaction of Rs 500.00 to Zomato was unsuccessful."
    const val UPI_FAILED_REFUND_LATER =
        "Your UPI payment of Rs 500.00 to Zomato failed. The amount debited will be refunded within 3 working days."

    // ---- Payment requests ----
    const val GPAY_REQUESTED = "Ravi K requested ₹200"
    const val COLLECT_REQUEST =
        "You have received a collect request of Rs 200.00 from RAVI K (ravi@okaxis). Approve it in your UPI app."

    // ---- Reversals and refunds ----
    const val UPI_REVERSED =
        "Dear Customer, your UPI txn of Rs 500.00 to Zomato has failed and the amount has been reversed " +
            "to A/c XX1234. Ref 636512345680"
    const val CARD_REFUND =
        "Refund of INR 899.00 from AMAZON has been credited to your ICICI Bank Card XX9876 on 30-Dec-26."
    const val CREDITED_BACK = "Rs 500.00 credited back to A/c XX1234 on 30-12-26 for UPI txn 636512345680."
    const val REVERSAL_NO_AMOUNT = "Your transaction has been reversed."

    // ---- Balances and limits ----
    const val BALANCE_BEFORE_AMOUNT = "Avl Bal Rs 12,345.67. Rs 650.00 debited from A/c XX1234 to RAMESH KUMAR"
    const val BALANCE_AFTER_AMOUNT_WITHOUT_SIGN =
        "A/C X1234 debited by 150.0 on 30Dec26 trf to RAJESH STORES. Avl Bal Rs 5,000.00"

    // ---- Amount formats ----
    const val AMOUNT_WITH_LAKH_COMMAS = "Rs.1,20,000.50 debited from A/c XX1234 to RAMESH KUMAR"
    const val AMOUNT_INR_WHOLE = "INR 650 debited from A/c XX1234 to RAMESH KUMAR"
    const val AMOUNT_RUPEE_SIGN = "₹650 paid to Ramesh Kumar"
    const val AMOUNT_SLASH_DASH = "Rs 650/- debited from A/c XX1234 to RAMESH KUMAR"

    // ---- Not payments ----
    const val DEBITED_NO_AMOUNT = "An amount was debited from your A/c XX1234. Check your statement."
    const val CHAT_MESSAGE = "See you at 6 this evening"
    const val AMOUNT_NOT_MOVED = "Your FASTag is running low. Recharge with Rs 500 today."

    // ---- Odd text that must be read without an error ----
    val ODD_TEXTS = listOf(
        "",
        "   \n  ",
        "₹",
        "Rs",
        "Not you?",
        "Rs 99999999999999999999999999 debited from A/c XX1234",
        "Rs 650 debited on 31/02/26 at 25:99:99 to RAMESH KUMAR",
        "Rs 650 debited on 99-Dec-26 12:61 PM",
        "UPI/P2M//",
        "paid you",
        "; credited to from at on Info:",
        "Rs 1 paid to " + "A".repeat(5_000),
    )

    // ---- Dates ----
    const val DEBIT_DATED_YESTERDAY = "Rs 650.00 debited from A/c XX1234 on 30/12/26 to RAMESH KUMAR"
    const val DEBIT_DATED_LAST_YEAR = "Rs 650.00 debited from A/c XX1234 on 30/12/25 to RAMESH KUMAR"
}
