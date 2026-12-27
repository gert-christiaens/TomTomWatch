package net.studioblueplanet.merge;

import net.studioblueplanet.generics.ToolBox;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Merges two recordings of the same workout. The main recording wins where
 * both have a value; the second one fills in what is missing.
 */
public final class ActivityMerger
{
    private static final int        MAX_SHIFT_HOURS     =14;
    private static final long       USUAL_SHIFT         =2*3600;
    private static final double     AGREEING_METRES     =250;
    private static final int        MIN_COMMON_SECONDS  =5;
    private static final double     COVERAGE            =0.9;
    private static final long       MIN_MAX_GAP         =5;
    private static final Pattern    SHIFT               =Pattern.compile("\\s*([+-])?(?:(\\d+):([0-5]?\\d):([0-5]?\\d)|0)\\s*");

    /** The pair of activities to merge and how to line them up */
    public static final class Selection
    {
        public final Recording      main;
        public final Recording      second;
        public final long           shiftSeconds;   // to add to the second recording
        public final List<String>   notes=new ArrayList<>();

        private Selection(Recording main, Recording second, long shiftSeconds)
        {
            this.main           =main;
            this.second         =second;
            this.shiftSeconds   =shiftSeconds;
        }
    }

    private ActivityMerger()
    {
    }

    /**
     * Some bikes write power 100 times too large. This is detected by comparing
     * the points with the average the same file reports for the activity.
     * @param recording The recording to correct
     * @return True if the power values have been divided by 100
     */
    public static boolean correctPowerScale(Recording recording)
    {
        if (recording.averagePower==null || recording.averagePower<=0)
        {
            return false;
        }
        double mean=recording.samples.stream().filter(sample -> sample.power!=null)
                                     .mapToInt(sample -> sample.power).average().orElse(0);
        double ratio=mean/recording.averagePower;
        if (ratio<90 || ratio>110)
        {
            return false;
        }
        for (Sample sample : recording.samples)
        {
            if (sample.power!=null)
            {
                sample.power=(int)Math.round(sample.power/100.0);
            }
        }
        return true;
    }

    /**
     * Determines how many whole hours the clock of the second recording is off.
     * @return The seconds to add to the second recording, or null if nothing fits
     */
    public static Long findShift(Recording main, Recording second)
    {
        List<Long> shifts=fittingShifts(main, second);
        return shifts.isEmpty() ? null : shifts.get(0);
    }

    /**
     * Every whole hour shift that lines up the recordings, the one to propose
     * first. No shift is preferred when it fits. Otherwise, with positions the
     * closest tracks come first; without, the smallest shift, because a short
     * recording fits several hours of a long one.
     */
    private static List<Long> fittingShifts(Recording main, Recording second)
    {
        boolean             positions   =main.hasPositions() && second.hasPositions();
        List<Long>          shifts      =new ArrayList<>();
        Map<Long, Double>   apart       =new HashMap<>();
        for (int hours=0; hours<=MAX_SHIFT_HOURS; hours++)
        {
            for (long shift : hours==0 ? new long[] {0} : new long[] {-3600L*hours, 3600L*hours})
            {
                if (positions)
                {
                    Double metres=medianMetresApart(main, second, shift);
                    if (metres!=null && metres<AGREEING_METRES)
                    {
                        shifts.add(shift);
                        apart.put(shift, metres);
                    }
                }
                else if (coverage(main, second, shift)>=COVERAGE)
                {
                    shifts.add(shift);
                }
            }
        }
        if (positions)
        {
            shifts.sort(Comparator.comparingDouble(shift -> shift==0 ? -1 : apart.get(shift)));
        }
        return shifts;
    }

