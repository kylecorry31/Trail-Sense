Use the Weather tool to roughly predict the weather without an Internet connection.

**Warning:** The weather prediction is a best guess from the available sensor data, and it might not be accurate. If Trail Sense predicts clear weather but you see what look like storm clouds rolling in, trust your instincts. Storms can roll in with gradual changes in pressure. Seek shelter if you sense a storm approaching, regardless of what Trail Sense predicts.

## Read the weather prediction
The weather prediction is shown in the forecast card at the top of the screen. It doesn't use the Internet. It's based on the pressure history, the historic climate where you are, and any clouds you logged in the Clouds tool in the past 4 hours. If there's no recent pressure history, the prediction uses only the logged clouds.

The forecast card shows the following:

- **Primary condition**: The weather that matters most, with its chance and when it's expected.
- **Secondary condition**: The next most important weather, shown to the right of the primary condition with its chance. When the primary condition isn't the sky, the secondary condition is the sky. Its timing is shown only if it differs from the primary condition's.
- **Forecast timeline**: All of the predicted weather. Each column is labeled with its times, rounded to the hour. You can scroll the timeline horizontally if it doesn't fit on the screen.
- **Readings**: At the bottom of the card, how many hours of pressure history the prediction used and when the last reading was recorded. The prediction needs at least 2 hours of readings.

Notifications show how likely the weather is instead of its chance, such as "Likely within 3 hours":

- **Slight chance**: Under 25%.
- **Possible**: 25–55%.
- **Likely**: 55–80%.
- No wording: 80% or more.

The predicted conditions mean the following:

- **Clear**: No clouds.
- **Mostly clear**: Clouds cover 1 or 2 eighths of the sky.
- **Partly cloudy**: Clouds cover 3 or 4 eighths of the sky.
- **Cloudy**: Clouds cover more than half of the sky.
- **Precipitation**: At least 0.25 mm (0.01 in) of rain, snow, drizzle, sleet or hail. Rain or snow may be predicted based on the historic temperatures and the other inputs.
- **Wind**: Steady wind of about 32 km/h (20 mph) or more, or gusts of about 65 km/h (40 mph) or more.
- **Storm**: Thunder, steady wind of about 50 km/h (31 mph) or more, gusts of about 74 km/h (46 mph) or more, heavy rain or snow of about 7.6 mm (0.3 in) or more in an hour, or freezing rain or drizzle.
- **Thunderstorm**: Thunder.

To change how sensitive the prediction is, set **Settings > Weather > Forecast sensitivity**. Higher sensitivity predicts precipitation, wind, storms and thunderstorms more often, so it misses less weather but produces more false predictions. Lower sensitivity predicts them less often. Sensitivity doesn't change the predicted sky or the storm alerts.

## Record pressure history
If the weather monitor is on, it records the pressure history automatically. Otherwise, the pressure updates only when you open the Weather tool. For accuracy, record the pressure every 30 minutes.

## Use the weather monitor
The weather monitor runs in the background to record the pressure history.

### Start and stop the weather monitor
To start the weather monitor, do one of the following:

- Tap the start icon in the bottom-right corner.
- Tap **Turn on** in the banner at the top of the screen. The banner shows while the weather monitor is off.
- Enable **Settings > Weather > Monitor weather**.

The first time you start it, Trail Sense might ask you to remove battery restrictions so the monitor can keep running in the background. You can't start the weather monitor while power saving mode is on.

A notification shows the current prediction and has an option to stop the weather monitor.

To stop the weather monitor, tap the stop icon in the bottom-right corner, or use the option in the notification.

### Change the recording frequency
By default, the weather monitor records every 30 minutes. To change the interval, do one of the following:

- Tap the time under the weather monitor label in the bottom-left corner, and enter a new interval.
- Set **Settings > Weather > Weather update frequency**.

### Improve the accuracy
To improve the accuracy, grant Trail Sense the Location permission. Trail Sense then determines your elevation with the GPS, which helps it convert the pressure to sea level pressure and improves the prediction.

### Customize the notification
In **Settings > Weather**, choose what the notification shows:

