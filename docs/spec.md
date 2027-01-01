# Kere: product and implementation specification

Version 2, 31 December 2026
Status: specification only. Nothing is built.

*Kere* is Kannada for lake or tank.

## How to use this file

- **Must** is required. **Start value** may be tuned on a real phone without changing this spec.
- If two parts disagree, the order of authority is: section 4 (money rules), section 16 (tests), then everything else.
- Anything not described here is out of scope for version 1. Do not add it.
- Personal values such as income, bills and festival targets are **entered in the app**, never written into code.
- All rupee figures are made-up samples that add up. They are also the test data in section 16.

### Contents

1. Product summary
2. Scope and fixed decisions
3. Data model
4. Money rules
5. Capturing payments from notifications
6. Importing the monthly sheet
7. Categories, bills, festivals and questions
8. Look
9. The 3D scene
10. Screens
11. Motion
12. Navigation and gestures
13. Analysis and wording
14. Settings, privacy and backup
15. Architecture
16. Tests with expected results
17. Build order and definition of done

---

## 1. Product summary

Your month is a lake. The water level is the money you can still spend. You open the app, see the level and one exact number, and leave in two seconds. To know more, you dive:

| Layer | Question it answers |
|---|---|
| **Surface** | How much room do I have left? |
| **Shallows** | What can I control? |
| **Deep** | What is already committed? |
| **Lake bed** | What are my patterns? |

Festivals are lamps drifting closer. Payments that need an explanation arrive as paper boats. At month end the lake becomes a kolam, a drawing made from that month's days.

**Main rule: the picture gives the feeling, the number gives the fact.** Every object that represents money shows its exact rupees beside it.

---

## 2. Scope and fixed decisions

### Required by the owner

1. Track PhonePe, GPay, cards and other payments automatically from notifications, from install day.
2. For one user. Everything works without a connection, except finding new place names and loading new parts of the map. Changed 1 January 2027: the internet is allowed.
3. Check each month against a sheet the owner prepares from bank and card statements.
4. Show where money goes, what can be controlled and the room left this month.
5. Plan for upcoming Hindu festivals.
6. Ask when a payment needs more information.
7. Feel animated, layered and modern, with 3D elements and transitions between layers.
8. Always show the numbers.
9. Not look like a tracker app or generic AI design.
10. Save where the phone was when a payment alert arrived. Added 1 January 2027.
11. Show those places as pins dropped on a real street map. Added 1 January 2027.

### Decisions made so implementation is not blocked

| Topic | Decision |
|---|---|
| Name | Kere |
| Platform | Native Android, Kotlin, minimum Android 10 (API 29), portrait only |
| Internet | Allowed. Version 1 uses it only for the map and place names. Amounts, payees, accounts and alert text are never sent. No analytics, ads or crash reporting |
| Month | Calendar month in the phone's time zone |
| Currency | Indian rupees only |
| Statement check | Import of one Excel sheet (section 6). The app never reads PDFs |
| Unused room at month end | Does not carry over. It is shown as "left over" |
| Festival and savings money | Set aside on paper only. The app never moves money |
| App language | English, with text kept in resource files |
| Users | One person's spending. Household spending counts only if paid from the owner's accounts |
| Distribution | Installed directly on the owner's phone, not on Google Play |

### Out of scope

PDF reading, bank login, cloud sync, chat, investment tracking, multiple users, iPhone, tablets, home screen widgets, and points, streaks or badges.

---

## 3. Data model

SQLite through Room. Amounts are whole **paise** in a `Long`. Times are epoch milliseconds. Dates without a time are `yyyy-MM-dd` text.

### `account`

| Column | Type | Notes |
|---|---|---|
| id | Long, key | |
| name | Text, unique | As in the sheet, such as `HDFC 1234` |
| type | Text | `BANK`, `CARD`, `WALLET` |
| bank | Text | |
| last4 | Text | May hold 3 or 4 digits. May be empty |

### `payment`

| Column | Type | Notes |
|---|---|---|
| id | Long, key | |
| at | Long | Payment time. Sheet rows with only a date use 12:00 local time |
| paise | Long | Always above 0 |
| direction | Text | `OUT` or `IN` |
| rawPayee | Text | As received |
| payeeKey | Text, indexed | `rawPayee` in lower case with everything except letters, digits and `@` removed |
| displayPayee | Text | Shown name |
| categoryId | Text | Section 7 |
| accountId | Long, may be null | |
| channel | Text | `UPI`, `CARD`, `ATM`, `BANK`, `CASH` |
| reference | Text | May be empty |
| origin | Text | `ALERT`, `SHEET`, `MANUAL` |
| status | Text | `CONFIRMED` or `TO_CHECK`. Both count in totals |
| oneTime | Boolean | Left out of the daily average |
| fromCash | Boolean | Section 4, cash |
| billId | Long, may be null | Set when it pays a bill |
| festivalId | Long, may be null | Set when it belongs to a festival |
| note | Text | |
| categorySetByUser | Boolean | Automatic rules never overwrite a user choice |

### `alert`

| Column | Type | Notes |
|---|---|---|
| id | Long, key | |
| fingerprint | Text, unique | Section 5 |
| packageName, sender, body | Text | |
| at | Long | |
| result | Text | `COUNTED`, `MERGED`, `REVIEW`, `IGNORED` |
| reason | Text | Plain sentence |
| paymentId | Long, may be null | |

Alert text is deleted after 120 days. Payments are never deleted automatically.

### Other tables

| Table | Columns |
|---|---|
| `payee_rule` | payeeKey + direction (key), displayPayee, categoryId |
| `bill` | id, name, expectedPaise, dueDay (1–31), everyMonths (1, 2, 3, 6 or 12), firstMonth, payeeKey, active |
| `festival` | id, name, date, targetPaise, active |
| `festival_contribution` | festivalId + month (key), paise |
| `month_plan` | month (key), incomePaise, savingsPaise, frozen |
| `category_plan` | month + categoryId (key), reducePercent, madeAt |
| `question` | id, type, paymentId, state (`OPEN`, `ANSWERED`, `ASIDE`), createdAt |
| `import_batch` | id, fileName, importedAt, rowCount, addedCount |
| `import_row` | rowKey (unique), batchId, paymentId, addedPayment (Boolean) |
| `statement_check` | id, batchId, accountId, from, to, openingPaise, closingPaise, differencePaise |
| `source` | packageName (key), label, mode (`COUNT`, `ASK`, `IGNORE`) |
| `setting` | name (key), value |
| `place` | id, name (may be empty), latitude, longitude, createdAt |
| `payment_place` | paymentId (key), placeId, latitude, longitude, accuracyMetres, takenAt. The last four are emptied after 120 days |

If `dueDay` does not exist in a month, use that month's last day.

---

## 4. Money rules

These live in one plain Kotlin module with no Android code. Every screen reads its numbers from here, and no screen calculates its own.

### Definitions

| Name | Rule |
|---|---|
| `income` | Planned income + payments in **Extra income** |
| `savings` | Planned savings target |
| `festival` | Sum of this month's festival contributions |
| `fixed` | For each bill due this month: the amount paid if paid, otherwise the expected amount |
| `pool` | income − savings − festival − fixed |
| `spent` | Money out in controllable categories − **Refund** and **Paid back** money in + festival spending above its lamp |
| **`room`** | **pool − spent** |

