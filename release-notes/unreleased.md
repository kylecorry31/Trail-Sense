# Unreleased

## Weather

- Redesigned the Weather tool with a forecast card showing the condition and chance of rain or snow for the next 3, 3 to 6, and 6 to 14 hours (tap a time to see everything predicted), and a history chart for pressure, temperature, and humidity
- New neural network forecast model, replacing the previous model (removed weather front prediction and the "pressure tides" input)
- New conditions (mostly clear, partly cloudy, cloudy, wind, thunderstorm), and notifications show the chance of rain or snow
- The forecast now factors in the historic climate (cloud cover and prevailing wind) and the clouds you logged in the past 4 hours
- Storm alerts show the chance of the storm and when it may arrive, and hot and cold alerts show the typical temperatures for the day
- New forecast widget
- Pressure chart duration can be changed on the history chart (6h, 12h, 24h, 48h) instead of in settings
- Banner to turn on the weather monitor when it is off
- Removed the "Show pressure forecast on chart" and "Pressure history" settings
- The daily forecast notification is now off by default
- Barometer: automatic smoothing of pressure readings (new recommended smoothing value)
- Clouds: improved the cloud classification model

## Navigation

- Redesigned layout, with elevation and speed in a top bar and more degree marks on the compass
- New Navigate menu to choose beacons, paths, or a bearing, start or stop Backtrack, retrace your steps, and pick from nearby beacons and paths (the menu can be turned off in Settings > Navigation)
- Background navigation shows directions in a notification (a Live Update on supported devices) while you navigate, and the first navigation asks if you want to turn on background navigation and automatic Backtrack
- Paths: Backtrack can start and stop automatically with navigation (automatically started paths are temporary unless you choose to keep them)
- Alerts when you arrive (on by default) or go off track (off by default), with a check mark on arrival and your distance from the path in the navigation panel
- View the elevation profile of the path you are following by tapping the elevation gain and loss
- ETA now uses your average walking speed
- Performance improvements
- Removed the reminder to calibrate the compass when you start navigating

## Map

- Snap measurements and new paths to the paths and roads on your trail maps
- Tap a path to see its name, distance, and duration, or to open it
- Paths: new map layer setting to match the path background to the line style
- Increased basemap resolution
- Points and lines on the map are easier to see
- Faster loading, lower memory use, and faster drawing of map layers, especially the elevation, hillshade, slope, contour, and lunar eclipse layers
- Night, solar eclipse, and lunar eclipse layers have smooth edges, and the eclipse layers are accurate when zoomed out
- Night layer matches the sunset and twilight times in the Astronomy tool
- Slope, aspect, and ruggedness layers are more accurate when zoomed in and only show when zoomed in enough to be useful, and their High resolution setting was removed
- Slope colors now match set angles (yellow at 10°, orange at 20°, red at 30°, and dark red at 45° or more)
- Elevation and hillshade layers can be shown when zoomed out further
- Drag and drop to reorder map layers
- Elevation model: removed the low accuracy download

## Offline Maps

- Redesigned the trail map style with smoother trails, clearer trail and river names, clearer protected area borders, and new markers for cliffs, bridges, fords, intermittent streams, and fixed ropes
- Faster trail map drawing and tile loading
- The photo map you are calibrating is hidden when picking a location from the map
- Imported geospatial PDF maps are rotated automatically
- Removed creating blank maps

## Tides

- New tide model (TICON) with river gauges
- Heights are now shown above mean lower low water (MLLW), matching NOAA tide tables
- Redesigned the page for adding a tide, with the next tide time filled in, and the tide opens after saving
- The chart shows the times and heights of high and low tides
- The closest tide is shown by default, the tool opens without waiting for GPS, and there are fewer prompts

## White Noise

- Play several sounds together with a volume for each, and a new volume slider
- Save mixes of sounds, with a few included to start
- Redesigned the screen to make mixes easier to use, showing when the sleep timer will stop
- New sleep sounds (katydids, low insects, high insects, rain, thunder, wind, campfire, stream), more natural crickets and ocean waves, improved pink noise, and balanced volumes ("Crickets (no chirping)" is now low and high insects)
- Reduced battery usage

## Field Guide

- See a chart of your sightings by month on each page
- The Record Sighting quick action lists the pages with the most recent sightings
- Removed the built-in pages (pages with sightings are copied to your own pages)
- Move a sighting to another page (thanks to @MrHakan for the contribution)

## Miscellaneous

