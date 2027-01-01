# Review of the Kere specification

Reviewed 1 January 2027, before and during build step 1. Every worked figure that step 1 uses agrees
with its formula: the sample month, float sizes, falls, ripples and the festival share.

## Conflicts found and what step 1 does

> This table is about the first design, the 3D lake, which [design.md](design.md) has replaced. Only row 7 still applies.
> The decisions after the table still stand.

| # | Section | Problem | Used in step 1 |
|---|---|---|---|
| 1 | 9 | The Surface camera leaves only the top 18% of a phone as sky. The number, two lines and the status bar need about 29% | Camera looks at y = 0.82, not 0.2 |
| 2 | 9 | A lamp at z = 1.5 would hang in the air in front of the cut edge of the tank (z = 0) | Nearest lamp stops at z = −0.7 |
| 3 | 8, 10 | "₹2,100 over" in `laterite` on `sand` has a contrast of 2.9, and is not in the allowed pairs | `ink` on `sand`, with the word "over" in bold |
| 4 | 10 | The plan's lighter water band cannot be seen from the Shallows camera | The words update live there. The band shows at the Surface |
| 5 | 9 | "Larger ones hang lower" and "fixed slots, never jump" disagree once amounts change | Places are given by size once a month, then kept |
| 6 | 10, 11 | The sketch labels a lamp 78 days away, but the lamp table gives names only within 60 days | Always labelled, following the main rule in section 1 |
| 7 | 10 | "Food delivery is the easiest to reduce" has no rule. Groceries is larger in the sample | Largest of Food delivery, Eating out and Shopping |
| 8 | 9 | The floor is to fade during the dive so the camera can pass, but the camera passes in front of it | The rising water line hides the whole tank instead |
| 9 | 10, 12 | No contrast pair exists for words over moving water | Surface labels have a small `teal` ground |

## To decide before step 2 (alerts)

1. **Real payments may be dropped as OTPs.** Step 3 drops any text containing "OTP". Bank debit alerts often end
   with "Never share your OTP". Suggest dropping only if no money-moved word is found outside that warning.
2. **"win", "offer" and "up to" need whole-word matching**, or a shop called Darwin is ignored as an offer.
3. **"paid you" must be tested before "paid"**, because both start at the same place and the rule is "first wins".
4. **Reversals lose money.** "has been reversed" is ignored in section 5, but section 7 says a reversal is a Refund.
   If the original debit was counted, the month stays too low.
5. **No amount means dropped without saving**, but section 15 says an unreadable alert goes to Review.
6. **Android 15 and later may hide the text** of notifications it thinks hold a code. Check this in the one-week test.

7. **Is place reading good enough?** Nothing in Android's guide promises a position for a closed app each time. Decide
   after the one-week test whether places are worth the background permission.

8. **Where the map comes from.** A saved Bengaluru map keeps every view private but covers one area. A map server covers
   everywhere but sees the area viewed. Suggest the saved map, with the server as an option for trips.

## To decide before step 3 (data)

1. **Past bills cannot be kept.** Section 4 says bill changes affect only later months, but `bill` stores one
   amount with no month. It needs a row per bill per month, which also holds "Mark as paid".
2. **Undo import cannot restore matched payments.** Matching sets the account and status, and `import_row` does not
   keep the old values. It needs `previousAccountId` and `previousStatus`. Payments moved to `TO_CHECK` need the same.
3. **A bill paid just after month end** (due the 31st, paid the 2nd) has no stated month. Suggest the due month.
4. **The forecast is too hopeful after a mid-month start.** The "spent so far" payment is one-time, so the daily average
   divides a few days' spending by all days since the 1st. Suggest counting days from install.

