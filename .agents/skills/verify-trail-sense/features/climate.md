# Climate

Use the Climate tool to view historic climate data for a location, so you know what conditions to expect. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_climate.txt`](../../../../guides/en-US/guide_tool_climate.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `Climate` → tap the tile.
- Precondition shortcut only: `$T open climate`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.
- `$T env geo 42.3601 -71.0589 20`.

- **Chart.** Open the tool. Run `$T open climate`. One chart (`id=climate_chart`) with the selected date and value above it (`id=chart_selection`), and the climate zone below the card.
- **Switch charts.** Tap `id=temperature_card`, `id=precipitation_card`, `id=wind_card` or `id=clouds_card`. `chart_selection` and `chart_source` change.
- **Change the date on the chart.** Tap the chart, or slide with `$T ui dragxy X1 Y X2 Y` using coordinates inside `id=climate_chart`. The date picker (`id=date_btn`) and all four values change. A vertical drag that starts on the chart scrolls the page and keeps the date.
- **Change location.** Tap `id=toolbar_right_button`, then type into `id=utm` and the elevation field in the sheet. Values change for the new location.
- **Ecology.** Tap an activity row to open its detailed timing.
- **Proof.** Snap before and after changing location or date.

## Gotchas

- Uses bundled historic data; values are coarse by design.
- Handles marked "verify with `$T ui find`" were taken from the guide wording, not from a driven run. Confirm and update them here on first use.