    /**
     * Picks the activities to merge from the two files and proposes a time shift.
     * @param mainRecordings Activities in the main file
     * @param secondRecordings Activities in the second file
     * @return The selection, with notes to show to the user
     */
    public static Selection prepare(List<Recording> mainRecordings, List<Recording> secondRecordings)
    {
        List<Recording> corrected=new ArrayList<>();
        for (Recording recording : mainRecordings)
        {
            if (correctPowerScale(recording))
            {
                corrected.add(recording);
            }
        }
        for (Recording recording : secondRecordings)
        {
            if (correctPowerScale(recording))
            {
                corrected.add(recording);
            }
        }

        Recording   bestMain    =null;
        Recording   bestSecond  =null;
        long        bestShift   =0;
        long        bestOverlap =0;
        boolean     bestFits    =false;
        long        bestLength  =0;
        for (Recording main : mainRecordings)
        {
            for (Recording second : secondRecordings)
            {
                Long    shift   =findShift(main, second);
                boolean fits    =shift!=null;
                long    applied =fits ? shift : 0;
                long    overlap =Math.max(0, overlapSeconds(main, second, applied));
                long    length  =(main.end()-main.start())+(second.end()-second.start());
                boolean better  =bestMain==null
                                 || (fits && !bestFits)
                                 || (fits==bestFits && overlap>bestOverlap)
                                 || (fits==bestFits && overlap==bestOverlap && length>bestLength);
                if (better)
                {
                    bestMain    =main;
                    bestSecond  =second;
                    bestShift   =applied;
                    bestOverlap =overlap;
                    bestFits    =fits;
                    bestLength  =length;
                }
            }
        }

        Selection selection=new Selection(bestMain, bestSecond, bestShift);
        if (mainRecordings.size()>1)
        {
            selection.notes.add("The main file holds "+mainRecordings.size()+" activities; using the one of "+startOf(bestMain)+".");
        }
        if (secondRecordings.size()>1)
        {
            selection.notes.add("The second file holds "+secondRecordings.size()+" activities; using the one of "+startOf(bestSecond)+".");
        }
        if (corrected.contains(bestMain) || corrected.contains(bestSecond))
        {
            selection.notes.add("Power values were 100 times too large; divided by 100.");
        }
        if (bestShift!=0)
        {
            selection.notes.add("The clock of the second file is shifted by "+formatShift(bestShift)+".");
            selection.notes.add("The merged file keeps the times of the main file; if those are wrong, swap the two files.");
        }
        List<Long> shifts=fittingShifts(bestMain, bestSecond);
        if (shifts.size()>1)
        {
            selection.notes.add("More than one time shift fits ("
                                +shifts.stream().map(ActivityMerger::formatShift).collect(Collectors.joining(", "))
                                +"). Check that the proposed one is right.");
        }
        if (Math.abs(bestShift)>USUAL_SHIFT)
        {
            selection.notes.add("A shift of more than 2 hours is unusual. Check that both files are of the same workout.");
        }
        if (overlapSeconds(bestMain, bestSecond, bestShift)<0)
        {
            selection.notes.add("The recordings do not overlap in time. Check that these are the right files.");
        }
        else
        {
            selection.notes.add("Both recorded at the same time for "+(bestOverlap+30)/60+" minutes.");
            if (!bestFits)
            {
                selection.notes.add("Could not determine the time shift with certainty; please check it.");
            }
        }
        return selection;
    }

