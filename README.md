# TomTomWatch

## Introduction
Tool for exporting GPS files from TomTom Sports Watches

This project started from the original [TomTomWatch](https://github.com/scubajorgen/TomTomWatch) by Jörgen (scubajorgen), and adds upload to Strava, TCX export for activities without GPS data and merging of two recordings. I don't currently have a webpage for it. The original author's [blog](http://blog.studioblueplanet.net/?page_id=566) has background on the original program. Further down, "I" mostly refers to the original author.

**Download:** compiled versions, when available, are on the [Releases page](https://github.com/gert-christiaens/TomTomWatch/releases) of this project. Otherwise build it from source, see [Building](#building).

TomTomWatch is a tool for downloading GPS tracks from the TomTom Sports watches. It downloads the ttbin files and extracts the raw GPS data.
I also offers track smoothing, when enabled.

It contains a lot of features for maintaining the watch, like
For the more technical users it contains a Debugging menu that offers functions for file manipulation, resetting, rebooting, etc.

## Prerequisites

The software will be tested primarily on **Windows**. On request it can be tested on Linux (Centos). Though the USB4Java lib that is being used should support it, the software will *not* be tested on OS-X.

The software requires a HD display size of a least **1920x1080 pixels**. It may not fit on smaller screens.

## Disclaimer
**Though I have used the software myself for years and I have tested it thorougly, usage might damage your watch. The software was created without help or specifications of TomTom, so it may contain unforseen issues. This particularly holds for the features under the 'Debugging' menu, which should be regaded as experimental.**

When encountering problems don't forget to read the FAQ below.

## Strava upload
The **Strava** button uploads the selected activity to your own Strava account. The first time, your browser opens so you can log in and authorize TomTomWatch.

**User limit:** at the moment at most **10 users** can connect through the shared Strava connection that comes with TomTomWatch. This is a limit set by Strava. Once it is reached, Strava does not let further accounts connect. All other features work without Strava.

### Using your own Strava connection
If you have a Strava subscription, you can set up your own connection, so you do not depend on the shared one:

1. Create an application at [strava.com/settings/api](https://www.strava.com/settings/api) and set *Authorization Callback Domain* to `localhost`.
2. In `tomtomwatch.properties`, set `stravaClientId` and `stravaClientSecret` to the values of your application, and leave `stravaProxyUrl` and `stravaProxyKey` empty.
3. If you connected to Strava before, delete `strava_tokens.properties`.
4. Restart TomTomWatch and press the **Strava** button.

Keep your client secret private.

## Merging two recordings
**Tools > Merge...** combines two GPX or TCX files of the same workout into one new file. No watch needs to be connected. For example:

* your watch and your phone recorded the same outing, and the watch missed a part of it;
* an indoor bike recorded power and your watch recorded heart rate.

1. Choose the **Main file** and the **Second file**. Where both have a value the main file wins, and the merged file keeps the main file's times. If in doubt, use the watch file as main file.
2. Check the **Time shift**. It is added to the times of the second file and is proposed in whole hours, for a device whose clock is an hour or more off. You can type another value (h:mm:ss). Do check it when the window says that more than one shift fits, for instance when one device recorded only a small part of the workout.
3. Press **Merge and save...** and choose TCX or GPX. Use TCX for indoor rides: it keeps points without GPS, and the calories, notes and power figures. GPX needs GPS positions and leaves out points without one. Only GPX keeps the temperature.

Tick **Upload to Strava** to upload the merged file right away. Strava may refuse it as a duplicate if one of the two originals is already there.

Your original files are not changed. Extras that are not training data, such as waypoints, are not copied.

## Building
It uses Maven for building. Use a development environment like Netbeans or Eclipse.

### Notes
- Be sure javac and mvn are in the PATH and JAVA_HOME is set
- Build `mvn -Dmaven.test.skip package`

## Configuring
After building the target directory contains tomtomwatch.properties. In Netbeans you can use this file in the TomTomWatch root directory
during development and debugging.
The file is self-explanatory

## Disclaimer
Use the software at own risk. If not used properly, especially the debugging features, I guess it might brick your watch
(though it never happened to me so far...).

## FAQ

### What do I need to run the software?
You need a Java Runtime Environment or JRE to run the .jar file. Version 8 will do. Download at [java.com](https://www.java.com/download/ie_manual.jsp) or [OpenJDK](https://openjdk.org/). The original author's [blog](https://blog.studioblueplanet.net/software/tomtomwatch) has instructions.

### What do I need for building the software?
You need a Java SDK. Version 8. Download at [java.com](https://www.java.com/download/ie_manual.jsp) or [OpenJDK](https://openjdk.org/).
For building you need Maven. For developing I use Netbeans SDE. But use any SDE you like...

### Does the softare run under Linux?
Yes it does, though I mainly test it on Windows.
On linux the user should have the rights to use the USB port. Also the USB devices should be registered under /etc/udev/rules.d/.
Refer to [ttwach](https://github.com/ryanbinns/ttwatch) for the steps to take or browse the internet for your distro.

### Does the software run on Apple?
I've reports it does. I do not support it, since I don't have Apple stuff.

### When I choose 'Activity summary' I see my tracks, but I cannot download them
If you cannot download tracks, then there are no **track files** on the watch.
They get downloaded _and deleted_ when you connnected to TomTom MySports. The 'Activity Summary' shows the last 10 logged activities from the history files. 'Activity History' shows a summary of logged activities from summary files.
To check: 
1. Go outside
2. Log an activity
3. Connect watch tot TomTomWatch and press 'Download': the track should be downloaded

### My watch gets slow
When you log more and more activities, the watch appears to start responding slowly when starting a new activity. 
Erasing the track files by pressing the 'Erase' button solves the problem. This erases the track files.
Unlike TomTom MySports, TomTomWatch does not automatically erase all tracks when downloaded. You have to do it manually.

### Upload Workout from JSON is greyed out
Upload Workouts from JSON is only supported for a number of types of TomTom watches: it is only supported for watches that I have tested.
Note that it is an _experimental_ feature. Therefore it is under the debugging menu. I can imagine you might damage your watch when you've errors in the JSON.

### What does 'Sync time offset' mean?
The watch synchronizes its time to the GPS satellites. So going outside and starting to log an activity is sufficient to synchronize the clock. However, depending on your time zone or daylight saving period you might want to update the watch accordingly. For this you can use tye 'Sync Time Offset' feature. It takes the offset from your PC and asks you if it should update the watch accordingly. So: go outside, sync the watch and than use this option.

### There is no height value in the GPX files?
TomTom watches do as far as I know not register heigth, apart from the Adventurer.
TomTomWatch can add height to the GPX files by reading the height from a Google service based on the coordinate. See the [original author's blog](https://blog.studioblueplanet.net/software/tomtomwatch).
Set heightService=google and fill in the API key in heightServiceKey in the properties file tomtomwatch.properties.

### The Watch serial number is not shown?
Known issue. Replace the USB driver by 'WinUSB' using the [Zadig tool](https://zadig.akeo.ie/). Only do this for the Watch. Beware that other programs using the watch won't work anymore.

## License
This software is published under the MIT license:

Copyright (c) 2023 Jörgen

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