- Beacons: attach photos to beacons
- Beacons: a name is no longer required
- Paths: the screen only stays on when the path map is full screen
- Paths: a message is shown when a point can't be added without a GPS signal (thanks to @Soham-Rao for the contribution)
- Astronomy: see the direction of sunrise, sunset, moonrise, and moonset in the sun and moon details, and compass directions next to the current sun and moon bearing
- Astronomy: meteor shower rates are estimated for your location, twilight, and moonlight, and augmented reality hides stars and planets that are too dim to see
- Packing lists: clear packed amounts from a list's menu on the Packing Lists screen (thanks to @Aerososec for the contribution)
- Packing lists: LighterPack imports skip blank rows
- Quick actions: reorder your selected quick actions in Settings > Tools > Quick actions (thanks to @Aerososec for the contribution)
- Alerts: choose Off, Send notification, or Sound alarm in one setting for storm, sunset, and sunrise alerts, and Send notification or Sound alarm for distance alerts, turn back alerts, and the water boil timer
- Water boil timer: the countdown shows as a Live Update on supported devices
- User guide: search by tool keywords, with the best matches first (thanks to @MrHakan for the contribution)
- Widgets: chart widgets follow the system theme
- Date picker: shows the day of the week, and the pedometer history no longer lets you pick future days
- Charts: improved styling, and slide along a chart to read its values
- Solar panel aligner: shows the compass quality (thanks to @islam-engineer for the contribution)
- Metal detector: removed the experimental "Show metal direction" setting
- Declination: shows when the GPS is off or has no signal, with an option to retry
- Flashlight: SOS and strobe keep the device awake while they run
- Theme: updated dialogs to Material 3
- Memory: caches are cleared when Android requests memory to be freed
- Performance: faster loading of images and photo maps
- Quick actions: drag and drop to reorder
- Astronomy: faster calendar
- Beacons, Paths, and Offline Maps: faster grouped lists and search
- Hidden beacons, paths, maps, and tide sources marked in the list subtitle and menu
- Backup: separate errors for invalid backups and backups from newer app versions
- Augmented reality: new "Snap to path" setting to show paths at their recorded location (thanks to @MrHakan for the contribution)
- Packing lists: an imported list is named after its file by default (thanks to @kxkxshi for the contribution)
- Errors: turn off an error banner by tapping it and selecting "Do not show again" (thanks to @kxkxshi for the contribution)
- Units: minutes are abbreviated as "min" instead of "m"
- Translation updates

## Bug Fixes

- Augmented reality: the sun and moon are hidden below the horizon when "Show below horizon" is off (thanks to @islam-engineer for the contribution)
- Map: fixed the map disappearing when zoomed out while following the compass
- Elevation model: fixed thin lines at whole degrees of latitude and longitude in the elevation layers (download the new 0.6.1 models to fix imported models)
- Offline maps: fixed a crash when adding a map and leaving the screen before it finished
- Offline maps: fixed photo maps that cross the prime meridian
- Declination: fixed the location not updating after a GPS fix (thanks to @Soham-Rao for the contribution)
- Flashlight: fixed the notification staying up after Android closed the app
- Backup: a failed backup now shows an error instead of reporting success, and incomplete backup files are deleted
- Backup: fixed restoring large backups
- Altitude: calibrating from the GPS shows a message instead of using a wrong elevation when the GPS has no elevation
- Packing lists: fixed fractional weights being lost when editing items
- Triangulate: fixed triangulating locations that are close together
- Ruler: corrected the calibration instructions
- QR code scanner and magnifier: fixed the camera permission prompt repeating
- Weather: fixed duplicate daily forecasts after midnight
- Backtrack: fixed speed not updating across recordings
- Paths: fixed losing Backtrack points when merging paths
- Astronomy: fixed solar eclipse times being off by several minutes when the sun is low
- Map: fixed a crash when opening Layers twice
- Elevation model: keep the installed model if an import fails
- Offline maps: keep photo map measurements after closing Layers or returning to the screen (thanks to @happyx94 for the contribution)
- White noise: fixed playback restarting after the sleep timer ended
- Water boil timer: keep the original end time when the service restarts
- Backup: fixed valid backups being rejected because of the app version file
- Backup: preserve existing data when a restore fails
- Astronomy: fixed sunset and sunrise alerts being late when the event is after midnight (thanks to @Soham-Rao for the contribution)
- Beacons: fixed geo links and QR codes that put the place in the search query creating a beacon at 0, 0 with no name (thanks to @Soham-Rao for the contribution)
- Night theme: dialogs, bottom sheets, pickers, and menus are now red (thanks to @Soham-Rao for the contribution)
- Paths: fixed running out of memory when exporting long paths (thanks to @Soham-Rao for the contribution)
- Climate: fixed a crash when entering an extremely large negative elevation (thanks to @happyx94 for the contribution)
- Altimeter: clearing the sea level pressure during calibration no longer breaks the barometric altitude (thanks to @happyx94 for the contribution)
- Map: fixed lines disappearing at screen edges, lines and areas jumping while panning when zoomed out, and line labels moving around while panning
- Climate: fixed jumps in the estimated daily temperature
- Battery: fixed the deep sleep percentage going above 100%
- Safe mode: no longer turns on when you close the app yourself
- Astronomy: fixed missing or inaccurate sun and moon rise, set, and daylight times, especially near midnight and in polar regions
- Compass: fixed incorrect readings at some device orientations
- Camera: fixed the field of view, which improves alignment in augmented reality and the sighting compass
- Camera: fixed a crash when the camera can't be opened
- Offline maps: fixed importing some geospatial PDF maps
- Paths and Beacons: fixed times with a UTC offset being lost when importing GPX files
- Exports: fixed corrupted files when saving over an existing file
- QR codes: fixed characters such as non-Latin text not being encoded
- Tides: fixed wrong water levels for tides estimated from a lunitidal interval
- Location: fixed some MGRS and OSGB coordinates being read or shown incorrectly
- Climate: fixed insect activity dates and the dry season of some climates