    /**
     * Merges two recordings.
     * @param main Recording that wins where both have a value
     * @param second Recording that fills in the rest
     * @param shiftSeconds Seconds to add to the times of the second recording
     * @return The merged recording
     */
    public static Recording merge(Recording main, Recording second, long shiftSeconds)
    {
        TreeSet<Long> timeline=new TreeSet<>();
        main.samples.forEach(sample -> timeline.add(sample.time));
        second.samples.forEach(sample -> timeline.add(sample.time+shiftSeconds));

        Field latitude      =new Field(main, second, shiftSeconds, sample -> sample.longitude==null ? null : sample.latitude);
        Field longitude     =new Field(main, second, shiftSeconds, sample -> sample.latitude==null ? null : sample.longitude);
        Field elevation     =new Field(main, second, shiftSeconds, sample -> sample.elevation);
        Field heartRate     =new Field(main, second, shiftSeconds, sample -> sample.heartRate);
        Field cadence       =new Field(main, second, shiftSeconds, sample -> sample.cadence);
        Field power         =new Field(main, second, shiftSeconds, sample -> sample.power);
        Field temperature   =new Field(main, second, shiftSeconds, sample -> sample.temperature);

        Recording merged=new Recording();
        for (long time : timeline)
        {
            Sample sample       =new Sample(time);
            sample.latitude     =latitude.at(time);
            sample.longitude    =longitude.at(time);
            sample.elevation    =elevation.at(time);
            sample.heartRate    =whole(heartRate.at(time));
            sample.cadence      =whole(cadence.at(time));
            sample.power        =whole(power.at(time));
            sample.temperature  =whole(temperature.at(time));
            merged.samples.add(sample);
        }

        merged.sport    =main.sport==null || (main.sport.equals("Other") && second.sport!=null) ? second.sport : main.sport;
        merged.notes    =main.notes!=null ? main.notes : second.notes;
        merged.calories =main.calories!=null ? main.calories : second.calories;
        merged.maximumSpeed     =main.maximumSpeed!=null ? main.maximumSpeed : second.maximumSpeed;
        merged.averageSpeed     =main.averageSpeed!=null ? main.averageSpeed : second.averageSpeed;
        merged.averageCadence   =main.averageCadence!=null ? main.averageCadence : second.averageCadence;
        merged.maxCadence       =main.maxCadence!=null ? main.maxCadence : second.maxCadence;
        merged.averagePower     =main.averagePower!=null ? main.averagePower : second.averagePower;
        merged.maxPower         =main.maxPower!=null ? main.maxPower : second.maxPower;
        addDistance(merged, main, second, shiftSeconds);
        return merged;
    }

    public static String formatShift(long seconds)
    {
        long absolute=Math.abs(seconds);
        return String.format("%s%d:%02d:%02d", seconds<0 ? "-" : "", absolute/3600, absolute/60%60, absolute%60);
    }

    public static long parseShift(String text)
    {
        Matcher matcher=SHIFT.matcher(text);
        if (!matcher.matches())
        {
            throw new IllegalArgumentException("Time shift must look like -1:00:00, not '"+text+"'");
        }
        long seconds=0;
        if (matcher.group(2)!=null)
        {
            seconds=Long.parseLong(matcher.group(2))*3600
                    +Long.parseLong(matcher.group(3))*60
                    +Long.parseLong(matcher.group(4));
        }
        return "-".equals(matcher.group(1)) ? -seconds : seconds;
    }

    /** One kind of value of both recordings */
    private static final class Field
    {
        private final NavigableMap<Long, Double>    main;
        private final NavigableMap<Long, Double>    second;
        private final long                          mainMaxGap;
        private final long                          secondMaxGap;

        Field(Recording main, Recording second, long shiftSeconds, Function<Sample, Number> value)
        {
            this.main           =series(main, 0, value);
            this.second         =series(second, shiftSeconds, value);
            this.mainMaxGap     =maxGap(main);
            this.secondMaxGap   =maxGap(second);
        }

        Double at(long time)
        {
            Double value=valueAt(main, time, mainMaxGap);
            return value!=null ? value : valueAt(second, time, secondMaxGap);
        }
    }

    private static NavigableMap<Long, Double> series(Recording recording, long shift, Function<Sample, Number> value)
    {
        NavigableMap<Long, Double> series=new TreeMap<>();
        for (Sample sample : recording.samples)
        {
            Number number=value.apply(sample);
            if (number!=null)
            {
                series.put(sample.time+shift, number.doubleValue());
            }
        }
        return series;
    }

    /** The value at a time, interpolated between samples that are close enough */
    private static Double valueAt(NavigableMap<Long, Double> series, long time, long maxGap)
    {
        Map.Entry<Long, Double> before=series.floorEntry(time);
        if (before==null)
        {
            return null;
        }
        if (before.getKey()==time)
        {
            return before.getValue();
        }
        Map.Entry<Long, Double> after=series.higherEntry(time);
        if (after==null || after.getKey()-before.getKey()>maxGap)
        {
            return null;
        }
        double fraction=(double)(time-before.getKey())/(after.getKey()-before.getKey());
        return before.getValue()+fraction*(after.getValue()-before.getValue());
    }

