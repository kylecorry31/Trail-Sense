# Tools screen

Trail Sense is a set of tools designed for hiking, backpacking, camping, and geocaching. Use the Tools screen to search and open tools. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_tools.txt`](../../../../guides/en-US/guide_tool_tools.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Bottom navigation `Tools` tab (`id=action_experimental_tools`); tapping it again while on the tab only focuses the search box.
- The tab has a search box (`id=search_view_edit_text`), the tool grid (`id=tools`) and `id=settings_btn`.


## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.

- **Open a tool.** Tap Tools, search, tap the tile. Run `$T ui tap id=action_experimental_tools`, `$T ui type Beacons id=search_view_edit_text`, `$T ui tap 'text=/^Beacons$/,id=title'`. The Beacons tool opens (proven).
- **Pin.** Long-press a tool and pin it per Pin tools. Run `$T ui find Beacons` for the tile center, then `$T ui hold <x> <y>` with its center. It shows under Pinned.
- **Bottom navigation.** Customize the bottom navigation per the guide. Tap `id=settings_btn`, then Tools → Bottom navigation slots (not driven). Tabs change; `$T pref list bottom` shows the stored list.
- **Quick actions sheet.** Swipe up anywhere on the bottom bar with `$T ui dragxy`, except the system gesture strip at its bottom edge. The handle `id=quick_actions_handle` passes touches to the tab below. The sheet is `id=quick_actions_sheet`, and `id=close_button` closes it. Quick action buttons have their name as the description.
- **Hold and slide.** `$T ui hold X Y` on a tab opens `id=quick_action_hold_menu` and leaves it open. `$T ui holdslide X1 Y1 X2 Y2` slides to an action and runs it. Releasing above the list opens the sheet, and releasing beside it cancels. Take the action's position from `$T ui find` while the list is open.
- **User guide.** Open a tool's user guide from the tool options. Run long-press the tile. The guide text opens (User Guide tool, id 35).
- **Proof.** Snap the Tools screen with the search applied and the opened tool.

## Gotchas

- Search matches tool names and keywords from guides/en-US/tool_keywords.txt.
- `text=Beacons` alone also matches the search box text after typing; add `id=title`.
- First-open dialogs: Tides, Survival Guide, Field Guide, Cliff Height, Offline Maps, Map, Solar Panel Aligner (every open) and Weather show an OK dialog that blocks taps until dismissed.