- **Show pressure in notification**: The current pressure.
- **Show temperature in notification**: The current temperature. For more information, see the Thermometer settings section of the Settings guide.

The weather monitor and daily weather notifications show a large, colored icon for the prediction. To turn this off, disable **Settings > Weather > Show colored notification icon**.

To turn off weather monitor notifications, use Android's notification settings for Trail Sense.

### Get a daily weather notification
To get a daily weather notification, do the following:

1. Start the weather monitor. You don't receive the daily notification while the weather monitor is off.
2. Enable **Settings > Weather > Daily weather notification**.
3. Optional: Set the time of the notification in **Settings > Weather > Daily weather time**.

A notification sent before 4:00 PM shows today's forecast, the prediction for the next 3 hours. A notification sent at 4:00 PM or later shows tonight's forecast, the prediction for 6 to 14 hours later.

## Get storm alerts
If the weather monitor is on, Trail Sense can notify you of storms. To turn on storm alerts, do the following:

1. Enable **Settings > Weather > Storm alerts**.
2. Optional: Set **Settings > Weather > Storm sensitivity**. Higher sensitivity might trigger false alerts, and lower sensitivity might miss some storms.
3. Optional: Enable **Settings > Weather > Use alarm for storm alert** to play the alert on the alarm audio channel, which sounds even if media and notifications are muted.
4. Optional: Enable **Settings > Weather > Mute alarm at night** to use the alarm only during the day.

## View weather details
The Weather tool also shows more information about the current and predicted weather.

### Alerts
The forecast card shows alerts below the prediction when it detects a storm or when historic temperatures suggest hot or cold conditions. A storm alert also shows the chance of the storm and when it may arrive. To see what an alert means, tap it.

### Pressure
The pressure card shows a pressure history chart. The chart shows the following:

- **Falling pressure**: A storm might be approaching.
- **Rising pressure**: The weather is likely clearing.
- **Steady pressure**: No significant changes are expected.

To change how much of the history the chart shows, tap **6h**, **12h**, **24h** or **48h**. Your choice also sets the pressure chart widget.

The current pressure and its tendency (the change over time) are shown above the chart. If **Settings > Weather > Sea level pressure** is enabled, the card is labeled **Sea level pressure**.

The current pressure system is shown below the chart. Low pressure often means poor weather, and high pressure means fair conditions. To see a description of the pressure system, tap it.

### Temperature
The temperature card shows the current temperature, from historic data or the onboard thermometer. It also shows the typical daily low and high temperatures from historic data. You can do the following:

- To see a temperature history chart, tap the temperature card.
- To see a 24-hour temperature prediction chart based on historic temperatures, tap the typical temperatures.

### Humidity
If your device has a humidity sensor, the humidity card shows the current humidity and dew point. To see a humidity history chart, tap the humidity card.

### Clouds
The clouds card shows the last logged cloud type and how long ago you logged it. To see a description of the cloud type, tap the clouds card.

## Export weather data
To export the recorded weather data to a CSV file, use **Settings > Weather > Export weather readings**.

## Understand the accuracy of historic temperatures
Climate normals (historic temperatures) are based on the 30-year average of the historic data and show what the weather is usually like. Actual values can differ for many reasons but should stay fairly close to the historic values. Large differences are usually caused by a storm or other weather event.

Historic temperatures are estimated with a custom 30-year "climate normal" model derived from the NASA Global Modeling and Assimilation Office MERRA-2 data (1991 - 2020).

## Quick actions
The Weather tab has a left and right quick action button at the top of the screen. By default, they open the Clouds and Temperature Estimation tools. To change them, set **Settings > Weather > Left quick action** and **Right quick action**.

To use the Weather monitor quick action, add it to a tab, as described in the Tools guide. Tap the quick action button to turn the weather monitor on or off.

## Widgets
You can place the following widgets on your device's home screen or view them in the app:

- **Weather**: Shows the current weather and temperature prediction.
- **Forecast**: Shows the forecast timeline.
- **Pressure**: Shows the current pressure and tendency arrow.
- **Pressure chart**: Shows the pressure chart.
