package net.studioblueplanet.merge;

import java.util.ArrayList;
import java.util.List;

/**
 * One activity as recorded by one device, or the result of merging two.
 * Samples are sorted by time, at most one per second.
 */
public class Recording
{
    public final List<Sample>   samples=new ArrayList<>();
    public String               sport;          // "Biking", "Running", "Other" or null
    public String               notes;
    public Integer              calories;
    public Double               totalDistance;  // metres, as reported by the device
    public Double               averagePower;   // watts, as reported by the device

    public boolean hasPositions()
    {
        return samples.stream().anyMatch(sample -> sample.latitude!=null && sample.longitude!=null);
    }

    public boolean hasPower()
    {
        return samples.stream().anyMatch(sample -> sample.power!=null);
    }

    public long start()
    {
        return samples.get(0).time;
    }

    public long end()
    {
        return samples.get(samples.size()-1).time;
    }
}
