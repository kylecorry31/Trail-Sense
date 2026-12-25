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

- **Prediction.** Tap the Weather tab. Run `$T ui tap id=action_weather` (or `$T open weather`). The toolbar title is `Weather`. The screen is a `id=weather_scroll` with a `id=monitor_banner` while the monitor is off (`id=monitor_banner_button` turns it on), one card with the forecast (`id=forecast`) over the history chart (`id=history_chart`), then `id=forecast_footer` with `Based on … of readings • Updated … ago` and `id=forecast_disclaimer`. The forecast has a slot per period, each with `id=forecast_period_time` (clock times rounded to the hour, such as `Now – 10 AM`), `id=forecast_period_icon`, `id=forecast_period_condition` and `id=forecast_period_chance` (`32% rain`). Tapping a slot opens a dialog with every condition of the period. Without a forecast, `id=forecast_empty` and `id=forecast_empty_reason` replace the slots. `id=forecast_alerts` is under them (filled red for storms, plain for hot and cold; each row shows `id=alert_title`, such as `Storm, 36% chance`, and `id=alert_subtitle`, with the storm's 3-hour window or the typical temperatures, and tapping it opens a dialog with the description). Above the chart are `id=history_duration` (a menu of 6h to 48h, saved to `pref_pressure_history`; a stored `4` is migrated to `6`), `id=reading_description` (the pressure tendency, the typical temperatures or the dew point) and `id=reading_link` (the pressure system, or `Next 24 hours` for the temperature). The chart is `id=chart` with `id=chart_selection` for the reading touched, and `id=pressure_card`, `id=temperature_card` and `id=humidity_card` (only with a hygrometer) under it select what it shows. Scroll with `$T ui scroll 'id=/:id\/weather_scroll$/' --until ...`. `id=play_btn` starts the monitor.
- **History.** Start the weather monitor and feed falling pressure over time. Run `$T env sensor set pressure 1005` ... `995` between recordings. Pressure trend and storm alert after a steep drop.
- **Side effect.** Stored readings. Run `$T db query "select * from pressures order by time desc limit 5"`. Rows per recording; a new reading is skipped when the last is newer than one third of the update frequency (default 30 min), so shorten the frequency (tap the time under `Weather monitor`) or delete rows between samples.
- **Forecast from a short history.** Write a few hours of falling readings at the user's interval into `pressures` (see Gotchas), relaunch, and tap the Weather tab. For 1.1 hPa falls every 50 minutes over 7 hours at 42.36, -71.06 (proven on 2026-11-28 after the softmax network) the forecast card showed `Storm` over `in 3 to 12 hours, then rain` (before the 2026-11-29 card redesign), and tapping it opened a since-removed dialog listing Overcast (57%), Wind and Rain `within 3 hours` and Storm `in 3 to 12 hours` (24%). Since the 2026-11-29 retrain, each event has three softmax outputs (only the next 3 hours, both windows, only 3 to 12 hours), and the app lists the event once per window whose summed chance reaches its threshold. The headline shows `in 3 to 12 hours` only when the event isn't forecast within 3 hours. The Chepachet CSV (proven on 2026-11-29) shows Snow beside Overcast and again under `3 to 12 hours`, and Wind under both `Within 3 hours` and `3 to 12 hours`.
- **Forecast accuracy.** Training and the station benchmark live in `~/Documents/development/Trail-Sense-Earth-Model` (`generate-weather-model.py`, `benchmark-weather-model.py`; see its README). This repo has no station data. Judge overfitting there with `WEATHER_FOLDS=longitude`, which holds out whole continents.
- **Forecast from logged clouds alone.** With no pressure history (a fresh seed has a single reading), log Nimbostratus in the Clouds tool and tap the Weather tab: the forecast card changes from `No change` to `Rain` over `within 3 hours`, and the conditions (now listed by time on the card) were Overcast (89%), Wind and Rain. Proven again on 2026-11-28 after the overcast-with-precipitation rule was removed: the overcast now comes from the network's sky, the likeliest of clear, overcast and neither. Clouds count for 4 hours after they are logged.
- **Tendency.** It is the network's 3 hour pressure difference with the daily tide removed, so it differs from the raw readings by up to about 0.5 hPa. The falling history above shows `-0.133 in / 3h` with a down arrow.
- **Rain or snow.** The network decides it from the climate, not a temperature rule. The same falling history at 71.29, -156.79 in November shows `Snow` over `within 3 hours`; at 42.36, -71.06 it shows `Rain`.
- **Network matches its training.** Run `$T test unit 'com.kylecorry.trail_sense.tools.weather.domain.forecasting.model*'`. The five networks in `app/src/main/assets/weather/` give the same calibrated chances as the Earth Model's `generate-weather-test-data.py` wrote to `app/src/test/resources/weather/weather_model_golden.csv`.
- **New model (proven on 2026-12-03).** At 42.36, -71.06, a 9 hPa fall over 7 hours showed `Storm 15%` within 3 hours with Overcast in the side column, a Storm alert, and Wind and Rain within 3 hours. A rise from 1024 to 1027 hPa showed `Clear 37%`. The same rise with a cumulus, cirrus or altocumulus logged 20 minutes earlier (`clouds.genus` is the Sol genus id minus 1) showed `Mostly cloudy`, and Clear under `12 to 24 hours`. Partly cloudy is the likeliest sky only about 3% of the time at held out stations, so it is hard to reach.
- **Primary condition.** `PrimaryWeatherSelector` has the rules: a thunderstorm with at least half the precipitation chance, else rain or snow, else wind of at least 50%, else the sky. The chance is always the precipitation chance. Storm only has the alert.
- **Forecast widget.** `$T widget add Forecast` places it 4 cells wide and 2 tall. It uses the same slot layout and ids as the screen and opens Weather when tapped. On Android 12 and later, shorter widgets hide the condition name, then the time. To resize it, long-press it and drag a handle with `$T ui dragxy`. A `targetCellWidth` wider than the launcher grid hides the widget from the picker. It also shows in the in-app widgets panel (tap the handle above the bottom navigation, Widgets tab).
- **Proof.** Snap the weather screen; save the db output.

## Gotchas

- The monitor records on an interval; shorten it in the weather settings or the run takes hours.
- Clouds logged in the Clouds tool feed into the prediction.
- To get a realistic chart without waiting hours, write an exported weather CSV into `pressures` with `$T db exec` (columns `pressure, altitude, altitude_accuracy, temperature, humidity, time, latitude, longitude`), with the times shifted so the last row is a few minutes old.
- Changing the network's inputs in `WeatherModel.FEATURES` without retraining in the Earth Model and copying its assets and golden file fails `WeatherNetworkTest`. Sol's `CloudGenus` order differs from the trained order (stratus and stratocumulus), so the feature list is spelled out.
- A "System UI isn't responding" dialog can cover the app right after boot. Dismiss it with `$T ui tap 'text=/^Wait$/'`.
