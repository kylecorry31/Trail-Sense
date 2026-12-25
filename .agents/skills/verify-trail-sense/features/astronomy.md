# Astronomy

Use the Astronomy tool to see when the sun and moon are up and when astronomical events, such as meteor showers and eclipses, happen at your location. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_astronomy.txt`](../../../../guides/en-US/guide_tool_astronomy.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `Astronomy` → tap the tile.
- Bottom navigation tab `Astronomy` (default tabs).
- Quick action (see the guide's Quick action section).
- Home screen or in-app widgets (see the guide's Widgets section).
- Precondition shortcut only: `$T open astronomy`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.
- `$T env geo 42.3601 -71.0589 20` so sun and moon times are for a known place.

- **Open.** Tap the Astronomy tab. Run `$T ui tap desc=Astronomy`. `id=tool_header_value` shows the time until the next sunrise or sunset (`8h 6m`) and `id=tool_header_status` reads `Until sunset at 4:28 PM`. `id=sun_row` and `id=moon_row` show the rise and set times.
- **Change date.** `$T ui tap id=next_date` (or `prev_date`). `id=date_btn` opens the calendar and reads `Today`, then `Tomorrow`; long-press it for today.
- **Change time.** Drag `id=astronomy_timeline` sideways (`$T ui dragxy`). `id=tool_header_phrase` replaces the countdown and `id=astronomy_now_btn` appears, which goes back to now. Dragging `id=astronomy_sky` turns the view instead of changing the time.
- **Time view.** `$T pref set @pref_astronomy_view_mode time --type string` (or Settings > Astronomy > Show sun/moon by) replaces the sky with `id=astronomy_chart`. The timeline stays below it, and dragging either one changes the time.
- **No atmosphere.** `$T pref set @pref_astronomy_show_atmosphere false --type bool` (or Settings > Astronomy > Show atmosphere) makes the sky one blue with no sun glare. Stars still only show at night.
- **Details.** Tap `id=sun_row`, `id=moon_row`, or an event in `id=astronomy_events` (only on the date of a meteor shower or eclipse). `id=astronomy_sheet_close` or back closes them. `id=button_3d` is the last row, so it may need a scroll.
- **Find an event.** `id=search_btn` picks an event type and moves to the date of its next occurrence.
- **Proof.** Snap the screen before and after changing the date; the sunrise text differs. Alerts: `$T pref list sunset` shows the alert pref after toggling it in the UI.

## Gotchas

- Times use the emulator time zone (`$T adb -- shell getprop persist.sys.timezone`), not the coordinates' zone.
- Alert sections need the notifications permission and the exact-alarm appop (`seed` grants both).
- Handles marked "verify with `$T ui find`" were taken from the guide wording, not from a driven run. Confirm and update them here on first use.
