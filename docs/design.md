# Design

This replaces sections 8 to 12 of the [specification](spec.md): the look, the 3D scene, the screens, the motion and
the navigation. The first build followed them as a 3D lake. The owner rejected it as dull and too much of a concept.
The money rules and the wording rules still stand. The internet is now allowed, only for the map and place names.

## Principles

1. **The answer first.** Home opens on what is left to spend. Nothing has to be decoded.
2. **Colour means something.** Home is painted green when ahead of or on pace, yellow when behind and red when over.
   Each category has one colour everywhere. Words always repeat what a colour says.
3. **Type does the work.** Large figures, plain lists and thin lines, without boxes around everything.
4. **Every change can be undone** for 6 seconds.

## Screens

| Tab | Shows |
|---|---|
| Home | Money left, amount a day, pace, the month as a line, questions, what is coming up, latest payments |
| Spending | Each category against the month. Opening one shows its payments and a slider to plan a cut |
| Bills | Due and paid bills, and festival savings |
| Payments | Every payment by day, with search |
| + | Adds a payment with an amount, a category and an optional name |

## The month line

The solid line is money left at the end of each day. The dashed line is a steady pace. The dots lead to the month-end
estimate. Dragging across it reads any day so far.

## Look

- Typeface: Schibsted Grotesk, bundled under its open licence.
- Light and dark themes follow the phone. Home keeps its colour in both.
- Motion is short, and only answers a touch or a change in money. It is off when the phone turns animations off.
