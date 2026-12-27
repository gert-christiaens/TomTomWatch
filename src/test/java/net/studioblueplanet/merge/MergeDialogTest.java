package net.studioblueplanet.merge;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MergeDialogTest
{
    @Rule
    public TemporaryFolder folder=new TemporaryFolder();

    @Test
    public void refusesOutputThatIsAnInput() throws IOException
    {
        File input=folder.newFile("ride.tcx");
        File samePathWrittenDifferently=new File(folder.getRoot(), "."+File.separator+"ride.tcx");

        assertTrue(MergeDialog.isSameFile(input, samePathWrittenDifferently));
        assertFalse(MergeDialog.isSameFile(input, new File(folder.getRoot(), "ride_merged.tcx")));
    }

    @Test
    public void proposesTcxForPowerOrWithoutPositions()
    {
        Sample outdoor=new Sample(1);
        outdoor.latitude=51.0;
        outdoor.longitude=4.0;
        Recording recording=new Recording();
        recording.samples.add(outdoor);
        assertEquals("gpx", MergeDialog.defaultExtension(recording));

        outdoor.power=100;
        assertEquals("tcx", MergeDialog.defaultExtension(recording));

        outdoor.power=null;
        outdoor.latitude=null;
        outdoor.longitude=null;
        assertEquals("tcx", MergeDialog.defaultExtension(recording));
    }

    @Test
    public void addsTheExtensionWhenItIsNotTyped()
    {
        assertEquals("a.tcx", MergeDialog.withExtension(new File("a"), "tcx").getName());
        assertEquals("a.GPX", MergeDialog.withExtension(new File("a.GPX"), "tcx").getName());
        assertEquals("a.2026.gpx", MergeDialog.withExtension(new File("a.2026"), "gpx").getName());
    }
}
