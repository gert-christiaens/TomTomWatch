package net.studioblueplanet.merge;

/**
 * Everything recorded at one second. A value that was not recorded is null.
 */
public class Sample
{
    public final long   time;           // epoch seconds, UTC
    public Double       latitude;
    public Double       longitude;
    public Double       elevation;      // metres
    public Double       distance;       // cumulative, metres
    public Integer      heartRate;      // beats per minute
    public Integer      cadence;        // per minute
    public Integer      power;          // watts
    public Integer      temperature;    // degrees Celsius

    public Sample(long time)
    {
        this.time=time;
    }
}