A salary credit goes to **Salary** and does not change `income`, because it is already planned. If it differs from planned income by more than 1%, ask: "Salary was ₹1,18,000. Update this month's income?"

### Derived numbers

`daysInMonth` is the length of the month. `daysLeft` includes today. `doneDays = daysInMonth − daysLeft`.

`startRoom` is `room` without today's payments. Using it keeps the daily figure and the pace steady through the day.

| Number | Formula | Shown as |
|---|---|---|
| Water level | `room ÷ pool`, held between 0 and 1. Uses live `room` | Water height |
| Pace level | `daysLeft ÷ daysInMonth` | Plaster mark on the steps |
| Room per day | `startRoom ÷ daysLeft`, rounded down, never below 0 | "₹1,284 a day" |
| Pace gap | `pool × daysLeft ÷ daysInMonth − startRoom` | Above 0: "₹1,332 behind pace". Below 0: "ahead of pace". Within ₹50: "on pace" |
| Daily average | `spent` before today, without `oneTime` payments, ÷ `doneDays` | Not shown |
| Forecast | `startRoom − daily average × daysLeft` | "₹2,294 short" or "₹176 left", always with "estimate" |

- The forecast is hidden until `doneDays` is 7 or more.
- If `pool` is 0 or less, the level is 0 and the screen says: "Commitments are ₹X more than income." The daily figure, pace and forecast are hidden.
- Display rounds half up to whole rupees. Calculations always use paise.

### Counting rules

1. **Same payment, several alerts:** counts once (section 5).
2. **Card purchases** count on the purchase date.
3. **Card bill payments and own transfers** never count.
4. **Savings and investments** never count as spending. The savings target already covers them.
5. **Refunds** reduce `spent` in the month they arrive.
6. **Festival spending** uses that festival's lamp first. Only the part above its saved amount goes into `spent`, under **Festivals and gifts**.
7. **Bill payments** belong to `fixed`, not to `spent`.
8. **Uncategorised** money out counts as controllable until it is sorted.
9. **Uncategorised** money in counts as nothing until its question is answered.

### Cash

- An ATM withdrawal goes to **Cash withdrawal** and counts in full.
- A manual cash entry has a tick box, "Paid from withdrawn cash". It is on by default if there was a withdrawal in the last 30 days.
- When ticked, `fromCash` is true. The amount moves from **Cash withdrawal** to the chosen category, and the total does not change.
- Per month: `cash category = max(0, withdrawals − fromCash total)`. If more cash is spent than withdrawn, the extra adds to the total.

### Festival contributions

At the start of each month, for every active festival with a target:

```
months left = calendar months from this month up to, but not including, the festival month
              (minimum 1)
contribution = (target − already set aside), divided by months left, rounded up to a rupee
```

- The contribution is stored and stays fixed for that month unless the owner edits it.
- It counts as set aside from the first day of the month.
- When a festival is added mid-month, this month's contribution is calculated at once.
- Seven days after the festival, unspent money is released and shown as "₹800 not used". It is not added to `room`.

### Editing the past

Finished months stay open to corrections and recalculate. Changing income, savings, bills or festivals affects this month and later ones only, unless the owner opens the earlier month and edits it there.

---

## 5. Capturing payments from notifications

A `NotificationListenerService` reads notifications. When the listener reconnects, it processes notifications still on screen. All work runs on one background queue, in order.

### Step 1: read the text

1. Skip group summaries, ongoing notifications and the app's own.
2. If the notification has a message list (`EXTRA_MESSAGES`), handle each message separately with its own time.
3. Otherwise use the longer of `EXTRA_BIG_TEXT` and `EXTRA_TEXT`.
4. For payment and bank apps, put the title in front of the text. For SMS and email, the title is the sender.

**Fingerprint**, so a re-posted notification is never counted twice:

- Message list: package, message time and text
- Others: notification key, time rounded down to 10 minutes, and text

### Step 2: decide the source

| Source type | Default |
|---|---|
| Known UPI app | Count |
| Known bank app | Count |
| SMS app, sender is a business header | Count |
| SMS app, sender is a phone number or a saved contact | Ask |
| SMS app, sender header ends in `-P` (promotional) | Ignore |
| Email app, sender name contains a bank or card name | Count |
| Email app, anyone else | Ask |
| Any other app | Ask |

"Ask" sends the alert to Review and counts nothing until accepted. The owner can change the mode per app.

**Known apps** are kept in a resource file, so they can be edited without touching code. These package names are from general knowledge and **must be checked on the owner's phone in build step 2**:

| App | Package |
|---|---|
| Google Messages | `com.google.android.apps.messaging` |
| Samsung Messages | `com.samsung.android.messaging` |
| Gmail | `com.google.android.gm` |
| PhonePe | `com.phonepe.app` |
| Google Pay | `com.google.android.apps.nbu.paisa.user` |
| Paytm | `net.one97.paytm` |
| BHIM | `in.org.npci.upiapp` |
| CRED | `com.dreamplug.androidapp` |

Add the owner's bank apps from the package names seen in step 2.

### Step 3: understand the text

Run in this order and stop at the first match:

1. **Drop without saving** if it contains OTP, "one-time password", "verification code" or "UPI PIN".
2. Cut everything from "Not you", "If not you", "If not done" or "To dispute" onwards.
3. Remove balance and limit phrases, such as "Avl Limit: INR 1,20,000", so they are never read as the amount.
4. **Find the amount:** the first number after `Rs`, `INR` or `₹`. If none, the number after "debited by" or "credited by". If still none, drop without saving.
5. **Ignore, with a reason,** if it matches one of these:

| Contains | Reason shown |
|---|---|
| failed, declined, unsuccessful, has been reversed | Payment failed or was reversed |
| will be debited, scheduled for, upcoming, mandate created | Upcoming payment, not paid yet |
| requested money, collect request | Payment request |
| amount due, due date, overdue, statement generated | Bill or reminder |
| pre-approved, offer, up to ₹, win, apply now, coupon | Looks like an offer |

6. **Direction:** whichever kind of word comes first.
   - Out: debited, spent, sent, paid, withdrawn, deducted, transferred, charged
   - In: credited, received, "paid you", "sent you", refunded, deposited
   - Neither: ignore with "No sign that money moved"
7. **Payee, reference, account digits, bank and channel** where present. Prefer a name over a UPI ID, and a UPI ID over nothing.

A 12-digit reference means the channel is UPI. "Withdrawn" or "ATM" means ATM.

### Step 4: is it the same payment?

Compare with payments of the same amount and direction:

1. Both have references and they match, within 48 hours: **same**.
2. Both have references and they differ: **different**.
3. Both have account digits and they differ: **different**.
4. The stored payment already has an alert from this app: **different**. One app sends one alert per payment.
5. Within 30 minutes: **same**. If several fit, prefer a similar payee name, then the closest time.
6. Otherwise: **different**.

When merging, fill empty fields and keep the better payee name. A merged alert has a "Count separately" action.

### Step 5: save the place

Off until the owner turns it on. It never delays or blocks a payment: save the payment first, then add the place.

**Save a place only when all of these are true:**

- The alert was counted, is money out, and is not linked to a bill
- The alert is not from a sheet, a manual entry or an email
- The payment was not online. Keep a list of online payees in the resource file, such as Swiggy, Amazon and Uber
- The alert's own payment time, if it has one, is within 10 minutes of its arrival

