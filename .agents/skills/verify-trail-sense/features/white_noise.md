# White Noise

Use the White Noise tool to help you fall asleep while you camp or backpack. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_white_noise.txt`](../../../../guides/en-US/guide_tool_white_noise.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `White Noise` → tap the tile.
- Quick action (see the guide's Quick action section).
- Precondition shortcut only: `$T open white-noise`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.
- Notifications permission.

- **Play.** Start white noise and set a sleep timer. Run `$T open white-noise`; the only sound defaults to `Pink noise`. Set the sleep timer first (`$T ui tap id=sleep_timer_switch`, then enter its duration in the dialog and tap OK), because changing the timer stops playback, then `$T ui tap id=play_btn`. The notification is a plain persistent one ("Tap to turn off"), not a media notification.
- **Service.** Check the service is running. Run `$T adb -- shell dumpsys activity services com.kylecorry.trail_sense | grep -i noise`. `WhiteNoiseService` is listed (3 matching lines on 2026-11-21). Tap `id=stop_btn` to stop.
- **Proof.** Snap the playing state; save the dumpsys excerpt. Stop playback afterwards.

## Gotchas

- No audio output on a headless emulator.
- The sound picker (`id=choose_sounds_btn`) selects several sounds. Picking `Wind` keeps the default `Pink noise` checked, so untick it to play one sound alone. `Wind` is below the fold: `$T ui scroll scrollable=true --until 'text=/^Wind$/'`.
- `$T perf audio` shows the track buffer, underruns, CPU and wakeups while a sound plays.
- Saved mixes are in the `sleep_sound_mixes` and `sleep_sound_mix_sounds` tables. The starters are added the first time the screen loads.
