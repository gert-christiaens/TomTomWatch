# Merge activities (Tools → Merge)

## Intent
Combine two recordings of one workout (GPX or TCX) into one complete file, and optionally upload it to Strava.

1. Watch and phone record the same outing. The watch may miss part of it; the phone has GPS but no heart rate.
2. Indoor bike and watch record the same ride. The bike has power, the watch has heart rate.

## Goals and non-goals
- Goals: keep all time covered by either file; fill each value from whichever file has it; never change the originals.
- Non-goals: more than two files, trimming or editing, ttbin input, inventing values such as per-point cadence.

## Approaches
1. **Read both files into one common point model, merge, write a new file (chosen).** Testable, handles any GPX/TCX mix. Vendor extras that the model does not know are dropped.
2. Edit the main file's XML in place. Keeps extras, but needs separate GPX and TCX logic and cross-format copying is awkward.
3. Reuse the watch `Activity` classes and writers. They are tied to ttbin and have no power field.

## Window
Menu bar: `File | Tools | Device | ...`, with `Tools → Merge…`. Works without a watch connected.

- Main file, Second file (Browse)
- Time shift for the second file: filled in automatically, editable
- Messages: chosen activity, overlap, corrections made
- Upload to Strava (checkbox), Title, Sport (drop-down, pre-filled)
- Cancel, Merge and save…

## Merge rules
- **Missing values:** heart rate 0 counts as missing.
- **Power scale:** if the mean point power is 90–110 times the file's own lap average, divide by 100 and say so.
- **Several activities in a file:** use the pair of activities that overlaps most.
- **Time shift (whole hours):**
  - Both files have positions: keep 0 if they agree (median distance under 250 m at matching times), else the hour that agrees.
  - Otherwise: keep 0 if at least 90% of the shorter recording is covered, else the hour that covers at least 90%.
  - Nothing fits: keep 0 and warn.
  - Several shifts fit: propose 0 if it fits, else the closest tracks, or without positions the smallest shift, and list them all.
  - A shift of more than 2 hours: say so, the files may be of different workouts.
  - The merged file keeps the main file's times; say so when a shift is applied.
- **Timeline:** every timestamp (whole seconds) of either file.
- **Value at a time:** the main file's value if it has one (interpolated between its samples), else the second file's. No interpolation across a gap longer than twice that file's usual sample step (at least 5 s).
- **Distance:** with positions, recomputed from the merged positions. Without, taken per point if a file has it, else the recorded total spread evenly over that recording's time.
- **Totals:** calories, notes and the device's lap summaries (average and maximum power, average and maximum speed, average and maximum cadence) from the main file, else the second.

## Output
TCX or GPX, chosen in the save dialog. TCX is the default when there is power or there are no positions. GPX is not offered without positions. Points without a position are left out of GPX. GPX carries heart rate and cadence in `gpxtpx:TrackPointExtension` and power in `<power>`.

## Strava
Upload the saved file through the existing Strava path (same login, title and result messages as the Strava button). Sport default: TCX `Biking` becomes Ride, or VirtualRide without positions; `Running` becomes Run; anything else Workout. `stravaSportMap` overrides apply. Strava rejects a duplicate if one of the originals is already uploaded; the existing message shows that.

## Constraints
Java 8, no new libraries, JUnit 4. Test data is small and synthetic; no personal recordings in the repository.