**Read the position**

1. Use the last known position if it is under 2 minutes old and accurate to 100 m.
2. Otherwise ask once with `LocationManager.getCurrentLocation`, and give up after 20 seconds. It needs Android 11. On Android 10, use only the last known position.
3. If nothing arrives, or accuracy is worse than 200 m, save no place.
4. If two alerts are merged, keep the place from the first.

**Match it to a place**

- Use the nearest saved place within 150 m. Otherwise make a new one with no name.
- A new place gets its area name from the lookup below. The owner can rename it.
- Until a name is found, describe it by distance and direction from the nearest named place: "3 km south of Home".
- If the owner gives two places the same name, join them.

**What a place may do:** order the suggested answers to a question, group spending, and help search. It never sets a category by itself and never changes an amount.

**Permissions:** `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` and `ACCESS_BACKGROUND_LOCATION`. Alerts arrive while the app is closed, so "While using the app" is not enough. Ask for the first two, then for background access separately. From Android 11 that second step opens a settings page. Use the label from `getBackgroundPermissionOptionLabel()`.

**Find the name**

- Use Android's `Geocoder` once for each new place, not for each payment. It needs no key or account. Check `isPresent()` first.
- From Android 13, use the version with a listener. Before that, call it off the main thread.
- Use the area name, then the street. It returns addresses, not reliable shop names, so never show one as the shop.
- With no connection or no result, save the place without a name and try again when there is a connection.
- "Open in Maps" hands the position to the owner's map app.

**The map**

The map is a screen of its own, never part of Home, Spending or a payment. Those only carry a "See on map" link. Changed 1 January 2027.

It is a real street map that can be dragged, pinched and zoomed. The working reference is `docs/prototype/map.js`.

| Opened from | Shows |
|---|---|
| Spending, By place | One pin for each place, with the total spent there |
| A pin, a place or a payment | That place up close, one pin for each shop, and a "See payments" button |

Back goes from one place to all places, then to where the owner came from. If the map was opened at one place, Back leaves at once.

- Pins drop from above, squash as they land, and push out a ring. They fall one after another, 110 ms apart, 760 ms each. With reduced motion they simply appear.
- Pins drop when the map opens, when it moves between all places and one place, and when a payment is new. They do not drop again after other changes.
- A pin has the colour of the most common category at that place. Its label moves to the side where it covers least.
- Spending, By place always has the same places as a list, so nothing depends on reading the map or on a connection.
- Online payments and payments with no place are in the list only.
- Use MapLibre with OpenStreetMap data, not a map that needs an account. Choose the map source in build step 2: a saved area on the phone keeps every view private, while a map server sees which area is viewed.
- Always show "© OpenStreetMap" on the map. Its licence requires this.

### Limits to show the owner honestly

- A place is where the phone was, not where the shop is. Say "near Office", never "at".
- Android limits how often a closed app gets its position, so some payments will have no place. Measure how many in build step 2.
- Finding a name sends that position to the phone's map service, which is usually Google's. Nothing else is sent with it.
- The name is the area, not the shop.

- UPI apps may not notify you of your own payments. Bank alerts are more dependable.
- From January 2027 HDFC stops SMS alerts for UPI payments of ₹500 or less, and ICICI does so for all electronic payments. Setup must ask the owner to turn on bank email alerts.
- Some phones stop background apps. Setup must cover battery and autostart settings.

If no notification of any kind has been seen for 24 hours, the Surface shows: "Tracking may have stopped. Check settings."

---

## 6. Importing the monthly sheet

The owner converts bank and card statements into one Excel file and imports it. One file can hold several accounts.

### File format

The app reads `.xlsx` directly, so **no second file is needed**. A `.csv` with the same columns is also accepted.

| Column | Required | Format |
|---|---|---|
| Date | Yes | A real Excel date, or text as `dd-MM-yyyy`, `dd/MM/yyyy` or `yyyy-MM-dd` |
| Description | Yes | Text from the statement |
| Money out | One of the two | Positive number |
| Money in | One of the two | Positive number |
| Account | Yes | Short name such as `HDFC 1234` |

Example:

| Date | Description | Money out | Money in | Account |
|---|---|---:|---:|---|
| 05-01-2027 | Ramesh Kumar | 650 | | HDFC 1234 |

**Reading rules**

- Use the first sheet. The first row is the header.
- Match column names without regard to capital letters, extra spaces or order. Ignore extra columns.
- Accept amounts stored as text, with commas, `₹`, `Rs` or `INR`.
- Text dates are always read **day first**, except `yyyy-MM-dd`.
- Skip fully empty rows, and rows whose description starts with `EXAMPLE`.
- For cards, a purchase is Money out. A bill payment or refund is Money in.
- Limits: 10 MB and 5,000 rows.
- An `.xlsx` file is a zip of XML. Read it with `ZipInputStream` and `XmlPullParser`, supporting shared strings, inline strings, stored formula results, and both 1900 and 1904 date systems. Do not add a spreadsheet library. Refuse any file that unpacks to more than 100 MB.

### Import steps

1. **Choose** a file with the Android file picker.
2. **Read** it. If any row has an error, nothing is imported. Show a list with row numbers.
3. **New accounts:** for each unknown name, ask for bank, card or wallet.
4. **Balances (optional):** for each account, ask for the first and last date and the opening and closing balance. "Skip" is always available.
5. **Preview:** "148 rows: 131 already recorded, 17 new, 2 to check." Every group can be opened.
6. **Confirm.** Everything is saved in one database transaction.
7. **Result**, with **Undo import** available until the next import.

### Errors

| Problem | Message |
|---|---|
| Missing column | "The Date column is missing." |
| Bad date | "Row 14: the date cannot be read." |
| Date in the future | "Row 14: the date is in the future. Day and month may be swapped." |
| Both amounts filled | "Row 14: use Money out or Money in, not both." |
| No amount | "Row 14: the amount is missing." |
| Zero or negative amount | "Row 14: the amount must be above 0." |
| No account | "Row 14: the account is missing." |
| Not a readable file | "That file could not be read. Your data has not changed." |

### Matching rows to recorded payments

A row and a payment can match only if all are true:

- Same amount and same direction
- Same account, or the payment has no account yet
- The sheet date is from **1 day before to 3 days after** the payment date, because banks post late

Sort all possible pairs by these keys, in order, then take each pair whose row and payment are both unused:

1. Same known account first
2. Payee names sharing a word first
3. Smallest date difference
4. Lowest row number
5. Oldest payment

**Then**

| Result | Action |
|---|---|
| Matched | Set the account if missing. Set status to `CONFIRMED`. Keep the app's payee, category and time |
| Row without a payment | Add a payment with origin `SHEET` |
| Payment without a row, inside the statement dates for that account | Set status to `TO_CHECK`. Never delete it |

The statement dates are those entered in step 4, or otherwise the first and last row date for that account. Leave payments from the last 3 days of the period alone, since they may appear in the next statement.

### Importing the same file twice

`rowKey` is account, date, direction, paise, simplified description, and a counter for identical rows. A row whose key already exists is skipped, so importing again adds nothing.

### Balance check

```
Bank or wallet: expected closing = opening + money in − money out
Card (amount owed): expected closing = opening + money out − money in
difference = closing − expected closing
```

Use all rows for that account in the entered dates, including rows skipped as already imported.

