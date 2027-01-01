# How the app is built

This replaces sections 8 to 12 and 15 of the [specification](spec.md): the look, the screens, the motion, the
navigation and the architecture. The money rules, the alert rules, the sheet rules and the wording rules in the
specification still stand. The screens are listed in [screens.md](screens.md).

## Look

- White ground, near-black ink, one typeface (Baloo 2, bundled under the SIL Open Font License).
- One number on top of every tab. It rolls to each new value. Tapping it shows how it is worked out.
- Each category has one colour everywhere, always beside its name.
- About a third of the feel is movement: buttons dip and spring back, the dark panel rises, the swell in the
  bottom bar flows between tabs, map pins drop, and the month-end drops land one by one. The rest is plain lists.
- Buttons are Kere's own, drawn as ink and not taken from a kit (`ui/Kit.kt`, `inkBody`). The main one is ink
  poured by hand, its edge a little uneven. Pressed, the edge moves like a liquid, ink blooms from the finger, and
  on a button that moves on, a drop in the "go" blue is squeezed out past its end. The second choice is the same
  outline drawn with a pen. Two other makes, `BLOT` and `SWELL`, are kept in `ButtonLook` for comparison;
  `LocalButtonLook` chooses, and `POUR` is in use. Every other press in the app shows the same bloom of ink.
- The lock screen is there at once and lifts away when it opens. A wrong password shakes the field.
- All movement stops when the phone's animations are off, or when "Less movement" is on in Settings.
- The app has one palette and does not follow the phone's dark mode.

## Layers

| Layer | What it is |
|---|---|
| Tabs | Home, Spending, Bills, Payments. Swipe or tap |
| Panel | The dark sheet that rises over a tab: one payment, one category, one place, add a payment |
| Pages | Full screens above the tabs: setup, upload, month end, settings |
| Map | A screen of its own |

The phone's Back closes the panel, then the page, then the map, then returns to Home.

## Data

Everything the app knows is one value, `Store` (in the `money` module). It is never changed in place: every action
is a function that takes a `Store` and returns a new one. This gives three things:

- **Undo is exact.** Undo puts the earlier value back.
- **Screens cannot disagree.** Every number comes from `Store.monthState(today)`.
- **Rules can be tested without a phone.** The tests in `money`, `capture` and `importer` run on a plain JVM.

### Storage: one file instead of a database

The specification asked for Room on SQLite. The app keeps the whole `Store` in memory and writes it as one JSON
file (`files/kere.json`), first to a new file and then swapped in, so a crash cannot leave half a save.

Why: one person's payments are a few thousand rows a year, so the file stays small; the backup is the same format,
so backup and restore need no second code path; and a value that is replaced whole makes undo exact.

The cost: every save writes the whole file, and there are no queries. If the file ever grows past a few megabytes,
move to SQLite behind `Repo` without touching the screens. The file carries a `formatVersion` for that day.

The file is locked with a key that Android Keystore holds (`data/Seal.kt`); see `docs/security.md`.

If the file cannot be read at start, it is copied aside as `kere-unreadable-<time>.json`. Kere takes the record
back from that copy by itself once it can be opened. Only "Delete everything" removes it.

## Alerts

```
Notification → AlertListener → capture.readAlert → Store.takeAlert → new Store → screens
                                                        ↓
                                                   Places.read → Store.attachSpot
```

- Only alerts from banks and payment apps are kept. A chat message or personal text that is not clearly a payment
  is never stored, and a message with a one-time code is dropped before anything else.
- An alert from a person or an unknown app that does look like a payment waits under "Alerts to check".
- Alerts that were left out are deleted after 120 days, with the text of all others.

## Map

The map draws standard map pictures (tiles) from the address in Settings, Places. The standard address is
OpenStreetMap's. Pictures are kept on the phone for 30 days. A map service that needs a key can be used by putting
the key in that address. The spending list by place never depends on the map or on a connection.

## How it is tested

Nothing in the app ships with sample data. The tests bring their own: `money/src/fixtures` holds a made-up January,
and `app/src/test/.../Rich.kt` adds places, a finished December and a sheet to upload.

- `money`, `capture`, `importer`: plain unit tests of the rules, the alert formats and the sheet reader.
- `app`, `FlowTest`: the real screens, tapped and typed into as the owner would, under Robolectric. Setup from
  nothing, adding cash and undoing it, changing a category, paying a bill, answering a question, an alert arriving
  while the app is open, moving a festival, uploading a sheet and undoing it, backup and restore, deleting everything.
- `app`, `ShotsTest`: draws any screen to `app/build/shots` so it can be looked at:
  `./gradlew :app:testDebugUnitTest --tests kere.app.ShotsTest -Dshots=home,map,month-end -Dstore=rich`.

- `app`, `GateTest` and `LockTest`: the password and the fingerprint. What is kept, what a wrong try costs, and the
  lock used on the real screens: set, change, turn off, forget, a changed fingerprint, and the step in setup.
- `app`, `RepoTest`: the saved file. An old plain file is locked, a failing key loses nothing, delete leaves nothing.
- `./gradlew :app:lintRelease` checks every call against the oldest Android version Kere supports.
- By hand on an emulator (Android 11), release build: setup, a bank alert arriving and being counted, a sheet
  picked through Android's file picker, a backup saved, the data surviving an update. Not tried on a real phone.
  Also there: a password set and asked for, a real fingerprint enrolled and used to unlock, a finger that is not
  enrolled refused, and a second fingerprint added to the phone, after which Kere asked for the password.

The alert formats in `capture` were written from memory of what ICICI, SBI, Axis, PhonePe and Google Pay send.
They need checking against the owner's real alerts. An alert Kere cannot read waits under "Alerts to check" and
can be added by hand, so a wrong format loses nothing.

## Differences from the spec

- Storage is one file, not Room (see "One record, one file").
- "Spent so far this month", given during setup, is dated the 1st so that it does not count against today.
- A statement line such as `UPI/ZEPTO/6365…` is shortened to the payee's name (`Zepto`) when a sheet is uploaded.
- The dates for a statement's opening and closing balance are taken from the rows of the sheet.
- The lock is a password of Kere's own, with a fingerprint or face as a second way in. The spec had the phone's
  own fingerprint, face or PIN. The owner asked for the password; see `docs/security.md`.
- Setup has two more steps: "Lock Kere?" and, last, "Kere is ready", which says what each tab is for.

## Not built yet

- Asking the owner about possible transfers that an upload could not pair with certainty. They are counted and shown.
- The salary question ("Salary was ₹1,18,000. Update this month's income?"). A salary credit is recognised and not counted twice.
- Asking for next year's festival dates each 1 December. Dates can be edited and events added at any time.
- Removing the "Spent before Kere" entry by itself when an uploaded sheet covers those days. It can be deleted by hand.
- Setting a question aside by hand. A question moves to "Set aside" by itself after 7 days.
- Sound. The app is silent; vibration on changes can be turned off.
