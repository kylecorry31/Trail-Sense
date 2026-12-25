# Tides

Use the Tides tool to keep track of the tides at a specific location. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_tides.txt`](../../../../guides/en-US/guide_tool_tides.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `Tides` → tap the tile.
- Home screen or in-app widgets (see the guide's Widgets section).
- Precondition shortcut only: `$T open tides`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.

- **Create table.** Create a tide per Create a tide. The tide list is behind the tide's name, so run `$T ui tap id=tide_source`, then `$T ui tap id=add_btn`. On the create screen, `id=tide_times` is the entry table; tapping a row's time opens a date picker and then a time picker, each confirmed with `text=/^OK$/`. The screen starts on the Tide model method, which needs only a location (`id=utm`). Pick another method with `id=material_spinner_edittext`. Save with `$T ui tap id=toolbar_action_button`; a missing required field shows an error instead of saving. Saving a new tide opens it; saving an edit returns to the list. `id=toolbar_left_button` closes and `id=toolbar_right_button` opens the guide. The table appears in the list. Driven on 2026-11-21: a saved table gave one `tide_tables` row and one `tide_table_rows` row (the name is an `id=/:id\/name$/` field and may be left empty).
- **View.** Open the table and tap it. `id=tool_header_value` (or `id=tool_header_phrase` when there is no height), `id=tool_header_status` and `id=tool_header_note` describe the selected time. Drag anywhere above the date (`ui dragxy`) to change the time; `id=tool_header_action` goes back. The curve is a custom view, so check its labels in a screenshot or read `id=tide_curve`'s state.
- **Tide table.** `id=tide_table_btn` opens it. Tapping an entry (`id=tide_table_time`) closes it and selects that time.
- **Side effect.** Stored tables. Run `$T db query "select * from tide_tables"`. A row; entered tides in `tide_table_rows`.
- **Proof.** Snap the list and the chart; save the db output.

## Gotchas

- Estimation without a table uses location; set `$T env geo` near a coast.
- `Show closest tide` is on for new installs, including `$T app seed`. Returning users (a stored `pref_version`) keep it off.
- `Updating location` only shows when the cached fix is over 2 minutes old (`LocationSubsystem.isLocationStale`) and the Nearby tide is open, or the closest tide was chosen by `Show closest tide`.
- Where the model has no data (e.g. `env geo 39.7392 -104.9903`, Denver), Nearby shows **No tides** with no date picker, water or chart. The new location is only read once the cached fix is stale.
- A saved table is cleaned up with `$T db exec "delete from tide_table_rows; delete from tide_tables"`.