- Difference 0: "HDFC 1234 matches its statement."
- Otherwise: "HDFC 1234 is off by ₹205. A row may be missing or repeated."

A difference is a warning and does not block the import.

### Transfers and card bills

After import, find a Money out and a Money in of the same amount, in **different accounts of the owner**, within 5 days. If exactly one pair fits, move both to **Own transfer or card bill**. If several fit, ask.

---

## 7. Categories, bills, festivals and questions

### Categories

| Kind | Categories |
|---|---|
| Controllable | Food delivery, Eating out, Groceries, Transport, Shopping, Entertainment, Health, Education, Travel, Festivals and gifts, Family and friends, Cash withdrawal, Fees and interest, Other, Uncategorised |
| Fixed | Fixed bill (used by payments linked to a bill) |
| Not spending | Savings and investments, Own transfer or card bill |
| Money in | Salary, Extra income, Refund, Paid back, Uncategorised income |

The list is fixed in version 1. The Shallows shows the 6 largest controllable categories, and the rest are grouped as "Everything else".

### Choosing a category

First match wins:

1. The owner's rule for this payee
2. Linked to a bill
3. Own transfer or card bill
4. ATM: Cash withdrawal
5. Keyword in the payee name, from the table below
6. Uncategorised

| Category | Starting keywords |
|---|---|
| Groceries | blinkit, zepto, instamart, bigbasket, dmart, kirana, supermarket, milk, nandini, vegetable |
| Food delivery | swiggy, zomato |
| Eating out | restaurant, cafe, coffee, tea, bakery, biryani, pizza, juice, darshini |
| Transport | uber, ola, rapido, namma yatri, metro, bmtc, petrol, fuel, filling station, fastag, parking |
| Shopping | amazon, flipkart, myntra, ajio, nykaa, croma, decathlon |
| Health | pharmacy, apollo, hospital, clinic, diagnostic, 1mg |
| Entertainment | netflix, hotstar, spotify, bookmyshow, pvr, inox |
| Travel | irctc, makemytrip, goibibo, redbus, indigo, oyo |
| Education | school, college, udemy, coursera, tuition |
| Savings and investments | zerodha, groww, mutual fund, sip, nps, ppf |

Match whole words and check in the order shown, so "Swiggy Instamart" is Groceries. For money in, "refund", "reversal" or "cashback" means Refund, and an amount within 10% of planned income means Salary.

When the owner changes a category, "Always for this payee" is on by default. It saves a rule and updates that payee's earlier payments, except ones changed individually.

### Bills

A payment is linked to a bill when the payee matches, the amount is within 25% of expected, and the date is within 10 days of the due date. If the payee is unknown but the other two fit, ask.

- **Usual amount:** median of the last 3 payments. With fewer than 2 payments, use the expected amount.
- **Higher than usual:** more than 10% **and** more than ₹100 above usual.
- **Late:** unpaid after the due date. Shown as "3 days late".

### Festivals

Loaded for 2027. The owner turns on the ones that matter, sets targets, corrects dates and adds family events.

| Festival | Date | Note |
|---|---|---|
| Makara Sankranti | 2027-01-15 | Some calendars show 14 January |
| Maha Shivaratri | 2027-03-06 | |
| Holi | 2027-03-22 | Some lists show 23 March |
| Ugadi | 2027-04-07 | |
| Varamahalakshmi Vrata | 2027-08-13 | |
| Gowri Habba | 2027-09-03 | |
| Ganesh Chaturthi | 2027-09-04 | |
| Dussehra | 2027-10-09 | One Karnataka list shows 10 October |
| Deepavali | 2027-10-29 | Karnataka's holiday list shows 30 October |

The app has no source for festival dates, so each 1 December it asks the owner to enter next year's dates.

A payment is linked to a festival only when the owner chooses it. From 15 days before until 3 days after a festival, the payment screen offers "For Ugadi?" on Shopping, Groceries and Festivals and gifts.

### Questions

A question opens only when the answer would change a number or a category.

| Order | Type | Opens when | Question | Answers |
|---|---|---|---|---|
| 1 | Two or one | Same amount and payee within 10 minutes, no references | "₹499 twice in 4 minutes. Two payments or one?" | Two, One |
| 2 | Money in | Money in is uncategorised and at least ₹100 | "₹1,200 from Ravi. What is it?" | Paid back, Extra income, Refund, Own transfer |
| 3 | Large | At least 3 times the category median, at least ₹1,000, and at least 5 earlier payments in that category | "₹8,499 at Croma. Will it repeat?" | One time, It repeats |
| 4 | Unknown payee | Money out is uncategorised and at least ₹200 | "₹4,200 to Ramesh Kumar. What was it for?" With a place: "Your phone was near Office. You mostly pay for eating out there." | 3 suggested categories, most common at that place first, then Something else |

**Rules**

- Show at most 3 boats, ordered by the table, then by largest amount.
- Each question takes one tap. "Something else" opens the full category list.
- "One time" sets `oneTime`. "One" merges the two payments.
- After 7 days without an answer, the boat becomes `ASIDE`. It leaves the lake and stays in the numbers view.
- The same payment never asks more than one question at a time.

---

## 8. Look

### The scene

A stone-stepped lake in the hour before sunrise. The sky is warm near the horizon, the air is still, and the water is dark enough for lamps to matter. It should feel like a well-made miniature: real light, real weight, few objects. Matte stone, glossy water, paper with visible folds. Neither photorealistic nor cartoonish.

### Colour

| Token | Hex | Used for |
|---|---|---|
| `plaster` | `#F4EFE4` | Text underwater, sheets, kolam ground |
| `sand` | `#D9B9A0` | Sky near the horizon |
| `teal` | `#1E5A6B` | Water near the surface |
| `shallow` | `#174857` | Shallows |
| `deep` | `#0E2C38` | Deep |
| `silt` | `#1B1A1C` | Lake bed |
| `ink` | `#10242B` | Text on light grounds, buttons on plaster |
| `mist` | `#A9C2C6` | Secondary text underwater |
| `marigold` | `#F2A93B` | Festival money only |
| `laterite` | `#B4472E` | Stone, and warnings on plaster |
| `coral` | `#F08A6B` | Warnings underwater |

Allowed text pairs, with measured contrast:

| Text on ground | Contrast | Use |
|---|---:|---|
| ink on sand | 8.7 | Any |
| ink on plaster | 14.0 | Any |
| plaster on teal | 6.7 | Any |
| plaster on shallow | 8.7 | Any |
| plaster on deep | 12.8 | Any |
| plaster on silt | 15.1 | Any |
| mist on shallow | 5.3 | Any |
| mist on deep | 7.8 | Any |
| coral on deep | 6.0 | Any |
| laterite on plaster | 4.7 | Any |
| mist on teal | 4.1 | 24 sp and larger only |
| coral on shallow | 4.1 | 24 sp and larger only |

Do not use other pairs for text. The sky behind the main number stays plain `sand` in every light condition. The app has one palette and does not follow the phone's dark mode.

### Light

One low light from the left. It shifts with the time of day by changing only its colour and strength:

| Time | Light colour | Strength |
|---|---|---:|
| 05:00–08:00 | `#FFD2A6` | 1.0 |
| 08:00–17:00 | `#FFF1DC` | 1.1 |
| 17:00–20:00 | `#FFB98A` | 0.9 |
| 20:00–05:00 | `#B9CBE0` | 0.6 |

