package net.studioblueplanet.merge;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MergedActivityWriterTest
{
    private static final long T=1_800_000_000L;

    @Rule
    public TemporaryFolder folder=new TemporaryFolder();

    /** Two points: the first with everything, the second without position */
    private static Recording recording()
    {
        Sample full=new Sample(T);
        full.latitude=51.5;
        full.longitude=4.25;
        full.elevation=12.5;
        full.distance=0.0;
        full.heartRate=130;
        full.cadence=80;
        full.power=200;
        full.temperature=18;
        Sample indoor=new Sample(T+10);
        indoor.distance=55.5;
        indoor.heartRate=140;

        Recording recording=new Recording();
        recording.samples.add(full);
        recording.samples.add(indoor);
        recording.sport="Biking";
        recording.calories=42;
        recording.notes="A <ride> & more";
        recording.totalDistance=55.5;
        return recording;
    }

    private Recording reread(byte[] content, String name) throws IOException
    {
        File file=folder.newFile(name);
        Files.write(file.toPath(), content);
        return ActivityFileReader.read(file).get(0);
    }

    @Test
    public void tcxRoundTripsThroughReader() throws IOException
    {
        Recording result=reread(MergedActivityWriter.toTcx(recording(), "test"), "a.tcx");

        assertEquals("Biking", result.sport);
        assertEquals("A <ride> & more", result.notes);
        assertEquals(Integer.valueOf(42), result.calories);
        assertEquals(55.5, result.totalDistance, 0.001);
        assertEquals(200.0, result.averagePower, 0.001);
        assertEquals(2, result.samples.size());
        Sample full=result.samples.get(0);
        assertEquals(T, full.time);
        assertEquals(51.5, full.latitude, 0.0000001);
        assertEquals(4.25, full.longitude, 0.0000001);
        assertEquals(12.5, full.elevation, 0.001);
        assertEquals(Integer.valueOf(130), full.heartRate);
        assertEquals(Integer.valueOf(80), full.cadence);
        assertEquals(Integer.valueOf(200), full.power);
        assertNull(result.samples.get(1).latitude);
        assertEquals(55.5, result.samples.get(1).distance, 0.001);
    }

    @Test
    public void tcxElementOrderFollowsSchema()
    {
        String tcx=new String(MergedActivityWriter.toTcx(recording(), "test"), StandardCharsets.UTF_8);

        assertInOrder(tcx, "<TotalTimeSeconds>", "<DistanceMeters>", "<Calories>", "<AverageHeartRateBpm>",
                           "<MaximumHeartRateBpm>", "<Intensity>", "<TriggerMethod>", "<Track>", "<Notes>");
        String point=tcx.substring(tcx.indexOf("<Trackpoint>"), tcx.indexOf("</Trackpoint>"));
        assertInOrder(point, "<Time>", "<Position>", "<AltitudeMeters>", "<DistanceMeters>", "<HeartRateBpm>",
                             "<Cadence>", "<Extensions>", "<Watts>");
    }

    @Test
    public void writesLapSummariesInSchemaOrder() throws IOException
    {
        Recording recording=recording();
        recording.maximumSpeed=10.9;
        recording.averageSpeed=8.9;
        recording.averageCadence=67;
        recording.maxCadence=78;

        byte[] content=MergedActivityWriter.toTcx(recording, "test");

        String tcx=new String(content, StandardCharsets.UTF_8);
        assertInOrder(tcx, "<DistanceMeters>", "<MaximumSpeed>", "<Calories>", "<Intensity>", "<Cadence>",
                           "<TriggerMethod>", "<Track>", "<AvgSpeed>", "<MaxBikeCadence>", "<AvgWatts>", "<MaxWatts>");
        Recording result=reread(content, "laps.tcx");
        assertEquals(10.9, result.maximumSpeed, 0.001);
        assertEquals(8.9, result.averageSpeed, 0.001);
        assertEquals(Integer.valueOf(67), result.averageCadence);
        assertEquals(Integer.valueOf(78), result.maxCadence);
    }

    @Test
    public void keepsThePowerSummaryTheDeviceReported() throws IOException
    {
        // Points every few seconds miss the peaks the device measured
        Recording recording=recording();
        recording.averagePower=155.0;
        recording.maxPower=242;

        String tcx=new String(MergedActivityWriter.toTcx(recording, "test"), StandardCharsets.UTF_8);

        assertTrue(tcx, tcx.contains("<AvgWatts>155</AvgWatts>"));
        assertTrue(tcx, tcx.contains("<MaxWatts>242</MaxWatts>"));
    }

    private static void assertInOrder(String text, String... parts)
    {
        int previous=-1;
        for (String part : parts)
        {
            int index=text.indexOf(part);
            assertTrue(part+" missing or out of order", index>previous);
            previous=index;
        }
    }

    @Test
    public void gpxRoundTripsAndDropsPointsWithoutPosition() throws IOException
    {
        Recording result=reread(MergedActivityWriter.toGpx(recording(), "test"), "a.gpx");

        assertEquals(1, result.samples.size());
        Sample sample=result.samples.get(0);
        assertEquals("Biking", result.sport);
        assertEquals(51.5, sample.latitude, 0.0000001);
        assertEquals(12.5, sample.elevation, 0.001);
        assertEquals(Integer.valueOf(130), sample.heartRate);
        assertEquals(Integer.valueOf(80), sample.cadence);
        assertEquals(Integer.valueOf(200), sample.power);
        assertEquals(Integer.valueOf(18), sample.temperature);
    }

    @Test
    public void namespacesAreDeclared()
    {
        String tcx=new String(MergedActivityWriter.toTcx(recording(), "test"), StandardCharsets.UTF_8);
        String gpx=new String(MergedActivityWriter.toGpx(recording(), "test"), StandardCharsets.UTF_8);

        assertTrue(tcx.contains("xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\""));
        assertTrue(tcx.contains("<TPX xmlns=\"http://www.garmin.com/xmlschemas/ActivityExtension/v2\">"));
        assertTrue(gpx.contains("xmlns=\"http://www.topografix.com/GPX/1/1\""));
        assertTrue(gpx.contains("xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\""));
    }

    @Test(expected=IllegalArgumentException.class)
    public void gpxRefusedWithoutPositions()
    {
        Recording indoor=recording();
        indoor.samples.remove(0);

        MergedActivityWriter.toGpx(indoor, "test");
    }

    @Test
    public void numbersUseDotsInCommaLocale()
    {
        Locale original=Locale.getDefault();
        try
        {
            Locale.setDefault(Locale.GERMANY);
            String tcx=new String(MergedActivityWriter.toTcx(recording(), "test"), StandardCharsets.UTF_8);
            String gpx=new String(MergedActivityWriter.toGpx(recording(), "test"), StandardCharsets.UTF_8);

            assertTrue(tcx.contains("<DistanceMeters>55.5</DistanceMeters>"));
            assertTrue(tcx.contains("<LatitudeDegrees>51.5000000</LatitudeDegrees>"));
            assertTrue(gpx.contains("lat=\"51.5000000\""));
            assertTrue(gpx.contains("<ele>12.5</ele>"));
        }
        finally
        {
            Locale.setDefault(original);
        }
    }
}
