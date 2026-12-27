package net.studioblueplanet.merge;

import net.studioblueplanet.settings.ConfigSettings;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MergeSportTest
{
    /**
     * The settings are loaded once per test run, so use the same file as the
     * other tests; ConfigSettingsTest relies on it.
     */
    @BeforeClass
    public static void useTestSettings()
    {
        ConfigSettings.setPropertiesFile("src/test/resources/tomtomwatch.properties");
    }

    private static Recording recording(String sport, boolean positions)
    {
        Sample sample=new Sample(1_800_000_000L);
        if (positions)
        {
            sample.latitude=51.0;
            sample.longitude=4.0;
        }
        Recording recording=new Recording();
        recording.sport=sport;
        recording.samples.add(sample);
        return recording;
    }

    @Test
    public void outdoorRide()
    {
        assertEquals("Ride", MergeSport.stravaSport(recording("Biking", true)));
    }

    @Test
    public void indoorRide()
    {
        assertEquals("VirtualRide", MergeSport.stravaSport(recording("Biking", false)));
    }

    @Test
    public void run()
    {
        assertEquals("Run", MergeSport.stravaSport(recording("Running", true)));
    }

    @Test
    public void unknownIsWorkout()
    {
        assertEquals("Workout", MergeSport.stravaSport(recording("Other", true)));
        assertEquals("Workout", MergeSport.stravaSport(recording(null, false)));
    }
}
