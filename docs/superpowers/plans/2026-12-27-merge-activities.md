# Merge Activities Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tools → Merge combines two GPX/TCX recordings into one file and can upload it to Strava.

**Architecture:** A new package `net.studioblueplanet.merge` reads both files into a common model, merges them and writes TCX or GPX. A hand-coded Swing dialog drives it. Upload reuses the existing Strava path in `CommunicationProcess`.

**Tech Stack:** Java 8, DOM XML, JUnit 4. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-27-merge-activities-design.md`

## Global Constraints
- Java 8 APIs only; no new dependencies.
- Heart rate 0 counts as missing. Input files are never written to.
- All numbers in output files are formatted with `Locale.ROOT`.
- Test data is synthetic XML built in the test; no personal recordings are committed.
- Tests run with `JAVA_HOME=C:\Java\openjdk-8-x64`. Known failures before this work: `GpxWriterTest.testWriteTrackToFile`, `TcxWriterTest.testWriteTrackToFile`.

## Review Focus
- A file that is not XML, or has no timed track points (a route GPX): clear message, no crash. (Task 1)
- Times with an offset or fraction (`2026-01-01T11:00:00.500+01:00`): read as the right UTC second. (Task 1)
- A comma-decimal locale (Belgian/Dutch Windows): output still uses dots. (Task 3)
- Recordings from different days: warned, not silently shifted. (Task 2)
- Saving over one of the two inputs: refused. (Task 5)

---

### Task 1: Model and reader
**Files:** Create `src/main/java/net/studioblueplanet/merge/{Sample,Recording,ActivityFileReader}.java`; Test `src/test/java/net/studioblueplanet/merge/ActivityFileReaderTest.java`

**Produces:**
- `Sample { long time /* epoch s, UTC */; Double latitude, longitude, elevation, distance /* cumulative m */; Integer heartRate, cadence, power, temperature; Sample(long time) }` public fields
- `Recording { List<Sample> samples; String sport, notes; Integer calories; Double totalDistance, averagePower; boolean hasPositions(); boolean hasPower(); long start(); long end(); }`
- `static List<Recording> ActivityFileReader.read(File file) throws IOException` — one Recording per TCX `Activity` or GPX `trk`; samples sorted by time, one per second.

- [ ] Write tests: `readsTcxWithPowerAndLapTotals` (watts, lap DistanceMeters, Calories, AvgWatts, HR 0 → null, two activities → two recordings), `readsGpxWithGarminExtensions` (lat, lon, ele, hr, cad, power), `readsOffsetAndFractionalTimes`, `rejectsNonXmlFile`, `rejectsFileWithoutTimedPoints` (both `IOException`).
- [ ] Run, see them fail to compile.
- [ ] Implement. Match elements by local name; refuse DOCTYPE; parse times with `OffsetDateTime`, falling back to `LocalDateTime` as UTC.
- [ ] Run, see them pass. Commit.

### Task 2: Merger
**Files:** Create `merge/ActivityMerger.java`; Test `merge/ActivityMergerTest.java`

**Consumes:** `Recording`, `Sample`; `ToolBox.distance(lat1, lon1, lat2, lon2)` (km).

**Produces:**
- `static boolean correctPowerScale(Recording r)` — divide by 100 when mean power / `averagePower` is within 90–110.
- `static Long findShift(Recording main, Recording second)` — seconds to add to second; `null` when nothing fits.
- `static Selection prepare(List<Recording> main, List<Recording> second)` with `Selection { Recording main, second; long shiftSeconds; List<String> notes; }`; corrects power, picks the pair with most overlap.
- `static Recording merge(Recording main, Recording second, long shiftSeconds)`
- `static String formatShift(long seconds)` (`-1:00:00`), `static long parseShift(String text)` (`IllegalArgumentException` when unreadable).

- [ ] Write tests: `correctsPowerHundredTimesTooLarge`, `leavesNormalPower`, `shiftsBikeByOneHour` (indoor, partial overlap at 0), `keepsZeroForPositionedFilesThatAgree` (watch stopped early, phone started later), `noShiftFitsForDifferentDays` (null; `prepare` adds a note containing "do not overlap"), `picksOverlappingActivity`, `mainWinsSecondFillsGaps`, `keepsTimeCoveredByEitherFile`, `interpolatesSlowSamplesButNotAcrossLongGaps` (step 10 s, max gap 20 s), `distanceFromPositions`, `spreadsTotalDistanceWhenNoPositions`, `formatsAndParsesShift`.
- [ ] Run, see them fail.
- [ ] Implement per the spec's merge rules. Max gap = `max(5, 2 * median step)`. Positioned files agree when the median distance is under 250 m over at least 5 matching seconds. Coverage = overlap / shorter duration, threshold 0.9. Hours tried: ±14. Per-point distance that is all zero counts as absent.
- [ ] Run, see them pass. Commit.

### Task 3: Writer
**Files:** Create `merge/MergedActivityWriter.java`; Test `merge/MergedActivityWriterTest.java`

**Produces:** `static byte[] toTcx(Recording r, String creator)`, `static byte[] toGpx(Recording r, String creator)` (UTF-8; `toGpx` throws `IllegalArgumentException` without positions).

- [ ] Write tests: `tcxRoundTripsThroughReader`, `tcxElementOrderFollowsSchema`, `gpxRoundTripsAndDropsPointsWithoutPosition`, `gpxRefusedWithoutPositions`, `numbersUseDotsInCommaLocale` (default locale `Locale.GERMANY`, restored afterwards).
- [ ] Run, fail. Implement (TCX trackpoint order: Time, Position, AltitudeMeters, DistanceMeters, HeartRateBpm, Cadence, Extensions/TPX/Watts). Run, pass. Commit.

### Task 4: Sport default and Strava upload of a file
**Files:** Create `merge/MergeSport.java`; Modify `tomtomwatch/CommunicationProcess.java`; Test `merge/MergeSportTest.java`

**Produces:**
- `static String MergeSport.stravaSport(Recording r)` using `StravaSportMapper` keys `cycling`, `indoorcycling`, `running`, else `Workout`.
- `public void CommunicationProcess.requestStravaFileUpload(byte[] data, String dataType, String title, String sportType)`

- [ ] Write tests: `outdoorRide`, `indoorRide`, `run`, `unknownIsWorkout`. Fail, implement, pass.
- [ ] Move upload, sport update and result handling of `uploadActivityToStrava` into `private void sendToStrava(byte[], String, String, String)`; both paths call it. Run the full suite. Commit.

### Task 5: Dialog and menu
**Files:** Create `merge/MergeDialog.java`; Modify `tomtomwatch/TomTomWatchView.java` and `TomTomWatchView.form`; Test `merge/MergeDialogTest.java`

**Consumes:** everything above.
**Produces:** `MergeDialog(Frame parent, Uploader uploader)` with `interface Uploader { void upload(byte[] data, String dataType, String title, String sportType); }`; `static boolean isSameFile(File a, File b)`.

- [ ] Write test `refusesOutputThatIsAnInput` for `isSameFile` (same path written two ways → true; other file → false). Fail, implement, pass.
- [ ] Build the dialog as in the spec's Window section. Add `jMenuTools` ("Tools") with `jMenuItemMerge` ("Merge…") between File and Device in both `initComponents` and the `.form`.
- [ ] Run the full suite and `package`. Launch the jar and check the menu and dialog. Commit.