Blend over 30 minutes at each change.

### Type

**Anek Latin**, variable font, bundled with the app under its open licence. Before use, confirm it has `₹` and equal-width figures. If not, use **Roboto Flex** with the same settings.

| Style | Size | Weight | Width |
|---|---:|---:|---|
| Main number | 68 sp | 700 | 80 to 120, see below |
| Layer number | 40 sp | 650 | 100 |
| Object number | 20 sp | 600 | 100 |
| Body | 16 sp | 400 | 100 |
| Label | 14 sp | 500 | 100 |

**The breathing number:** width = `80 + 40 × water level`. At 39% it is 96. If the number does not fit, reduce its size in 4 sp steps and never cut it off.

### Number format

- Indian grouping: ₹1,20,000
- Whole rupees, except payment details, which show paise when they are not zero
- No short forms such as "16.7K"
- A minus sign is never the only sign of a shortfall. Use words: "₹2,294 short"

### Never use

Purple or blue-to-pink gradients. Frosted glass, glowing borders, floating blobs. Rows of rounded cards with an icon and number. Pie or ring charts. Mascots, coins, piggy banks, wallets. Confetti, fireworks, emoji. A sparkle icon or "AI insight" label. Motivational lines.

### Always

One strong picture per layer. Labels beside their object, never in a legend. Empty space left empty.

---

## 9. The 3D scene

One continuous scene. Layers are camera positions, not separate screens. 1 unit is about 1 metre. All values here are start values.

### Camera

| Layer | Position (x, y, z) | Looks at | Field of view |
|---|---|---|---:|
| Surface | 0, 1.6, 6.0 | 0, 0.2, 0 | 40° |
| Shallows | 0, −2.4, 5.5 | 0, −2.8, 0 | 42° |
| Deep | 0, −6.0, 6.0 | 0, −7.0, 0 | 40° |
| Lake bed | 3.5, −10.0, 4.0 | 0, −10.4, 0 | 38° |

### Objects

| Object | Stands for | Shape and material |
|---|---|---|
| Water | Room left | Clear, glossy volume with a visible front edge |
| Stone steps | Scale | 4 worn granite steps on the right, 0.3 high, one for each 25% |
| Pace mark | Steady pace | Thin painted plaster line on the steps |
| Floats | Controllable categories | Smooth unglazed clay, held by a thin cord |
| Boulders | Bills | Rough laterite blocks with a flat front face |
| Lamps | Festivals | Small clay lamp on a leaf, live flame |
| Boats | Questions | Folded paper with visible creases |
| Silt bands | Past months | Layered sediment in the cut bank |

### Sizes and positions

- **Water height:** `y = −1.2 + 1.2 × level`. The steps run from −1.2 to 0.
- **Tank floor:** a stone floor at −1.3. It fades out between 20% and 35% of the first dive, so the camera can pass.
- **Float radius:** `max(0.16, 0.45 × cube root of (amount ÷ largest amount in the layer))`. Larger ones hang lower.
- **Boulder width:** `max(0.20, 0.70 × cube root of (amount ÷ largest amount))`.
- **Flame height:** `0.05 + 0.20 × set aside ÷ target`, up to 0.25.
- **Silt band thickness:** `0.08 + 0.32 × month spending ÷ highest month shown`. Show up to 12 months.
- **Lamp distance:** z = −8 at 60 days or more, moving evenly to z = 1.5 at 15 days. Show at most 3 lamps, nearest dates first.

Cube roots keep **volume** in proportion to money, so nothing looks unfairly large. Amounts are text placed beside each object, and that text is the true value.

### Sample layout

Float radii for the sample month: Groceries 0.45, Food delivery 0.44, Shopping 0.41, Transport 0.37, Eating out 0.33.

### Placement

Place floats and boulders in fixed slots, chosen by the item's ID, so they never jump between days. If two labels would overlap, move the lower one down until there is 8 dp between them.

### Tilt

Tilting the phone moves the water surface up to 6° and shifts the near, middle and far planes by up to 12, 6 and 2 dp. Text never moves. Smooth the sensor over 120 ms.

---

## 10. Screens

> Replaced on 1 January 2027 by [screens.md](screens.md), which lists all 54 screens in order. What follows describes the first design, the 3D lake. Its numbers and states still apply.

### First-time setup

One question per screen, each with **Back**. Only notification access and income are required to continue. All others can be skipped and added later.

1. "Your money stays on this phone. Only a location goes online, for the map and place names, and only if you allow it."
2. Turn on notification access. If Android blocks it, show how to use App info, then "Allow restricted settings".
3. Remove battery limits, with steps for the phone's brand.
4. Turn on bank email alerts and Gmail notifications.
5. Monthly income
6. Savings target
7. Fixed bills: name, amount, due day, how often
8. Festivals and targets
9. "Save where you pay?" Explain it, then the two permission steps. "Not now" is as easy to tap as "Continue".
10. Test: "Pay ₹10 to someone. We will show what arrives." It has a live list and "Do this later".

If set up mid-month, ask "Spent so far this month, about how much?" Store the answer as one `MANUAL` payment dated the 1st, marked `oneTime`. Remove it automatically if an imported sheet covers that period.

### Surface

```
        ₹16,700
        left for 13 days

        ₹1,284 a day · ₹1,332 behind pace


  ~~~~~~~~~~~~~~~~~~~~~~~~~~~~  ┐ 39%
       lamp           boat     ┘
   Ugadi, 7 Apr
   ₹4,000 of ₹12,000

   Surface  Shallows  Deep  Bed      Numbers
```

| Touch | Result |
|---|---|
| Main number | Opens the calculation, line by line |
| Lamp | Festival plan |
| Boat | Its question |
| Press and hold the water | Today's payments |
| Bottom row | Goes to a layer or the numbers view |

Settings opens from a small button at the top right.

**States**

| State | What shows |
|---|---|
| Normal | As above |
| Level below 15% | Wet stone darkens and more steps show |
| Room below 0 | Water gone, floor visible. "₹2,100 over" in `laterite` on the sky. Below it: "Food delivery is the easiest to reduce." |
| No payments yet | Full water. "₹43,000 for 31 days. Payments will appear here." |
| Tracking off | Plain line above the bottom row: "Tracking is off. Turn it on." |
| No income set | "Add your monthly income to see your room." with a button |

### Calculation sheet

| Line | Sample |
|---|---:|
| Income | ₹1,20,000 |
| Savings | − ₹25,000 |
| Festivals | − ₹4,000 |
| Fixed, paid | − ₹41,500 |
| Fixed, still due | − ₹6,500 |
| **Money you control** | **₹43,000** |
| Spent so far | − ₹26,300 |
| **Room left** | **₹16,700** |

Every line opens the items behind it.

### Shallows

Heading: "₹26,300 spent of ₹43,000". Each float shows its name and amount.

| Category | Sample |
|---|---:|
| Groceries | ₹7,250 |
| Food delivery | ₹6,840 |
| Shopping | ₹5,400 |
| Transport | ₹3,910 |
| Eating out | ₹2,900 |

**Pull to plan**

