package net.studioblueplanet.merge;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ActivityFileReaderTest
{
    @Rule
    public TemporaryFolder folder=new TemporaryFolder();

    private static long at(String instant)
    {
        return Instant.parse(instant).getEpochSecond();
    }

    private File file(String name, String content) throws IOException
    {
        File file=folder.newFile(name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test
    public void readsTcxWithPowerAndLapTotals() throws IOException
    {
        String tcx="<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            +"<TrainingCenterDatabase xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\"><Activities>"
            +"<Activity Sport=\"Biking\"><Id>2026-01-01T10:00:00Z</Id><Lap StartTime=\"2026-01-01T10:00:00Z\">"
            +"<TotalTimeSeconds>10</TotalTimeSeconds><DistanceMeters>100.0</DistanceMeters><Calories>50</Calories><Track>"
            +"<Trackpoint><Time>2026-01-01T10:00:00Z</Time>"
            +"<HeartRateBpm><Value>0</Value></HeartRateBpm>"
            +"<Extensions><TPX xmlns=\"http://www.garmin.com/xmlschemas/ActivityExtension/v2\"><Watts>150</Watts></TPX></Extensions></Trackpoint>"
            +"<Trackpoint><Time>2026-01-01T10:00:10Z</Time><HeartRateBpm><Value>120</Value></HeartRateBpm></Trackpoint>"
            +"</Track><Notes>A ride</Notes>"
            +"<Extensions><LX xmlns=\"http://www.garmin.com/xmlschemas/ActivityExtension/v2\"><AvgWatts>155</AvgWatts><MaxWatts>242</MaxWatts></LX></Extensions>"
            +"</Lap></Activity>"
            +"<Activity Sport=\"Running\"><Id>2026-01-02T10:00:00Z</Id><Lap StartTime=\"2026-01-02T10:00:00Z\"><Track>"
            +"<Trackpoint><Time>2026-01-02T10:00:00Z</Time></Trackpoint>"
            +"</Track></Lap></Activity>"
            +"</Activities></TrainingCenterDatabase>";

        List<Recording> recordings=ActivityFileReader.read(file("two.tcx", tcx));

        assertEquals(2, recordings.size());
        Recording ride=recordings.get(0);
        assertEquals("Biking", ride.sport);
        assertEquals("A ride", ride.notes);
        assertEquals(Integer.valueOf(50), ride.calories);
        assertEquals(100.0, ride.totalDistance, 0.001);
        assertEquals(155.0, ride.averagePower, 0.001);
        assertEquals(Integer.valueOf(242), ride.maxPower);
        assertEquals(2, ride.samples.size());
        assertEquals(at("2026-01-01T10:00:00Z"), ride.start());
        assertEquals(at("2026-01-01T10:00:10Z"), ride.end());
        assertNull("heart rate 0 means not measured", ride.samples.get(0).heartRate);
        assertEquals(Integer.valueOf(150), ride.samples.get(0).power);
        assertEquals(Integer.valueOf(120), ride.samples.get(1).heartRate);
        assertNull(ride.samples.get(1).power);
        assertEquals("Running", recordings.get(1).sport);
    }

    @Test
    public void readsLapSummaries() throws IOException
    {
        String lap="<Lap><TotalTimeSeconds>%s</TotalTimeSeconds><MaximumSpeed>%s</MaximumSpeed><Cadence>%s</Cadence>"
            +"<Track><Trackpoint><Time>%s</Time><Cadence>90</Cadence></Trackpoint></Track>"
            +"<Extensions><LX xmlns=\"http://www.garmin.com/xmlschemas/ActivityExtension/v2\">"
            +"<AvgSpeed>%s</AvgSpeed><MaxBikeCadence>%s</MaxBikeCadence></LX></Extensions></Lap>";
        String tcx="<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            +"<TrainingCenterDatabase xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\"><Activities>"
            +"<Activity Sport=\"Biking\"><Id>2026-01-01T10:00:00Z</Id>"
            +String.format(lap, "100", "10.0", "61", "2026-01-01T10:00:00Z", "8.0", "75")
            +String.format(lap, "300", "10.9", "69", "2026-01-01T10:01:40Z", "9.0", "78")
            +"</Activity></Activities></TrainingCenterDatabase>";

        Recording recording=ActivityFileReader.read(file("laps.tcx", tcx)).get(0);

        assertEquals(10.9, recording.maximumSpeed, 0.001);
        assertEquals(Integer.valueOf(67), recording.averageCadence);
        assertEquals(8.75, recording.averageSpeed, 0.001);
        assertEquals(Integer.valueOf(78), recording.maxCadence);
        assertEquals("the point keeps its own cadence", Integer.valueOf(90), recording.samples.get(0).cadence);
    }

    @Test
    public void readsGpxWithGarminExtensions() throws IOException
    {
        String gpx="<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            +"<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\">"
            +"<trk><name>x</name><type>cycling</type><trkseg>"
            +"<trkpt lat=\"51.0000000\" lon=\"4.0000000\"><ele>12.5</ele><time>2026-01-01T10:00:00Z</time>"
            +"<extensions><power>200</power><gpxtpx:TrackPointExtension><gpxtpx:atemp>18</gpxtpx:atemp>"
            +"<gpxtpx:hr>130</gpxtpx:hr><gpxtpx:cad>80</gpxtpx:cad></gpxtpx:TrackPointExtension></extensions></trkpt>"
            +"</trkseg></trk></gpx>";

        Recording recording=ActivityFileReader.read(file("a.gpx", gpx)).get(0);

        Sample sample=recording.samples.get(0);
        assertTrue(recording.hasPositions());
        assertTrue(recording.hasPower());
        assertEquals(51.0, sample.latitude, 0.0000001);
        assertEquals(4.0, sample.longitude, 0.0000001);
        assertEquals(12.5, sample.elevation, 0.001);
        assertEquals(Integer.valueOf(130), sample.heartRate);
        assertEquals(Integer.valueOf(80), sample.cadence);
        assertEquals(Integer.valueOf(200), sample.power);
        assertEquals(Integer.valueOf(18), sample.temperature);
        assertEquals("Biking", recording.sport);
    }

    @Test
    public void readsOffsetAndFractionalTimes() throws IOException
    {
        String gpx="<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><trkseg>"
            +"<trkpt lat=\"51\" lon=\"4\"><time>2026-01-01T11:00:00.500+01:00</time></trkpt>"
            +"<trkpt lat=\"51\" lon=\"4\"><time>2026-01-01T10:00:05</time></trkpt>"
            +"<trkpt lat=\"51\" lon=\"4\"></trkpt>"
            +"</trkseg></trk></gpx>";

        Recording recording=ActivityFileReader.read(file("b.gpx", gpx)).get(0);

        assertEquals(2, recording.samples.size());
        assertEquals(at("2026-01-01T10:00:00Z"), recording.start());
        assertEquals(at("2026-01-01T10:00:05Z"), recording.end());
    }

    @Test
    public void rejectsNonXmlFile() throws IOException
    {
        assertRejected(file("c.gpx", "this is not xml"));
    }

    @Test
    public void rejectsFileWithoutTimedPoints() throws IOException
    {
        assertRejected(file("route.gpx", "<gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\">"
                                        +"<rte><rtept lat=\"51\" lon=\"4\"/></rte></gpx>"));
    }

    private void assertRejected(File file)
    {
        try
        {
            ActivityFileReader.read(file);
            fail("expected an IOException");
        }
        catch (IOException e)
        {
            assertNotNull(e.getMessage());
            assertTrue("the message names the file", e.getMessage().contains(file.getName()));
        }
    }
}
