package net.studioblueplanet.merge;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.LongFunction;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class ActivityMergerTest
{
    private static final long T=1_800_000_000L;
    private static final long HOUR=3600;

    /** A recording with a sample every step seconds from start up to and including end */
    private static Recording recording(long start, long end, long step, LongFunction<Sample> sample)
    {
        Recording recording=new Recording();
        for (long time=start; time<=end; time+=step)
        {
            recording.samples.add(sample.apply(time));
        }
        return recording;
    }

    private static Sample heartRate(long time, int heartRate)
    {
        Sample sample=new Sample(time);
        sample.heartRate=heartRate;
        return sample;
    }

    private static Sample power(long time, int power)
    {
        Sample sample=new Sample(time);
        sample.power=power;
        return sample;
    }

    /** A point moving north at about 1.1 m per second; the position depends only on the time */
    private static Sample position(long time)
    {
        Sample sample=new Sample(time);
        sample.latitude =51.0+(time-T)*0.00001;
        sample.longitude=4.0;
        return sample;
    }

    private static Sample at(Recording recording, long time)
    {
        return recording.samples.stream().filter(sample -> sample.time==time).findFirst().orElse(null);
    }

    @Test
    public void correctsPowerHundredTimesTooLarge()
    {
        Recording bike=recording(T, T+100, 10, time -> power(time, 16122));
        bike.averagePower=155.0;

        assertTrue(ActivityMerger.correctPowerScale(bike));
        assertEquals(Integer.valueOf(161), bike.samples.get(0).power);
    }

    @Test
    public void leavesNormalPower()
    {
        Recording bike=recording(T, T+100, 10, time -> power(time, 161));
        bike.averagePower=155.0;

        assertFalse(ActivityMerger.correctPowerScale(bike));
        assertEquals(Integer.valueOf(161), bike.samples.get(0).power);
    }

    @Test
    public void shiftsBikeByOneHour()
    {
        Recording watch=recording(T, T+6600, 1, time -> heartRate(time, 120));
        Recording bike =recording(T+HOUR+300, T+HOUR+6600, 10, time -> power(time, 150));

        assertEquals(Long.valueOf(-HOUR), ActivityMerger.findShift(watch, bike));
    }

    @Test
    public void keepsZeroForPositionedFilesThatAgree()
    {
        // The watch stopped early, the phone started later: a one hour shift would cover more time
        Recording watch=recording(T, T+1800, 1, ActivityMergerTest::position);
        Recording phone=recording(T+1200, T+5400, 5, ActivityMergerTest::position);

        assertEquals(Long.valueOf(0), ActivityMerger.findShift(watch, phone));
    }

    @Test
    public void noShiftFitsForDifferentDays()
    {
        Recording first =recording(T, T+600, 1, time -> heartRate(time, 120));
        Recording second=recording(T+3*86400, T+3*86400+600, 10, time -> power(time, 150));

        assertNull(ActivityMerger.findShift(first, second));

        ActivityMerger.Selection selection=ActivityMerger.prepare(Collections.singletonList(first),
                                                                  Collections.singletonList(second));
        assertEquals(0, selection.shiftSeconds);
        assertTrue(String.join(" ", selection.notes).contains("do not overlap"));
    }

    @Test
    public void picksOverlappingActivity()
    {
        Recording watch=recording(T, T+600, 1, time -> heartRate(time, 120));
        Recording test =recording(T-10*86400, T-10*86400+20, 10, time -> power(time, 50));
        Recording ride =recording(T, T+600, 10, time -> power(time, 150));

        ActivityMerger.Selection selection=ActivityMerger.prepare(Collections.singletonList(watch),
                                                                  Arrays.asList(test, ride));

        assertSame(watch, selection.main);
        assertSame(ride, selection.second);
    }

    private static final String SEVERAL ="More than one time shift fits";
    private static final String UNUSUAL ="same workout";
    private static final String CLOCK   ="times of the main file";

    private static ActivityMerger.Selection prepare(Recording main, Recording second)
    {
        return ActivityMerger.prepare(Collections.singletonList(main), Collections.singletonList(second));
    }

    @Test
    public void proposesTheSmallestShiftAndSaysWhenSeveralFit()
    {
        // The watch stopped early. The bike's clock is one hour ahead, but two hours covers even more
        Recording watch=recording(T, T+3000, 1, time -> heartRate(time, 120));
        Recording bike =recording(T+HOUR+290, T+HOUR+6590, 10, time -> power(time, 150));

        ActivityMerger.Selection selection=prepare(watch, bike);

        assertEquals(-HOUR, selection.shiftSeconds);
        String notes=String.join(" ", selection.notes);
        assertTrue(notes, notes.contains(SEVERAL));
        assertTrue(notes, notes.contains("-2:00:00"));
    }

    @Test
    public void saysWhenNoShiftAndAShiftBothFit()
    {
        // The watch only caught the last part, so it falls inside the bike file either way
        Recording watch=recording(T+4190, T+6590, 1, time -> heartRate(time, 120));
        Recording bike =recording(T+HOUR+290, T+HOUR+6590, 10, time -> power(time, 150));

        ActivityMerger.Selection selection=prepare(watch, bike);

        assertEquals(0, selection.shiftSeconds);
        String notes=String.join(" ", selection.notes);
        assertTrue(notes, notes.contains(SEVERAL));
        assertTrue(notes, notes.contains("-1:00:00"));
    }

    @Test
    public void saysWhenTheShiftIsUnusuallyLarge()
    {
        Recording evening=recording(T, T+HOUR, 1, time -> heartRate(time, 120));
        Recording morning=recording(T+11*HOUR, T+12*HOUR, 10, time -> power(time, 150));

        ActivityMerger.Selection selection=prepare(evening, morning);

        assertEquals(-11*HOUR, selection.shiftSeconds);
        String notes=String.join(" ", selection.notes);
        assertTrue(notes, notes.contains(UNUSUAL));
    }

    @Test
    public void saysWhichClockIsKeptWhenShifting()
    {
        Recording watch  =recording(T, T+6600, 1, time -> heartRate(time, 120));
        Recording shifted=recording(T+HOUR+300, T+HOUR+6600, 10, time -> power(time, 150));
        Recording agreed =recording(T+300, T+6600, 10, time -> power(time, 150));

        String withShift   =String.join(" ", prepare(watch, shifted).notes);
        String withoutShift=String.join(" ", prepare(watch, agreed).notes);

        assertTrue(withShift, withShift.contains(CLOCK));
        assertFalse(withShift, withShift.contains(SEVERAL));
        assertFalse(withShift, withShift.contains(UNUSUAL));
        assertFalse(withoutShift, withoutShift.contains(CLOCK));
    }

    @Test
    public void takesLapSummariesFromMainElseSecond()
    {
        Recording watch=recording(T, T+20, 10, time -> heartRate(time, 120));
        watch.maximumSpeed=5.0;
        Recording bike=recording(T, T+20, 10, time -> power(time, 150));
        bike.maximumSpeed=10.9;
        bike.averageSpeed=8.9;
        bike.averageCadence=67;
        bike.maxCadence=78;
        bike.averagePower=155.0;
        bike.maxPower=242;

        Recording merged=ActivityMerger.merge(watch, bike, 0);

        assertEquals(5.0, merged.maximumSpeed, 0.001);
        assertEquals(8.9, merged.averageSpeed, 0.001);
        assertEquals(Integer.valueOf(67), merged.averageCadence);
        assertEquals(Integer.valueOf(78), merged.maxCadence);
        assertEquals(155.0, merged.averagePower, 0.001);
        assertEquals(Integer.valueOf(242), merged.maxPower);
    }

    @Test
    public void mainWinsSecondFillsGaps()
    {
        Recording watch=recording(T, T+20, 10, time -> heartRate(time, 120));
        watch.sport="Biking";
        Recording bike=recording(T, T+20, 10, time ->
        {
            Sample sample=power(time, 150);
            sample.heartRate=99;
            return sample;
        });
        bike.calories=300;
        bike.notes="bike";

        Recording merged=ActivityMerger.merge(watch, bike, 0);

        assertEquals(Integer.valueOf(120), at(merged, T+10).heartRate);
        assertEquals(Integer.valueOf(150), at(merged, T+10).power);
        assertEquals("Biking", merged.sport);
        assertEquals(Integer.valueOf(300), merged.calories);
        assertEquals("bike", merged.notes);
    }

    @Test
    public void keepsTimeCoveredByEitherFile()
    {
        Recording watch=recording(T, T+60, 1, time ->
        {
            Sample sample=position(time);
            sample.heartRate=130;
            return sample;
        });
        Recording phone=recording(T+30, T+120, 1, ActivityMergerTest::position);

        Recording merged=ActivityMerger.merge(watch, phone, 0);

        assertEquals(T, merged.start());
        assertEquals(T+120, merged.end());
        assertEquals(121, merged.samples.size());
        assertNull("no heart rate where only the phone recorded", at(merged, T+90).heartRate);
        assertTrue(at(merged, T+90).latitude>at(merged, T+60).latitude);
    }

    @Test
    public void interpolatesSlowSamplesButNotAcrossLongGaps()
    {
        Recording watch=recording(T, T+100, 1, time -> heartRate(time, 120));
        Recording bike=recording(T, T+20, 10, time -> power(time, (int)(100+(time-T))));
        bike.samples.add(power(T+60, 200));

        Recording merged=ActivityMerger.merge(watch, bike, 0);

        assertEquals(Integer.valueOf(105), at(merged, T+5).power);
        assertEquals(Integer.valueOf(115), at(merged, T+15).power);
        assertNull("40 s without a bike sample", at(merged, T+40).power);
        assertNull("after the last bike sample", at(merged, T+80).power);
    }

    @Test
    public void appliesTheShiftToTheSecondRecording()
    {
        Recording watch=recording(T, T+20, 1, time -> heartRate(time, 120));
        Recording bike =recording(T+HOUR, T+HOUR+20, 10, time -> power(time, 150));

        Recording merged=ActivityMerger.merge(watch, bike, -HOUR);

        assertEquals(T+20, merged.end());
        assertEquals(Integer.valueOf(150), at(merged, T+10).power);
    }

    @Test
    public void distanceFromPositions()
    {
        Recording watch=recording(T, T+100, 1, ActivityMergerTest::position);
        watch.totalDistance=5.0;

        Recording merged=ActivityMerger.merge(watch, recording(T, T+100, 1, ActivityMergerTest::position), 0);

        assertEquals(0.0, at(merged, T).distance, 0.001);
        assertEquals(111.2, at(merged, T+100).distance, 0.5);
        assertEquals(111.2, merged.totalDistance, 0.5);
    }

    @Test
    public void spreadsTotalDistanceWhenNoPositions()
    {
        Recording watch=recording(T, T+200, 1, time ->
        {
            Sample sample=heartRate(time, 120);
            sample.distance=0.0;            // the watch writes zeros indoors
            return sample;
        });
        Recording bike=recording(T+100, T+200, 10, time -> power(time, 150));
        bike.totalDistance=1000.0;

        Recording merged=ActivityMerger.merge(watch, bike, 0);

        assertEquals(0.0, at(merged, T+50).distance, 0.001);
        assertEquals(500.0, at(merged, T+150).distance, 0.001);
        assertEquals(1000.0, at(merged, T+200).distance, 0.001);
        assertEquals(1000.0, merged.totalDistance, 0.001);
    }

    @Test
    public void formatsAndParsesShift()
    {
        assertEquals("-1:00:00", ActivityMerger.formatShift(-3600));
        assertEquals("0:00:00", ActivityMerger.formatShift(0));
        assertEquals("1:02:03", ActivityMerger.formatShift(3723));
        assertEquals(-3600, ActivityMerger.parseShift("-1:00:00"));
        assertEquals(3723, ActivityMerger.parseShift("+1:02:03"));
        assertEquals(-90, ActivityMerger.parseShift("-0:01:30"));
        assertEquals(0, ActivityMerger.parseShift(" 0 "));
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsUnreadableShift()
    {
        ActivityMerger.parseShift("an hour");
    }
}