1. Hold a float for 200 ms, then pull down.
2. Expected spending for the rest of the month = category spending before today, without one-time payments, ÷ `doneDays` × `daysLeft`.
3. Pulling 0 to 160 dp sets a cut of 0% to 100%, in steps of 5%.
4. Show live: "Food delivery: ₹4,940 → ₹2,470. Month ends with ₹176 left, estimate."
5. A lighter band of water rises above the real level by `saving ÷ pool`. The real level does not move, because nothing has been saved yet.
6. Release to keep it. Flick up to cancel.

A kept plan leaves a plaster ring on the cord. Its label shows "₹310 of ₹2,470 used", counted from the day the plan was made. Plans end with the month. Pulling is off while the forecast is hidden, with the text "Available after 7 days."

**Opening a float:** payees by amount, then that payee's payments.

### Deep

Heading: "₹41,500 paid, ₹6,500 to go".

| Bill | Amount | State |
|---|---:|---|
| Rent | ₹28,000 | Paid |
| EMI | ₹9,500 | Paid |
| Insurance | ₹3,500 | Due |
| Maintenance | ₹3,000 | Paid |
| Electricity | ₹2,300 | Due |
| Broadband | ₹1,000 | Paid |
| Mobile | ₹700 | Due |

Paid boulders rest dark on the ledge. Unpaid ones hang by a rope, with the due date on a tag. A bill higher than usual has a chalk outline at its usual size and the words "₹400 more than usual". Tapping a boulder shows its history, **Edit** and **Mark as paid**.

### Lake bed

Bands of silt, newest on top. Drag to move through months. Each band shows its month and total. Up to 3 patterns lie on the bed (section 13). With fewer than 2 complete months: "Patterns appear after two months."

### Payment details

Amount with paise, payee, category, account, channel, date and time, note, one-time switch, festival, original alerts, **Delete**. Deleting asks first and offers Undo for 10 seconds.

### Numbers view

Pinch in on any layer, or tap **Numbers**. The scene folds flat into a plain sheet of `ink` on `plaster`, with no 3D.

| Tab | Columns |
|---|---|
| Room | The calculation sheet |
| Spending | Category, spent, usual, forecast |
| Bills | Bill, amount, due, state |
| Months | Month, spent, saved, left over |
| Payments | Full list with search and filters by month, category, account and status |
| Review | Alerts waiting, ignored or merged, with the reason |

- **Usual** is the median of the last 6 complete months. It shows "–" with fewer than 2.
- Every total opens the payments behind it.
- Estimates are marked "estimate". `TO_CHECK` payments are marked "to check".
- If the owner leaves the app from the numbers view, it opens there next time.
- **Add payment** and **Import sheet** are here and in Settings.

---

## 11. Motion

### Principles

1. **Motion has a cause:** money moved, a date came closer, or a finger moved. The only idle motion is slow water.
2. **The number comes first.** The exact figure is readable before or as the animation starts.
3. **Weight tells the amount.** Larger payments fall slower and ripple wider.
4. **Always interruptible.** Any touch takes over at once. A tap finishes it.
5. **Daily things are short, rare things are rich.**

### Motion values

| Token | Setting |
|---|---|
| `water` | Spring, damping 0.75, stiffness 80 |
| `clay` | Spring, damping 0.70, stiffness 250 |
| `paper` | Spring, damping 0.80, stiffness 400 |
| `stone` | Spring, damping 1.0, stiffness 300 |
| `camera` | 900 ms, curve (0.65, 0, 0.35, 1) |
| `text` | 160 ms fade with an 8 dp rise |
| `count` | 600 ms, slowing at the end, whole rupees only |

### Opening the app

| Time | What happens |
|---|---|
| 0 ms | Sky and the exact number are visible |
| 0–300 ms | Mist thins, far bank appears |
| 200–900 ms | Water moves from the last seen level to today's |
| 500–900 ms | Lamps and boats drift into place |
| 900–1100 ms | Second line of numbers fades in |

If opened again within the same day, skip the mist and finish in 400 ms.

### A payment arrives

Sample: ₹260 to a cab.

| Time | What happens |
|---|---|
| 0 ms | "₹260 · Cab" appears above the water |
| 0 to `fall` | The text shrinks into a drop and falls |
| `fall` | It touches the water with a light vibration. One ripple starts |
| `fall` to +750 ms | The ripple spreads and fades |
| `fall` +50 to +650 ms | The water drops and the number counts to the new room |
| +650 to +1050 ms | The drop sinks and disappears |

```
fall (ms)          = 250 + 40 × log10(rupees), at most 450
ripple radius      = 0.4 + 1.2 × log10(rupees) ÷ 5, at most 1.6
```

| Amount | Fall | Ripple |
|---:|---:|---:|
| ₹50 | 318 ms | 0.81 |
| ₹260 | 347 ms | 0.98 |
| ₹1,000 | 370 ms | 1.12 |
| ₹8,499 | 407 ms | 1.34 |

If payments arrived while the app was closed, up to 5 drops fall 90 ms apart, then one line reads "5 payments, ₹1,840". With more than 5, the last drop stands for the rest and the line gives the full count.

### Diving

The dive follows the finger. Full travel is 45% of the screen height. On release, finish if past 40% or moving faster than 800 dp per second. Otherwise go back.

**Surface to Shallows**

| Progress | What happens |
|---|---|
| 0–25% | Camera tips down, horizon slides up |
| 20–35% | Tank floor fades out |
| 25–40% | The water line crosses the screen as a bright band that bends the scene behind it |
| 40–75% | Light turns teal, floats rise into view, nearest first, 60 ms apart |
| 75–100% | Camera settles, cords go tight, labels fade in |

The main number shrinks from 68 to 24 sp and moves to the top edge, reading "₹16,700 left". It stays there on every lower layer.

**Shallows to Deep:** cords stretch up out of view, light narrows to one shaft, boulders appear out of the dark from far to near. A low, soft vibration marks arrival.

**Deep to Lake bed:** the camera turns from the front view to the side, the ledge passes, and silt bands slide in from the right, 40 ms apart. The turn marks the change from *this month* to *all months*.

**Returning:** pull down for one layer up. Tap the number at the top to rise to the Surface in 700 ms, with water running off the view.

### Interactions

| Action | What happens | Time | Vibration |
|---|---|---:|---|
| Pull a float | Cord strains, lighter water rises, rupees update | Live | Tick at each 5% |
| Keep the plan | Float locks, plaster ring draws itself | 350 ms | One firm click |
| Cancel | Float bobs twice and stops | 500 ms | None |
| Open a float | It turns, splits along a seam, payees fan out | 550 ms | Light |
| Payee to payments | The piece flattens into a sheet | 400 ms | None |
| Bill paid | Rope releases, boulder falls, dust rises | 900 ms | One deep thud |
| Open a boat | Paper unfolds crease by crease into the question | 600 ms | Two light ticks |
| Answer | Paper refolds, sails to its category, sinks | 900 ms | Light |
| Festival money added | Oil fills the lamp, flame rises | 800 ms | Soft swell |
| Refund | A drop rises out of the water, level climbs | 1,100 ms | Light |
| Open the calculation | Lines unfold downwards | 60 ms each | None |
| Numbers view | Scene tips back and folds flat like paper | 450 ms | Light |
| Import finished | New payments fall as light rain, at most 12 drops. "17 added, ₹6,460." | 1,500 ms | Light |

### Lamps over time