    /** Twice the usual step between samples, so a missed sample is bridged but a pause is not */
    private static long maxGap(Recording recording)
    {
        List<Long> steps=new ArrayList<>();
        for (int i=1; i<recording.samples.size(); i++)
        {
            steps.add(recording.samples.get(i).time-recording.samples.get(i-1).time);
        }
        if (steps.isEmpty())
        {
            return MIN_MAX_GAP;
        }
        Collections.sort(steps);
        return Math.max(MIN_MAX_GAP, 2*steps.get(steps.size()/2));
    }

    private static void addDistance(Recording merged, Recording main, Recording second, long shiftSeconds)
    {
        if (merged.hasPositions())
        {
            double  metres  =0;
            Sample  previous=null;
            for (Sample sample : merged.samples)
            {
                if (sample.latitude!=null && sample.longitude!=null)
                {
                    if (previous!=null)
                    {
                        metres+=1000*ToolBox.distance(previous.latitude, previous.longitude, sample.latitude, sample.longitude);
                    }
                    previous=sample;
                }
                sample.distance=metres;
            }
            merged.totalDistance=metres;
            return;
        }

        Field perPoint=new Field(measuredDistance(main), measuredDistance(second), shiftSeconds, sample -> sample.distance);
        if (!perPoint.main.isEmpty() || !perPoint.second.isEmpty())
        {
            double metres=0;
            for (Sample sample : merged.samples)
            {
                Double value=perPoint.at(sample.time);
                metres=value==null ? metres : Math.max(metres, value);
                sample.distance=metres;
            }
            merged.totalDistance=metres;
            return;
        }

        boolean     fromMain=main.totalDistance!=null;
        Recording   source  =fromMain ? main : second;
        if (source.totalDistance==null)
        {
            return;
        }
        long    start   =source.start()+(fromMain ? 0 : shiftSeconds);
        double  duration=Math.max(1, source.end()-source.start());
        for (Sample sample : merged.samples)
        {
            double fraction=Math.min(1, Math.max(0, (sample.time-start)/duration));
            sample.distance=source.totalDistance*fraction;
        }
        merged.totalDistance=source.totalDistance;
    }

    /** Some devices write zero distance on every point; that is the same as no distance */
    private static Recording measuredDistance(Recording recording)
    {
        boolean measured=recording.samples.stream().anyMatch(sample -> sample.distance!=null && sample.distance>0);
        return measured ? recording : new Recording();
    }

    /** Median distance between both recordings at the same moments, or null if there are too few */
    private static Double medianMetresApart(Recording main, Recording second, long shift)
    {
        NavigableMap<Long, Double>  latitude    =series(second, shift, sample -> sample.longitude==null ? null : sample.latitude);
        NavigableMap<Long, Double>  longitude   =series(second, shift, sample -> sample.latitude==null ? null : sample.longitude);
        long                        gap         =maxGap(second);
        List<Double>                metres      =new ArrayList<>();
        for (Sample sample : main.samples)
        {
            if (sample.latitude!=null && sample.longitude!=null)
            {
                Double otherLatitude    =valueAt(latitude, sample.time, gap);
                Double otherLongitude   =valueAt(longitude, sample.time, gap);
                if (otherLatitude!=null && otherLongitude!=null)
                {
                    metres.add(1000*ToolBox.distance(sample.latitude, sample.longitude, otherLatitude, otherLongitude));
                }
            }
        }
        if (metres.size()<MIN_COMMON_SECONDS)
        {
            return null;
        }
        Collections.sort(metres);
        return metres.get(metres.size()/2);
    }

    /** Negative when the recordings do not touch */
    private static long overlapSeconds(Recording main, Recording second, long shift)
    {
        return Math.min(main.end(), second.end()+shift)-Math.max(main.start(), second.start()+shift);
    }

    /** Part of the shorter recording that falls within the longer one */
    private static double coverage(Recording main, Recording second, long shift)
    {
        long overlap=overlapSeconds(main, second, shift);
        long shorter=Math.min(main.end()-main.start(), second.end()-second.start());
        if (shorter<=0)
        {
            return overlap>=0 ? 1 : 0;
        }
        return Math.max(0, overlap)/(double)shorter;
    }

    private static Integer whole(Double value)
    {
        return value==null ? null : (int)Math.round(value);
    }

    private static String startOf(Recording recording)
    {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
                                .format(Instant.ofEpochSecond(recording.start()));
    }
}
