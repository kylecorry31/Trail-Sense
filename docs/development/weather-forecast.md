# Weather Forecast

The weather forecast is a neural network trained on up to a year of hourly observations from 179 weather stations around the world, plus three hurricane landfalls. It runs on the device and doesn't need the Internet. The training, the station data and the benchmark are in the Trail Sense Earth Model project (`generate-weather-model.py` and `benchmark-weather-model.py`).

## Inputs

- **Pressure**: The sea level pressure minus 1013 hPa, and its change over the past 1, 2, 3, 4, 6, 8, 10, 12, 15, 18, 21, 24, 30, 36, 42 and 48 hours. The daily pressure tide is removed first.
- **Has pressure**: 1 if there is a recent pressure history, otherwise 0. Without one, the pressure inputs are 0.
- **History length**: The hours from the oldest reading in the past 48 hours to the latest.
- **Time**: The solar time of day and the time of year, each as a sine and cosine. The time of year is shifted by half a year in the southern hemisphere.
- **Climate**: The historic low and high temperatures for the day, the log of the historic monthly precipitation, the historic mean wind for the day (east and north), and the historic mean cloud cover for the day.
- **Logged clouds**: For the past hour and for 1 to 4 hours ago, whether a clear sky was logged and each cloud type logged.

## Outputs

Each output is the probability of a condition:

- Precipitation, storm and wind: only in the next 3 hours, in both the next 3 hours and 3 to 12 hours, or only in 3 to 12 hours.
- Clear and overcast in the next 3 hours.
- Thunderstorm in the next 12 hours.
- Precipitation, clear and overcast in 12 to 24 hours.
- Snow (most precipitation is snow or ice) in the next 12 hours and in 12 to 24 hours.

A condition is forecast when its probability is above a threshold that maximizes HSS. The forecast sensitivity setting scales how often precipitation, storm, wind and thunderstorm are forecast.
## Architecture

- 51 inputs, standardized.
- Two hidden layers of 32 and 26 ReLU units.
- 17 outputs, with a softmax over outputs that can't happen together.

It is trained with Adam on the cross entropy of each output, with L2 regularization. Training includes copies of each sample with a shorter, thinned and noisy pressure history, as a phone records it, and copies with no pressure history.

## Accuracy

Heidke skill score (HSS) at stations held out of training (5 folds by station). 1 is perfect and 0 is no better than chance. Pooled scores reward telling wet or cold places from dry or warm ones, so the station mean (the mean of each station's score) shows the skill at one place. Logged clouds are stood in for by the cloud types or clear sky each station reports. Snow is only scored when there is precipitation.

| Condition                 | Pressure, no clouds (station mean) | Pressure, no clouds | Pressure and clouds | Clouds, no pressure |
|---------------------------|------------------------------------|---------------------|---------------------|---------------------|
| Precipitation, next 3 h   | 0.16                               | 0.29                | 0.43                | 0.39                |
| Storm, next 3 h           | 0.09                               | 0.12                | 0.28                | 0.20                |
| Wind, next 3 h            | 0.13                               | 0.26                | 0.23                | 0.12                |
| Precipitation, 3 to 12 h  | 0.20                               | 0.32                | 0.35                | 0.33                |
| Storm, 3 to 12 h          | 0.13                               | 0.18                | 0.20                | 0.18                |
| Wind, 3 to 12 h           | 0.15                               | 0.29                | 0.27                | 0.15                |
| Clear, next 3 h           | 0.17                               | 0.27                | 0.56                | 0.57                |
| Overcast, next 3 h        | 0.14                               | 0.26                | 0.51                | 0.51                |
| Thunderstorm, next 12 h   | 0.08                               | 0.23                | 0.32                | 0.30                |
| Precipitation, 12 to 24 h | 0.18                               | 0.31                | 0.33                | 0.30                |
| Clear, 12 to 24 h         | 0.15                               | 0.28                | 0.39                | 0.38                |
| Overcast, 12 to 24 h      | 0.14                               | 0.27                | 0.36                | 0.36                |
| Snow, next 12 h           | 0.27                               | 0.73                | 0.77                | 0.76                |
| Snow, 12 to 24 h          | 0.25                               | 0.72                | 0.76                | 0.76                |