| When | What shows |
|---|---|
| More than 60 days | Small light near the far bank |
| 60 to 15 days | Moves closer each day, with name and date |
| Last 15 days | In front, with set aside, target and gap |
| On the day | At the steps, warming the scene |
| Up to 7 days after | Flame out. "Ugadi: spent ₹11,200 of ₹12,000" |

A lamp below its target reads: "₹8,000 to go. ₹4,000 a month gets you there."

### Month end: the kolam

It plays once, on the first opening of the new month, for 12 seconds. A **Skip** button is visible from the start.

| Time | What happens |
|---|---|
| 0–1.5 s | Water goes still and turns to polished plaster |
| 1.5–3 s | One `ink` dot appears for each day |
| 3–9 s | One `laterite` line starts at day 1 and loops around every dot |
| Along the way | Festival days bloom with `marigold` petals |
| 9–10 s | The line returns to its start and closes |
| 10–12 s | "Spent ₹41,870. Saved ₹25,000. Left over ₹1,130." The kolam joins the year's others |

**Drawing it, so the same month always gives the same picture**

1. Place dots in 7 columns, left to right, with 48 units between them. Every second row is shifted by 24.
2. Visit the days in order, going left to right on odd rows and right to left on even rows.
3. Around each dot, draw a circle of radius `8 + 12 × min(1, day spending ÷ highest day)`. Alternate clockwise and anticlockwise.
4. Join neighbouring circles with smooth curves that meet each circle at a tangent.
5. After the last day, run the line around the outside, 40 units from the outer dots, back to day 1.

Tapping a dot shows its date and exact spending. Kolams stay available under **Months** and can be saved as an image without amounts.

### Sound

Off by default. If on: water, stone and paper only.

### Reduced motion

On when Android's "remove animations" is set, or by the app's own switch:

- Layers cross-fade in 150 ms with no camera movement
- Tilt, mist, ripples, drops and idle water stop
- Numbers change at once
- The kolam appears finished

---

## 12. Navigation and gestures

| Gesture | Where | Result |
|---|---|---|
| Swipe up | Empty area | One layer down |
| Swipe down | Empty area | One layer up |
| Hold 200 ms, then pull down | On a float | Plan a cut |
| Tap | Object or number | Opens it |
| Pinch in | Any layer | Numbers view |
| Pinch out | Numbers view | Back to the same layer |
| Sideways drag | Lake bed | Move through months |

- A drag that starts on a float before 200 ms counts as a swipe.
- Two fingers cancel any one-finger action.
- **Android Back:** closes an open sheet, then goes up one layer, then leaves the app from the Surface.
- **Everything has a tap version.** The bottom row changes layers, and a float's sheet has a slider for planning a cut.

---

## 13. Analysis and wording

All analysis is fixed rules on the phone. No AI model is used.

### Patterns on the Lake bed

Needs at least 2 complete months. Show the 3 with the largest rupee effect.

| Pattern | Rule | Text |
|---|---|---|
| Weekday | One weekday holds at least 30% of a category's month, with at least 4 payments | "Food delivery is highest on Fridays: ₹1,920 this month." |
| Subscription | Same payee, amount within 5%, at least 3 payments 25 to 35 days apart | "2 subscriptions renewed: ₹698." |
| Change | Category at least 25% and ₹500 above usual | "Transport is ₹1,100 above your usual." |
| Fees | Any late fee or interest | "Fees and interest cost ₹590." |
| Small spends | At least 15 payments below ₹100 | "38 small payments came to ₹1,740." |

### Three things to change

Shown at month end in the numbers view, with the 3 largest savings:

| Source | Saving |
|---|---|
| Category above usual | Spent − usual |
| Subscription | Its monthly amount |
| Fees and interest | Full amount |

A payment counts in only one suggestion. If fewer than 3 apply, show fewer.

### Monthly summary

Total spent, by category, by payee, by account, fixed against controllable, compared with the previous month, bills and festivals coming next month.

### Voice

Plain, short, never judging.

| Instead of | Say |
|---|---|
| "You overspent on food!" | "Food delivery is ₹1,800 above your usual." |
| "Great job saving!" | "₹3,200 less than last month." |
| "Transaction uncategorised" | "₹650 to sort" |
| "Oops! Something went wrong" | "That file could not be read. Your data has not changed." |

### Notifications the app sends

Off by default, and each can be turned on separately: bill due tomorrow, festival 15 days away, month-end sheet reminder on the 2nd. They show no amounts on the lock screen.

---

## 14. Settings, privacy and backup

**Settings:** income, savings, bills, festivals, accounts, alert sources, save where I pay, delete all saved places, sound, vibration, reduced motion, notifications, app lock, backup, restore, export, delete all data.

**Privacy**

- Only a position or the map area on screen may leave the phone, and only to find a place name, load the map, or when the owner taps "Open in Maps". An automated test checks that the lookup receives nothing else.
- Android cloud backup is off (`allowBackup="false"`).
- Screen content is hidden in the app switcher. This can be turned off.
- App lock with fingerprint, face or phone PIN is optional and off by default.
- Places are off until turned on. Exact positions are deleted after 120 days and only the place name stays. Positions are never written to system logs.
- "Forget this place" and "Delete all saved places" also delete the exact positions behind them.
- OTP messages are never saved. No amount, payee or alert text is written to system logs.
- Account names must not contain more than 6 digits in a row. The app refuses them, to keep full card and account numbers out.

**Backup**

- One JSON file, saved where the owner chooses. It holds every table and a format version, but never a position, because the file is not locked. Places are saved by name only. After a restore, a named place gets its position again when the owner next confirms it.
- Before saving, warn: "This file is not locked. Keep it somewhere private."
- Restore checks the whole file first, then replaces everything in one step. If anything is wrong, current data stays unchanged.
- Remind the owner if 30 days pass without a backup.

**Export:** all payments as `.xlsx`, in the same five columns as the import plus Category and Note. Places are left out unless the owner ticks "Include place names".

**Delete all data:** the owner must type DELETE.

---

## 15. Architecture

| Part | Choice |
|---|---|
| Language and screens | Kotlin, Jetpack Compose |
| 3D | Google Filament, one scene in one view |
| Data | Room on SQLite |
| Background work | Coroutines, plus WorkManager for reminders and cleanup |
| Connecting parts | Constructor injection by hand. No framework |
| Versions | Latest stable at the start, then pinned |

### Modules

| Module | Holds | May use |
|---|---|---|
| `money` | Section 4 rules, patterns, suggestions. No Android | Nothing |
| `capture` | Alert reading and duplicate rules. No Android | `money` |
| `importer` | Sheet reading, matching, balance check. No Android | `money` |
| `data` | Room, backup, repositories | `money` |
| `scene` | Filament scene, camera, objects | Nothing |
| `app` | Screens, listener, navigation, setup | All |

XML reading in `importer` goes through a small interface, so it can be tested without a phone.

### Data flow

```
Notification → capture → data → money → MonthState → screens and scene
Excel sheet  → importer → data ↗
```

`MonthState` is one unchangeable object with every number and object the screens need. The scene and the numbers view both read it, so they cannot disagree.

### Text and 3D

Compose draws all text on top of the scene. The scene reports each object's screen position every frame, and labels follow. Text is never drawn inside the 3D.

### Performance

| Target | Value |
|---|---|
| Exact number visible after a cold start | Under 1 second |
| Frame rate while moving | 60 per second on a mid-range phone |
| Idle | Water at 30 frames per second for 10 seconds, then drawing stops until touch, tilt or new data |
| Triangles in view | At most 60,000 |
| Installed size | At most 60 MB |

