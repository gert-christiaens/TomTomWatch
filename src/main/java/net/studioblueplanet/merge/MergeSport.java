package net.studioblueplanet.merge;

import net.studioblueplanet.strava.StravaSportMapper;

/**
 * Proposes the Strava sport for a merged recording.
 */
public final class MergeSport
{
    private MergeSport()
    {
    }

    /**
     * @param recording The merged recording
     * @return The Strava sport_type; the user's stravaSportMap overrides apply
     */
    public static String stravaSport(Recording recording)
    {
        String activity="other";
        if ("Biking".equals(recording.sport))
        {
            activity=recording.hasPositions() ? "cycling" : "indoorcycling";
        }
        else if ("Running".equals(recording.sport))
        {
            activity="running";
        }
        return StravaSportMapper.getInstance().toSportType(activity);
    }
}
