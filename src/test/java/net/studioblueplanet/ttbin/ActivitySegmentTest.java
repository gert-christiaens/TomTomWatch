package net.studioblueplanet.ttbin;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ActivitySegmentTest
{
    /**
     * A heart rate reading without a GPS fix is stored as a record of its own,
     * which has no cycle count. It must not change the total number of cycles.
     */
    @Test
    public void testGetCycles_ignoresRecordsWithoutCycleCount()
    {
        ActivitySegment segment=new ActivitySegment();

        ActivityRecord gpsRecord=new ActivityRecord();
        gpsRecord.setUtcTime(1000);
        gpsRecord.setCycles(3);
        segment.addRecord(gpsRecord);

        ActivityRecord heartRateOnlyRecord=new ActivityRecord();
        heartRateOnlyRecord.setUtcTime(1001);
        heartRateOnlyRecord.setHeartRate(1001, 120);
        segment.addRecord(heartRateOnlyRecord);

        assertEquals(3, segment.getCycles());
    }
}
