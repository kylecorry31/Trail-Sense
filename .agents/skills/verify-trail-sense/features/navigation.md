# Navigation

Use the Navigation tool to navigate to a beacon, follow a path, or follow a bearing. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_navigation.txt`](../../../../guides/en-US/guide_tool_navigation.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `Navigation` → tap the tile.
- Bottom navigation tab `Navigation` (default tabs).
- Home screen or in-app widgets (see the guide's Widgets section).
- Precondition shortcut only: `$T open navigation`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.
- `$T env geo 42.3601 -71.0589 20`.
- A beacon (create one per beacons.md).

- **Compass.** Tap the Navigation tab. Run `$T ui tap desc=Navigation`. Compass with bearing.
- **Heading.** Rotate the device. Run `$T env sensor set magnetic-field 0 20 -40` then `20 0 -40`. Bearing text changes.
- **Navigate to beacon.** Pick the beacon per Navigate to a beacon. Run `$T ui find Beacon`. Distance and direction to the beacon.
- **Background navigation.** Navigate to a beacon, turn on both switches in the Navigation options dialog, and tap Done. Run `$T notifications | grep 578880` and compare it with the navigation sheet, then press home, move with `$T env geo`, and check it again after the update interval.
- **Alerts.** Navigate to a beacon, then move within 50 m of it with `$T env geo`. Run `$T notifications | grep 578881` (arrived) and check that the sheet arrow is a check mark. For off track, set Settings > Navigation > Off track, follow a path, and move more than 50 m plus the GPS accuracy away from it (`578882`).
- **Proof.** Snap compass at two headings and while navigating; distance matches the beacon's coordinates.

## Gotchas

- The first navigation after `app seed --clear` shows the Navigation options dialog (`pref_show_navigation_options`), which blocks taps until Done or back.
- `app kill` doesn't end the process while background navigation runs in the foreground. To test recovery, use `$T adb -- shell run-as <package> kill -9 <pid>`.
- Bearing depends on accelerometer and magnetometer together; set acceleration upright (`0 9.81 0`) or flat consistently.
- Handles marked "verify with `$T ui find`" were taken from the guide wording, not from a driven run. Confirm and update them here on first use.
