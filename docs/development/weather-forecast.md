# Weather Forecast

The weather forecast is five small neural networks trained on hourly observations from 508 weather stations around the world. They run on the device and don't need the Internet. The training, the calibration and the export are in the Trail Sense Earth Model project (`generate-weather-model.py`). Before it exports, it checks that the forecast responds to pressure the way a forecaster expects, such as a faster fall raising the chance of precipitation and storms.

## Inputs

- **Pressure**: The sea level pressure minus 1013 hPa, and its change over the past 1, 2, 3, 4, 6, 8, 10, 12, 15, 18, 21, 24, 30, 36, 42 and 48 hours. The daily pressure tide is removed first.
- **Has pressure**: 1 if there is a recent pressure history, otherwise 0. Without one, the pressure inputs are 0.
- **History length**: The hours from the oldest reading in the past 48 hours to the latest.
- **Time**: The solar time of day and the time of year, each as a sine and cosine. The time of year is shifted by half a year in the southern hemisphere.
- **Climate**: The historic low and high temperatures for the day, the log of the historic monthly precipitation, the historic mean wind for the day (east and north), and the historic mean cloud cover for the day.
- **Logged clouds**: For the past hour and for 1 to 4 hours ago, whether a clear sky was logged and each cloud type logged.

Every network takes the same 51 inputs, in the order of `WeatherModel.FEATURES`.

## Outputs

Each network gives the chance of its conditions in the next 3 hours, in 3 to 12 hours, and in 12 to 24 hours:

| Network       | Outputs                                                                         | Windows        |
|---------------|---------------------------------------------------------------------------------|----------------|
| Precipitation | Precipitation, and whether most of it is snow or ice                            | 0-3, 3-12, 12-24 h |
| Wind          | Wind or gusts of at least 14, 20 and 25 knots                                   | 0-3, 3-12 h    |
| Cloud         | At least scattered, broken and overcast clouds                                  | 0-3, 3-12, 12-24 h |
| Thunder       | Thunderstorm                                                                    | 0-3, 3-12 h    |
| Storm         | Storm (thunder, a 35 knot gust, or 6 mm of precipitation in a report)           | 0-3, 3-12 h    |

Each chance is calibrated with a piecewise linear map fitted on stations held out of training, so a 30% chance happens about 30% of the time. Wind and cloud have a map for each latitude band (below 23.5, 23.5 to 35, 35 to 55, and 55 degrees or more). Every output has a separate map for when clouds are logged.

The app shows:

- **Precipitation, wind (14 knots or more), thunderstorm and storm** in each window where the chance reaches the threshold for the forecast sensitivity. The medium threshold maximizes HSS; low and high forecast the event 2/3 and 1.5 times as often.
- **Rain or snow** in place of precipitation, by whether the snow chance for that window reaches its threshold.
- **The sky** (clear, partly cloudy, mostly cloudy or overcast) in the next 3 hours and in 12 to 24 hours, whichever is likeliest.
- **The storm alert** when the storm chance in the next 3 hours reaches the threshold for the storm sensitivity, which maximizes the F0.5 score at medium.

## Architecture

Each network has:

- 51 inputs, standardized.
- Two hidden layers of ReLU units. The units that L2 regularization shrank to nothing are removed, leaving 28 and 14 (precipitation), 24 and 10 (wind), 32 and 20 (cloud), 17 and 5 (thunder), and 19 and 7 (storm).
- A sigmoid for each output, or a softmax over outputs that can't happen together (the wind and cloud levels in a window) with an implicit case where none of them happen.

They are trained with Adam on the cross entropy of each output, with L2 regularization of 3e-4, for 120 epochs with a cosine learning rate decay. Training includes copies of each sample with a shorter, thinned and noisy pressure history, as a phone records it, and copies with no pressure history.

## Files

The networks are app assets, one file per network in `app/src/main/assets/weather/`. `WeatherModel` reads them for each forecast, so they don't stay in memory. Each file is little-endian:

- `TSWN`, the format version (int32), the number of inputs, the number of layers, then each layer's number of outputs (int32).
- The softmax groups: their count, then each group's size and output indices (int32).
- Each layer's weights (outputs x inputs, row by row) then biases (float32). The standardization is folded into the first layer, so it takes the raw inputs.
- The chances: their count, then for each its name (int32 length and UTF-8), the outputs it adds up (count and indices), the number of calibration maps without logged clouds (1, or 4 for the latitude bands), each of those maps and then the map for logged clouds (16 chances then 16 calibrated chances, float32), and the low, medium and high thresholds (float32, NaN when not compared to one).

`WeatherNetworkTest` checks the app's chances against `app/src/test/resources/weather/weather_model_golden.csv`, which the export writes.

## Accuracy

Heidke skill score (HSS) at the medium threshold at stations held out of training (5 folds by station). 1 is perfect and 0 is no better than chance. Pooled scores reward telling wet or cold places from dry or warm ones, so the station mean (the mean of each station's score) shows the skill at one place. The station mean only counts stations with at least 100 samples, 10 of them with the condition. Logged clouds are stood in for by the cloud types or clear sky each station reports. Snow is only scored when there is precipitation, and the sky levels are scored at the threshold that maximizes HSS.

| Condition                     | No clouds, station mean | No clouds, pooled | Clouds, station mean | Clouds, pooled |
|-------------------------------|-------------------------|-------------------|----------------------|----------------|
| Precipitation, next 3 h       | 0.18                    | 0.34              | 0.33                 | 0.45           |
| Precipitation, 3 to 12 h      | 0.18                    | 0.35              | 0.25                 | 0.38           |
| Precipitation, 12 to 24 h     | 0.17                    | 0.35              | 0.20                 | 0.36           |
| Snow, next 3 h                | 0.57                    | 0.82              | 0.64                 | 0.86           |
| Snow, 3 to 12 h               | 0.57                    | 0.81              | 0.63                 | 0.85           |
| Snow, 12 to 24 h              | 0.55                    | 0.81              | 0.59                 | 0.84           |
| Wind 14 kt, next 3 h          | 0.20                    | 0.36              | 0.21                 | 0.34           |
| Wind 14 kt, 3 to 12 h         | 0.20                    | 0.36              | 0.20                 | 0.34           |
| Thunderstorm, next 3 h        | 0.12                    | 0.18              | 0.30                 | 0.31           |
| Thunderstorm, 3 to 12 h       | 0.12                    | 0.22              | 0.15                 | 0.24           |
| Storm, next 3 h               | 0.14                    | 0.17              | 0.27                 | 0.29           |
| Storm, 3 to 12 h              | 0.14                    | 0.20              | 0.16                 | 0.22           |
| Scattered or more, next 3 h   | 0.17                    | 0.36              | 0.43                 | 0.61           |
| Broken or more, next 3 h      | 0.16                    | 0.35              | 0.34                 | 0.50           |
| Overcast, next 3 h            | 0.07                    | 0.33              | 0.21                 | 0.40           |
| Scattered or more, 12 to 24 h | 0.15                    | 0.35              | 0.22                 | 0.44           |
| Broken or more, 12 to 24 h    | 0.13                    | 0.35              | 0.19                 | 0.37           |
| Overcast, 12 to 24 h          | 0.06                    | 0.34              | 0.12                 | 0.32           |

The calibrated chances are within 0.004 of the observed rate on average at held out stations. At stations on continents held out of training (folds by longitude), they are within 0.005 for precipitation, thunderstorm and storm, 0.017 for wind, and 0.04 for overcast without logged clouds.
