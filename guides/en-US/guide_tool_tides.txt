Use the Tides tool to predict the high and low tides at a specific location.

**Warning:** Tide predictions are estimates, so don't rely on them exclusively. Whenever possible, use an official tide table, and enter its times into Trail Sense for accuracy.

## View a tide
What the Tides tool shows when you open it depends on **Settings > Tides > Show closest tide**:

- **On**: Your closest tide within 50 km (~30 miles), or the nearby tide if you don't have one that close.
- **Off**: The tide you last selected, or the nearby tide if you haven't selected one.

To view a different tide, do the following:

1. Tap the tides button in the top-right corner of the screen. A list of your tides opens.
2. Tap the tide.

### View the nearby tide
The **Nearby** tide estimates the tide at your location from the tide model built into the app, so it works offline and needs no setup. You can't edit, hide, or delete it.

If your location is out of date, **Updating location** appears at the top of the screen while Trail Sense gets a new one. If there is no tide data near you, such as far inland, Trail Sense shows **No tides**.

For most locations, the tides are accurate to within an hour and the heights to within 1 foot (30 cm). The model might be inaccurate in some areas, especially areas with complicated geography. Heights are above mean lower low water, the same reference level that NOAA tide tables use.

## Read the tide chart
The tide chart shows the tides for the selected day. The X-axis is time, and the Y-axis is tide height. A dot marks the current time. The time of each high tide is above the curve, and the time of each low tide is below it, along with the height if available. The screen has the following parts:

- **Top of the screen**: The current tide level and, if available, the tide height. A down arrow means the tide is falling, and an up arrow means the tide is rising.
- **Bottom of the screen**: The high and low tides for the selected day. A tide that uses only the tide model shows an estimated height for each one. Other tides show a height only for the times you entered with a height, and mark tides you didn't enter as **Estimated**.

Today is selected by default. To select another day, do one of the following:

- Tap the calendar icon at the top of the screen.
- Tap the arrows to move to the next or previous date.
- Long-press the calendar icon to jump back to today.

## Create a tide
Create a tide to save the predictions for a place. With the tide model, you only need a location. To use the other estimation methods, or to improve accuracy, enter times from an official tide table.

To create a tide, do the following:

1. Tap the tides button in the top-right corner of the screen.
2. Tap the **+** button in the bottom-right corner.
3. Optional: Tap **Estimate method**, select a method, and tap **OK**. The default is **Tide model**.
4. Optional: Enter a name for the tide.
5. Enter the fields that the method requires. See the Estimation methods section.
6. Optional: Add official tide times. See the Add official tide times section.
7. Tap **Save** in the top-right corner.

The new tide opens after you save it.

Required fields are marked with an asterisk, and they change with the estimation method. If one is missing when you tap **Save**, Trail Sense shows which one.

To close the screen without saving, tap the **X** button in the top-left corner. If you made changes, tap **Leave**.

### Estimation methods
Trail Sense can estimate tides with the following methods:

- **Tide model**: Estimates the tide near the location you enter, without a tide table. It requires a location.
- **Tide clock**: Repeats a fixed tidal cycle from your tide times. It requires at least one tide.
- **Lunitidal interval**: Uses the moon's position, which might be more accurate in some locations. It requires the fields for the interval source you choose.

For **Tide clock**, set the **Frequency**, which is the typical number of high tides in a day. Most places have 2, which is called **Semidiurnal**. Places with 1 are **Diurnal**.

For **Lunitidal interval**, choose one of the following interval sources:

- **Automatic**: Trail Sense calculates the interval from your tide times. It requires at least one high tide.
- **Local**: You enter the interval for your location. It requires the interval and a location.
- **UTC**: You enter the interval for UTC/Greenwich. It requires the interval.

To enter a negative interval, tap the **+** button beside the interval.

### Add official tide times
Tide times are the high and low tides from an official tide table. See the Find official tide tables section.

To add tide times while you create or edit a tide, do the following:

1. If the tide times aren't shown, tap **Add official tide times (optional)**.
2. Tap **H** or **L** to switch between high tide and low tide.
3. Tap **Time not set**, select the date, tap **OK**, select the time, and tap **OK**. After the first tide, the date and time start at the likely time of the next one.
4. Optional: Tap **-** in the **Height** column, enter the height of the tide, and tap **OK**.
5. To add another tide, tap the **+** button in the top-left corner of the table, and repeat steps 2 to 4.

To delete a tide time, tap the **X** button on the right side of its row. To restore it, tap **Undo**.

For the best accuracy, enter all the tides for each day that you need. Trail Sense estimates the tides for other times with the estimation method.

## Edit a tide
To edit a tide, do the following:

1. Tap the tides button in the top-right corner of the screen.
2. Tap the menu button on the tide's row, and select **Edit**.
3. Make your changes.
4. Tap **Save** in the top-right corner.

## Delete a tide
To delete a tide, do the following:

1. Tap the tides button in the top-right corner of the screen.
2. Tap the menu button on the tide's row, and select **Delete**.
3. Tap **OK**.

## Show or hide a tide on the map
By default, tides that have a location appear on the Tides map layer. To show or hide a tide, do the following:

1. Tap the tides button in the top-right corner of the screen.
2. Tap the menu button on the tide's row, and select **Show** or **Hide**.

For the layer's options, such as showing modeled tides on the coastline, see the Tides section of the Map Layers guide.

## Estimate tides without a tide table
If you don't have an official tide table, do one of the following:

- For your location, view the nearby tide.
- For another place, create a tide with the **Tide model** method.

If the tide model is inaccurate where you are and you can see that the tide is high or low, do the following:

1. Start creating a tide, and select the **Tide clock** method. See the Create a tide section.
2. Add one tide time that matches what you see now, with the current date and time. See the Add official tide times section.
3. Tap **Save** in the top-right corner.

The accuracy of this estimate decreases the farther you are from the time you entered.

## Find official tide tables
To find an official tide table, search the Internet for tides at your location. The community recommends the following sites:

- **Worldwide**: [tides4fishing](https://tides4fishing.com/), [tide-forecast.com](https://www.tide-forecast.com/), and [SHOM](https://maree.shom.fr/).
- **Australia**: [Bureau of Meteorology: Tidal Predictions](https://www.bom.gov.au/australia/tides/).
- **Germany**: [BSH](https://gezeiten.bsh.de/).
- **Netherlands**: [Rijkswaterstaat](https://www.rijkswaterstaat.nl/water/waterdata-en-waterberichtgeving/waterdata/getij).
- **UK**: [UK Hydrographic Office: EasyTide](https://easytide.admiralty.co.uk/).
- **UK and Ireland**: [NTSLF Tides](https://ntslf.org/tides/predictions).
- **USA**: [NOAA Tides & Currents](https://tidesandcurrents.noaa.gov/tide_predictions.html) and [Tides.net](https://tides.net/).

## Widgets
You can place the following widgets on your device's home screen or view them in the app:

- **Tides**: Shows the status of the nearest tide.
- **Tide chart**: Shows the chart of the water level of the nearest tide, with the times of the high and low tides and their heights if available.
