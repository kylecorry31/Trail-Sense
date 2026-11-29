# Weather

Use the Weather tool to roughly predict the weather without an Internet connection. The user guide has the procedures. This file adds how to drive and prove them.

## Sub-features

Every section of [`guide_tool_weather.txt`](../../../../guides/en-US/guide_tool_weather.txt) is a sub-feature. Use its headings as the feature ids when reporting what was verified.

## How to get to it (user POV)

- Tools tab → search `Weather` → tap the tile.
- Bottom navigation tab `Weather` (default tabs).
- Quick action (see the guide's Quick action section).
- Home screen or in-app widgets (see the guide's Widgets section).
- Precondition shortcut only: `$T open weather`.

## Driving it with tsctl

Preconditions:

- `$T doctor` ends with `doctor: OK` after `$T app seed`.
- Barometer readings: `$T env sensor set pressure 1013.25`.

- **Prediction.** Tap the Weather tab. Run `$T ui tap id=action_weather` (or `$T open weather`). A `Historic temperatures` dialog shows on first open (`id=button1`). The toolbar title is `Weather`. The screen is a `id=weather_scroll` of cards: a `id=monitor_banner` while the monitor is off (`id=monitor_banner_button` turns it on), `id=forecast_card` (`id=forecast_condition`, `id=forecast_arrival`, `id=forecast_probability`, a side column `id=forecast_secondary` (`_condition`, `_probability`, and `_arrival` only when it differs from the headline's) with the top event when the sky leads or the sky when an event leads, `id=forecast_alerts` (red for storms, amber `weather_caution_container` for hot and cold; each row shows only `id=alert_title`, and tapping it opens a dialog with the description), the other conditions (without the side column's) in `id=forecast_soon` (`Within 3 hours`), `id=forecast_later` (`3 to 12 hours`, also thunderstorms, which have no window) and `id=forecast_daily` (`12 to 24 hours`), each hidden when empty and sorted by chance, and `id=forecast_footer` with `Based on … of readings • Updated … ago`; the card has no tap action), the pressure card (`id=pressure_value`, `id=pressure_tendency`, `id=chart`, range buttons `id=pressure_range_6h` to `_48h`, saved to `pref_pressure_history` (a stored `4` is migrated to `6`), `id=pressure_system`), and the Temperature, Humidity and Clouds cards in a two-column flexbox. Scroll with `$T ui scroll 'id=/:id\/weather_scroll$/' --until ...`. `id=play_btn` starts the monitor.
- **History.** Start the weather monitor and feed falling pressure over time. Run `$T env sensor set pressure 1005` ... `995` between recordings. Pressure trend and storm alert after a steep drop.
- **Side effect.** Stored readings. Run `$T db query "select * from pressures order by time desc limit 5"`. Rows per recording; a new reading is skipped when the last is newer than one third of the update frequency (default 30 min), so shorten the frequency (tap the time under `Weather monitor`) or delete rows between samples.
- **Forecast from a short history.** Write a few hours of falling readings at the user's interval into `pressures` (see Gotchas), relaunch, and tap the Weather tab. For 1.1 hPa falls every 50 minutes over 7 hours at 42.36, -71.06 (proven on 2026-11-28 after the softmax network) the forecast card showed `Storm` over `in 3 to 12 hours, then rain` (before the 2026-11-29 card redesign), and tapping it opened a since-removed dialog listing Overcast (57%), Wind and Rain `within 3 hours` and Storm `in 3 to 12 hours` (24%). Since the 2026-11-29 retrain, each event has three softmax outputs (only the next 3 hours, both windows, only 3 to 12 hours), and the app lists the event once per window whose summed chance reaches its threshold. The headline shows `in 3 to 12 hours` only when the event isn't forecast within 3 hours. The Chepachet CSV (proven on 2026-11-29) shows Snow beside Overcast and again under `3 to 12 hours`, and Wind under both `Within 3 hours` and `3 to 12 hours`.
- **Forecast accuracy.** Run `$T test unit '*WeatherForecastBenchmarkTest*'`. It replays the airport stations in `app/src/test/resources/weather_benchmark/` through `WeatherForecaster` and writes `report.md`, `results.csv` and `short-history.md` to `app/build/reports/weather-benchmark/`. Compare the `station_mean_*_hss` rows under `ALL` against a copy of the previous `results.csv`; every short-history value should stay above 0. Since 2026-11-29, `*_later` rows score an event at any time in 3 to 12 hours, not an event that starts then, so compare them only with runs from after that date.
- **Forecast from logged clouds alone.** With no pressure history (a fresh seed has a single reading), log Nimbostratus in the Clouds tool and tap the Weather tab: the forecast card changes from `No change` to `Rain` over `within 3 hours`, and the conditions (now listed by time on the card) were Overcast (89%), Wind and Rain. Proven again on 2026-11-28 after the overcast-with-precipitation rule was removed: the overcast now comes from the network's sky, the likeliest of clear, overcast and neither. Clouds count for 4 hours after they are logged.
- **Tendency.** It is the network's 3 hour pressure difference with the daily tide removed, so it differs from the raw readings by up to about 0.5 hPa. The falling history above shows `-0.133 in / 3h` with a down arrow.
- **Rain or snow.** The network decides it from the climate, not a temperature rule. The same falling history at 71.29, -156.79 in November shows `Snow` over `within 3 hours`; at 42.36, -71.06 it shows `Rain`.
- **Network matches its training.** Run `$T test unit '*WeatherNetworkTest*'`. The app's network gives the same probabilities as `scripts/train_weather_model.py` wrote to `weather_network_golden.csv`.
- **Sky.** The network has no clear or overcast output for 3 to 12 hours; the sky shows for the next 3 hours and in the later forecast (12 to 24 hours). The sky is the title unless a storm or thunderstorm is forecast, an event is `Likely` and its chance times its importance reaches the sky's chance, or an event is at least `Possible` and its chance reaches the sky's chance. Rain or snow carries the full precipitation chance (the model's snow output only picks the name); the most important event then shows in the side column (the sky when an event leads). An exported 48 hour CSV from Chepachet, RI (41.915, -71.672) (proven on 2026-11-29) shows `Overcast` over `Wind slight chance within 3 hours`, and the since-removed dialog listed Overcast (67%), Wind (19%) and Snow (14%).
- **Proof.** Snap the weather screen; save the db output and the benchmark report.

## Gotchas

- The monitor records on an interval; shorten it in the weather settings or the run takes hours.
- Clouds logged in the Clouds tool feed into the prediction.
- To get a realistic chart without waiting hours, write an exported weather CSV into `pressures` with `$T db exec` (columns `pressure, altitude, altitude_accuracy, temperature, humidity, time, latitude, longitude`), with the times shifted so the last row is a few minutes old.
- The benchmark stations are also the network's training data, so benchmark scores are optimistic. The held out scores printed by `scripts/train_weather_model.py` are the honest ones.
- `python3 scripts/train_weather_model.py --no-write` prints the held out scores (clean and with phone noise) without overwriting `WeatherNetworkCoefficients.kt` or the golden file, for trying training changes.
- A `test unit` filter that matches the benchmark package (such as `com.kylecorry.trail_sense.tools.weather*`) also runs the manual benchmark and `ClimateFeatureExport`, which rewrite the reports; save `results.csv` before such a run to compare.
- The benchmark is tagged `manual`, so a full `test unit` run skips it, and Gradle skips it when nothing changed and leaves the old report in place.
- Changing the network's inputs in `WeatherModel` without retraining (steps in the docstring of `scripts/train_weather_model.py`) fails `WeatherNetworkTest`.
- A "System UI isn't responding" dialog can cover the app right after boot. Dismiss it with `$T ui tap 'text=/^Wait$/'`.
