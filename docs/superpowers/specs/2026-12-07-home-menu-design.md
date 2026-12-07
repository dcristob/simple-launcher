# Home long-press menu redesign

## Why
Long-pressing empty home space opens a plain Material dropdown that starts below and to the right of
the finger, so the hand covers it and it lands in a different place near the bottom (it flips up).
It looks dull and isn't intuitive. Wallpaper is a natural thing to reach from there and is missing.

## Goals
- The menu appears above the finger, where it can be seen, and clearly grows out of the pressed spot.
- It looks like a launcher menu: a row of large icon-over-label buttons, not a text list.
- Three options: **Widgets**, **Wallpaper**, **Settings**.

## Non-goals
- The app-icon long-press menu (`AppMenu.kt`) keeps its current style for now; it may get the same
  treatment later as a separate change.
- No new options beyond Wallpaper (no "add page", no "lock layout" toggle).

## Approaches
- **A. Row of large buttons above the finger** (chosen): quick to scan, nothing under the hand,
  familiar from Pixel's launcher.
- B. Bottom panel: always in the same place, but loses the link to the pressed spot and is heavy for
  three options.
- C. Restyled list moved above the finger: smallest change, but still a list, so it fixes the
  position more than the look.

## Design (as decided)
- A rounded card with one button per option: icon above a short label. Order: Widgets, Wallpaper,
  Settings.
- Horizontally centred on the finger, just above it, with a small pointer to the pressed spot.
- Kept inside the screen: slides inward near the left/right edges; near the top, opens below the
  finger instead (pointer flips up).
- Appears with a short scale-and-fade growing from the pressed point; tap outside or Back dismisses.
- With "Lock home layout" on, Widgets is left out and the card shows Wallpaper and Settings.
- Wallpaper opens the system wallpaper picker (`Intent.ACTION_SET_WALLPAPER`, chooser), which on a
  Pixel is "Wallpaper & style".
- Works in light and dark theme (colours from the Material colour scheme, text colour set explicitly).

## Left to the builder
- Exact sizes, spacing, icons, animation timing and the pointer shape.
- Pressing the same spot again / haptics stay as today.
- Tests: placement maths (centre, edge clamping, flip near the top) as unit tests; the menu's
  options (with and without the layout lock) and their actions as Compose tests.
