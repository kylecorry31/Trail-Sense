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

Each network gives the chance of its conditions in the next 3 hours, in 3 to 6 hours, and in 6 to 14 hours, as the NWS defines them. A window counts when at least half of its hours have a report.

| Network       | Outputs                                                                                                     | Windows          |
|---------------|-------------------------------------------------------------------------------------------------------------|------------------|
| Precipitation | At least 0.25 mm of precipitation (any precipitation code where no depth is reported), and whether most of it is snow or ice | 0-3, 3-6, 6-14 h |
| Wind          | A sustained wind of 20 mph or a 35 knot gust                                                                | 0-3, 3-6, 6-14 h |
| Cloud         | Mean sky cover of at least 1, 3 and 5 eighths                                                               | 0-3, 3-6, 6-14 h |
| Thunder       | Thunderstorm                                                                                                | 0-3, 3-6, 6-14 h |
| Storm         | Thunder, Wind Advisory wind (sustained 31 mph or a 46 mph gust), heavy precipitation (a + code or 7.6 mm in an hour), or freezing precipitation | 0-3 h |

Each chance is calibrated with a piecewise linear map fitted on stations held out of training, so a 30% chance happens about 30% of the time. A map has 16 knots: 11 for equal shares of the chances, and 5 that split the top share down to 2,000 chances each, so rare high chances (such as a storm) aren't flattened to the rate of the top share. Wind and cloud have a map for each latitude band (below 23.5, 23.5 to 35, 35 to 55, and 55 degrees or more). Every output has a separate map for when clouds are logged.

The app shows:

- **Precipitation, wind and thunderstorm** in each window where the chance reaches the threshold for the forecast sensitivity. The medium threshold maximizes HSS; low and high forecast the event 2/3 and 1.5 times as often.
- **Rain or snow** in place of precipitation, by whether the snow chance for that window reaches its threshold.
- **The sky** (clear, mostly clear, partly cloudy or cloudy) in each window, whichever is likeliest.
- **The chance of rain or snow** in each window, which is the precipitation chance, even when it is below the threshold.
- **A primary condition** for each window (`PrimaryWeatherSelector`), used by the screen, the widget and the notifications. It is the first of these which the window has:
  1. A thunderstorm, if its chance is at least half the precipitation chance.
  2. Rain or snow.
  3. Wind, if its chance is at least 50%.
  4. The sky.
- **The storm alert** when the storm chance in the next 3 hours reaches the threshold for the storm sensitivity, which maximizes the F0.5 score at medium.

## Architecture

Each network has:

- 51 inputs, standardized.
- Two hidden layers of ReLU units. The units that L2 regularization shrank to nothing are removed, leaving 26 and 13 (precipitation), 29 and 14 (wind), 32 and 19 (cloud), 16 and 5 (thunder), and 18 and 6 (storm).
- A sigmoid for each output, or a softmax over outputs that can't happen together (the cloud levels in a window) with an implicit case where none of them happen.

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

| Condition                        | No clouds, station mean | No clouds, pooled | Clouds, station mean | Clouds, pooled |
|----------------------------------|-------------------------|-------------------|----------------------|----------------|
| Precipitation, next 3 h          | 0.18                    | 0.32              | 0.33                 | 0.45           |
| Precipitation, 3 to 6 h          | 0.14                    | 0.31              | 0.21                 | 0.36           |
| Precipitation, 6 to 14 h         | 0.18                    | 0.32              | 0.21                 | 0.35           |
| Snow, next 3 h                   | 0.59                    | 0.83              | 0.65                 | 0.87           |
| Snow, 3 to 6 h                   | 0.59                    | 0.83              | 0.67                 | 0.87           |
| Snow, 6 to 14 h                  | 0.57                    | 0.82              | 0.66                 | 0.86           |
| Wind, next 3 h                   | 0.13                    | 0.29              | 0.13                 | 0.26           |
| Wind, 3 to 6 h                   | 0.12                    | 0.28              | 0.12                 | 0.25           |
| Wind, 6 to 14 h                  | 0.12                    | 0.30              | 0.12                 | 0.27           |
| Thunderstorm, next 3 h           | 0.11                    | 0.17              | 0.30                 | 0.31           |
| Thunderstorm, 3 to 6 h           | 0.08                    | 0.13              | 0.13                 | 0.17           |
| Thunderstorm, 6 to 14 h          | 0.10                    | 0.20              | 0.12                 | 0.21           |
| Storm, next 3 h                  | 0.13                    | 0.17              | 0.25                 | 0.28           |
| Mostly clear or more, next 3 h   | 0.12                    | 0.41              | 0.46                 | 0.73           |
| Partly cloudy or more, next 3 h  | 0.17                    | 0.36              | 0.43                 | 0.60           |
| Cloudy, next 3 h                 | 0.16                    | 0.35              | 0.36                 | 0.52           |
| Mostly clear or more, 6 to 14 h  | 0.10                    | 0.41              | 0.22                 | 0.55           |
| Partly cloudy or more, 6 to 14 h | 0.17                    | 0.37              | 0.24                 | 0.46           |
| Cloudy, 6 to 14 h                | 0.15                    | 0.35              | 0.22                 | 0.40           |

The calibrated chances are within 0.007 of the observed rate at held out stations. At stations on continents held out of training (folds by longitude), they are within 0.005 for precipitation, thunderstorm and storm, 0.006 for wind, and 0.024 for the sky levels without logged clouds.
