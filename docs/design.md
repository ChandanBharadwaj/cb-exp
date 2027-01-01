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

If the file cannot be read at start, it is copied aside as `kere-unreadable-<time>.json` and never deleted.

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

## Not built yet

- Asking the owner about possible transfers that an upload could not pair with certainty. They are counted and shown.
- The salary question ("Salary was ₹1,18,000. Update this month's income?"). A salary credit is recognised and not counted twice.
- Asking for next year's festival dates each 1 December. Dates can be edited and events added at any time.
- Sound. The app is silent; vibration on changes can be turned off.
