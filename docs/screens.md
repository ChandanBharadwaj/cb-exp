# Every screen, in order

The working version is `docs/prototype`. Open it and choose "All screens, in order", or add the link name to the address, such as `#upload`.

This list replaces the screens in section 10 of [spec.md](spec.md). The rules for money, matching, bills and wording in the spec still apply.

## First time

| # | Screen | Link name | Opened from |
|---|---|---|---|
| 1 | Welcome | `welcome` | Start |
| 2 | Read payment alerts | `alerts-access` | The step before |
| 3 | Keep Kere running | `keep-running` | The step before |
| 4 | Turn on bank emails | `bank-emails` | The step before |
| 5 | Income | `set-income` | The step before |
| 6 | Savings | `set-savings` | The step before |
| 7 | Bills | `set-bills` | The step before |
| 8 | Festivals | `set-festivals` | The step before |
| 9 | Spent so far | `spent-so-far` | The step before |
| 10 | Save where you pay | `set-places` | The step before |
| 11 | Try it once | `test-payment` | The step before |

## Every day

| # | Screen | Link name | Opened from |
|---|---|---|---|
| 12 | Home | `home` | Tab |
| 13 | How the number is made | `working` | Tap the big number |
| 14 | Questions | `questions` | Link on Home |
| 15 | Spending | `spending` | Tab |
| 16 | One category, plan a cut | `category` | Tap a category |
| 17 | Spending by place | `places` | Spending, By place |
| 18 | One place | `place` | Tap a place |
| 19 | Map | `map` | See on map |
| 20 | Bills | `bills` | Tab |
| 21 | One bill | `bill` | Tap a bill |
| 22 | Edit a bill | `edit-bill` | One bill, or Add a bill |
| 23 | One festival | `festival` | Bills, All festivals |
| 24 | Payments | `payments` | Tab |
| 25 | One payment | `payment` | Tap a payment |
| 26 | Add cash | `add` | Red Add button |

## Each month

| # | Screen | Link name | Opened from |
|---|---|---|---|
| 27 | Upload your sheet | `upload` | Payments, Settings, or Month end |
| 28 | Choose the file | `pick-file` | Choose a file |
| 29 | File with mistakes | `upload-mistakes` | After a file with errors |
| 30 | New account | `upload-accounts` | Only when an account is new |
| 31 | Check balances | `upload-balances` | After accounts. Can be skipped |
| 32 | Before it is added | `upload-preview` | After balances |
| 33 | Sheet added | `upload-done` | After confirming |
| 34 | Month end | `month-end` | Home, in the new month |
| 35 | Earlier months | `months` | End of Spending |

## Settings

| # | Screen | Link name | Opened from |
|---|---|---|---|
| 36 | Settings | `app-settings` | Button at the top right |
| 37 | Income and savings | `income` | Settings |
| 38 | Festivals | `festivals` | Settings |
| 39 | Accounts | `accounts` | Settings |
| 40 | One account | `account` | Accounts |
| 41 | Apps that send alerts | `alert-apps` | Settings |
| 42 | Alerts to check | `alerts-check` | Settings |
| 43 | Places | `place-settings` | Settings |
| 44 | Reminders | `reminders` | Settings |
| 45 | Privacy and lock | `privacy` | Settings |
| 46 | Sound and movement | `sound` | Settings |
| 47 | Backup | `backup` | Settings |
| 48 | Restore | `restore` | Backup |
| 49 | Export | `export` | Settings |
| 50 | Delete everything | `delete` | Settings |

## When something is off

| # | Screen | Link name | Opened from |
|---|---|---|---|
| 51 | No payments yet | `home-empty` | Home |
| 52 | No income yet | `home-no-income` | Home |
| 53 | Alerts turned off | `home-alerts-off` | Home |
| 54 | Over for the month | `home-over` | Home |

## Changed from the spec

- The month end shows one drop for each day, sized by spending, instead of the kolam drawing.
- The lake, its layers and the separate numbers view are gone. Every screen shows its numbers.
- The map is a screen of its own.

## Specified, but without a sample in the prototype

- The question "Two payments or one?". It looks like the other questions, with two answers.
- The "Paid from withdrawn cash" box on Add cash. It appears only after an ATM withdrawal.
- The full list of 15 categories. The prototype shows 8.
- Asking about several possible transfers after an upload.

## To check on real phones

- The battery steps for each phone brand are from general knowledge.
- The names of Android's own settings can differ by version.

## Added in the app

These were added after the prototype, and are only in the app.

| Screen | Link name | Opened from |
|---|---|---|
| Lock Kere? | `set-lock` | Setup, after "Save where you pay" |
| Kere is ready | `all-set` | Setup, the last step, after "Try it once" |
| Set, change or turn off the password | `password` | "Lock Kere?" in setup, and Privacy and lock |
| Kere is locked | none | Whenever Kere opens while there is a password |
| Forgot the password | none | Kere is locked |

Setup is now 13 steps. The welcome screen also says that Kere starts from today, and offers "I have a backup from before".