Show the number and sky with Compose first, and load the 3D scene behind them. With battery saver on, use flat water and no tilt. If the 3D scene fails to start, open the numbers view and say: "3D is not available on this phone."

### Accessibility

- Every object has a spoken label: "Food delivery, 6,840 rupees spent. Double tap to open."
- Screen readers move in this order: number, daily figure, objects by amount, bottom row.
- Touch areas are at least 48 dp.
- Meaning never depends on colour alone.
- Layouts work at 200% text size. Above 130%, object labels become a list below the scene.

### Mistakes and failures

- Never lose a payment silently. An alert that cannot be read goes to Review.
- If saving fails, keep what was typed and say so.
- Every database upgrade has a tested migration. Never clear data to upgrade.

---

## 16. Tests with expected results

### Sample month

Date: 19 January 2027. No payments today. Expected values:

| Number | Expected |
|---|---:|
| pool | ₹43,000 |
| spent | ₹26,300 |
| room | ₹16,700 |
| Water level | 38.84% |
| Pace level | 41.94% |
| Room per day | ₹1,284 |
| Pace gap | ₹1,332 behind |
| Forecast | ₹2,294 short |
| Food delivery, expected for the rest | ₹4,940 |
| Forecast with food delivery cut by 50% | ₹176 left |

**After a ₹260 cab payment today:** room is ₹16,440 and the level is 38.23%. Room per day, pace gap and forecast stay the same.

**Ugadi, 7 April, target ₹12,000, planned from January:** ₹4,000 in each of January, February and March.

### Alerts

| Text | Expected |
|---|---|
| `Sent Rs.650.00 From HDFC Bank A/C *1234 To RAMESH KUMAR On 30/12/26 Ref 636512345678` | Out ₹650, Ramesh Kumar, UPI, HDFC 1234 |
| `ICICI Bank Acct XX123 debited for Rs 650.00 on 30-Dec-26; RAMESH KUMAR credited. UPI:636512345678.` | Out ₹650, Ramesh Kumar. "credited" must not make it money in |
| `INR 899.00 spent using ICICI Bank Card XX9876 on 30-Dec-26 on AMAZON PAY IN. Avl Limit: INR 1,20,000.00.` | Out ₹899, Amazon Pay In, Card. The limit is not the amount |
| `Dear UPI user A/C X1234 debited by 150.0 on date 30Dec26 trf to RAJESH STORES Refno 636512345678.` | Out ₹150, Rajesh Stores |
| `Ravi K paid you ₹200.00` | In ₹200, Ravi K |
| `482913 is your OTP for Rs 500 at Amazon` | Dropped, not saved |
| `Rs.500 will be debited from A/c XX1234 on 05-01-27 for NETFLIX mandate` | Ignored, upcoming |
| `Your payment of ₹500 to Zomato failed` | Ignored, failed |

These follow common bank formats with made-up values. Add the owner's real alerts, with numbers masked, in build step 2.

### Duplicates

| Case | Expected |
|---|---|
| PhonePe alert, then bank email 2 minutes later with a reference, then SMS with the same reference | 1 payment |
| Same amount from two apps, 40 minutes apart, no references | 2 payments |
| Two ₹20 alerts from PhonePe, 5 minutes apart | 2 payments |
| Same amount, different references | 2 payments |
| The same notification posted again | 1 payment |

### Sheet import

Recorded in the app:

| Date | Payee | Out | Account |
|---|---|---:|---|
| 5 Jan | Ramesh Kirana | 650 | HDFC 1234 |
| 5 Jan | Tea Stall | 20 | None |
| 9 Jan | Amazon Pay In | 899 | ICICI 9876 |
| 12 Jan | Croma | 8,499 | HDFC 1234 |

Rows in the sheet, with HDFC statement dates 1 to 31 January:

| Date | Description | Out | Account | Expected |
|---|---|---:|---|---|
| 5 Jan | Ramesh Kumar | 650 | HDFC 1234 | Matches Ramesh Kirana |
| 5 Jan | Tea Stall | 20 | HDFC 1234 | Matches Tea Stall and sets its account |
| 5 Jan | Tea Stall | 20 | HDFC 1234 | Added as new |
| 11 Jan | Amazon | 899 | ICICI 9876 | Matches Amazon Pay In |
| 20 Jan | Bus Pass | 500 | HDFC 1234 | Added as new |

Croma has no row, so it becomes `TO_CHECK`. Result: 3 matched, 2 added, 1 to check.

**Also test**

- Importing the same file again adds 0.
- A file with one bad row imports nothing.
- Undo returns the data exactly to its earlier state.
- `05/01/2027` is read as 5 January.
- Bank opening ₹10,000, out ₹650, closing ₹9,350: matches.
- Card opening ₹0, out ₹899, closing ₹899: matches.

### Money edge cases

- Months with 28, 29, 30 and 31 days
- First and last day of a month
- `pool` at 0 and below 0
- Refund larger than this month's spending
- Festival spending of ₹13,000 against a ₹12,000 lamp adds ₹1,000 to `spent`
- ATM ₹2,000, then ₹300 groceries from that cash: total stays ₹2,000

---

## 17. Build order and definition of done

| Step | Build | Done when |
|---|---|---|
| 1 | Moving sample: Surface and the dive to Shallows, with sample data | The owner approves the look and feel on their own phone |
| 2 | Alert test: listener, place reading and Review list only | The share of in-person payments with a correct place is measured and shown to the owner. Over one week, compared by hand, at least 90% of digital payments are captured. All misses are listed with a reason |
| 3 | `money`, `data`, numbers view, setup | Every value in section 16 passes |
| 4 | Sheet import and balance check | All import tests pass, and one real month matches its statements |
| 5 | Surface and Shallows with real data | The owner uses it daily for two weeks |
| 6 | Deep, festivals, questions | Each works in the scene and in the numbers view |
| 7 | Lake bed, patterns, kolam | Works with at least 2 complete months of data |
| 8 | Finish: accessibility, battery, backup | All targets in section 15 are met |

**Start each step only after the owner accepts the one before it.**

- If step 1 is not approved, change sections 8 to 11 before going on.
- If step 2 captures less than 90%, the monthly sheet becomes the main record. Show "last checked against statements on 31 Jan" under the main number.

**Every step is done only when** its tests pass, it works with reduced motion and a screen reader, no text overlaps at 100% and 200% size, and nothing except a position or map area leaves the phone.

---

## Sources

- Small-payment SMS changes: [Gizbot](https://www.gizbot.com/news/hdfc-icici-canara-bank-stop-sms-alerts-upi-payments-rs-500-january-2027-130341.html), [Business Today](https://www.businesstoday.in/india/story/making-small-upi-payments-your-bank-may-stop-sms-alerts-from-january-heres-why-574883-2026-12-22)
- Festival dates: [Drik Panchang Kannada calendar](https://www.drikpanchang.com/kannada/calendar/kannada-calendar.html?lang=en&year=2027), [HinduPad](https://hindupad.com/hindu-festivals-2027/), [AstroSage](https://www.astrosage.com/2027/hindu-holidays-2027.asp), [Karnataka 2027 holidays](https://www.thecurrentindia.com/govt/karnataka-government-holidays-2027/)
