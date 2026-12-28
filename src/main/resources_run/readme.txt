TOMTOMWATCH

GETTING STARTED RIGHT AWAY
1. Download the latest compiled version from https://github.com/gert-christiaens/TomTomWatch/releases
   (if none is listed there, see COMPILING AND RUNNING below)
2. makeworkingdirs.bat
3. java -jar TomTomWatch.jar


INTRODUCTION
TomTomWatch is a utility for downloading GPS logged tracks with the TomTom Adventurer 
sports watch (the RUnner, SPark and Multisports should also be supported, though I did not test).

This project started from the original TomTomWatch by Jörgen (scubajorgen),
https://github.com/scubajorgen/TomTomWatch, and adds upload to Strava, TCX export for
activities without GPS data and merging of two recordings. I don't currently have a webpage for it. The original
author's blog, http://blog.studioblueplanet.net/?page_id=566, has background on the
original program. Where this file says "I did not test", that is the original author.


STRAVA UPLOAD
The Strava button uploads the selected activity to your own Strava account. The first
time, your browser opens so you can log in and authorize TomTomWatch.
USER LIMIT: at the moment at most 10 users can connect through the shared Strava
connection that comes with TomTomWatch. This is a limit set by Strava. Once it is
reached, Strava does not let further accounts connect. All other features work
without Strava.

USING YOUR OWN STRAVA CONNECTION
If you have a Strava subscription, you can set up your own connection, so you do not
depend on the shared one:
1. Create an application at https://www.strava.com/settings/api and set
   "Authorization Callback Domain" to localhost.
2. In tomtomwatch.properties, set stravaClientId and stravaClientSecret to the values
   of your application, and leave stravaProxyUrl and stravaProxyKey empty.
3. If you connected to Strava before, delete strava_tokens.properties.
4. Restart TomTomWatch and press the Strava button.
Keep your client secret private.


MERGING TWO RECORDINGS
Tools > Merge... combines two GPX or TCX files of the same workout into one new file.
No watch needs to be connected. For example your watch missed a part of an outing that
your phone did record, or an indoor bike recorded power and your watch heart rate.
1. Choose the Main file and the Second file. Where both have a value the main file wins,
   and the merged file keeps the main file's times. If in doubt, use the watch file as
   main file.
2. Check the Time shift. It is added to the times of the second file and is proposed in
   whole hours, for a device whose clock is an hour or more off. You can type another
   value (h:mm:ss). Do check it when the window says that more than one shift fits, for
   instance when one device recorded only a small part of the workout.
3. Press "Merge and save..." and choose TCX or GPX. Use TCX for indoor rides: it keeps
   points without GPS, and the calories, notes and power figures. GPX needs GPS positions
   and leaves out points without one. Only GPX keeps the temperature.
Tick "Upload to Strava" to upload the merged file right away. Strava may refuse it as a
duplicate if one of the two originals is already there.
Your original files are not changed. Extras that are not training data, such as
waypoints, are not copied.


COMPILING AND RUNNING
1. Download the source from https://github.com/gert-christiaens/TomTomWatch
2. Use Maven to compile.
3. Go to the target directory
4. Run makeworkingdirs.bat or adapt tomtomwatch.properties
5. Run the jar: java -jar TomTomWatch.jar


TomTomWatch needs a number of working directories. These are defined in tomtomwatch.properties
/gpx            To store the gpx files
/ttbin          To store the raw ttbin files. You can use the same dir as TomTom MySports, c:\users\[user]\TomTOm Sports
/routes         To fetch route gpx file from
/files          To store downloaded files - debugging only
/simultation    To store a simulation set and run a simulation - debugging only

The tomtomwatch.properties that ends up in the build software comes form /TomTomWatch/src/main/resources_run.
However, when building and running the software from Netbeans, the software expects a version in the root /TomTomWatch.
So here a version is placed that can be used during development.
