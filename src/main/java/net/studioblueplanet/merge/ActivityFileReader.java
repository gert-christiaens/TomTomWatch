package net.studioblueplanet.merge;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads GPX and TCX files. Elements are matched on their local name, so the
 * namespace prefixes a device happens to use do not matter.
 */
public final class ActivityFileReader
{
    private ActivityFileReader()
    {
    }

    /**
     * Reads a GPX or TCX file.
     * @param file The file
     * @return One recording per TCX activity or GPX track
     * @throws IOException When the file cannot be read or holds no timed track points
     */
    public static List<Recording> read(File file) throws IOException
    {
        Element         root=parse(file).getDocumentElement();
        List<Recording> recordings=new ArrayList<>();
        try
        {
            if ("gpx".equals(root.getLocalName()))
            {
                for (Element track : descendants(root, "trk"))
                {
                    addIfNotEmpty(recordings, readGpxTrack(track));
                }
            }
            else if ("TrainingCenterDatabase".equals(root.getLocalName()))
            {
                for (Element activity : descendants(root, "Activity"))
                {
                    addIfNotEmpty(recordings, readTcxActivity(activity));
                }
            }
        }
        catch (NumberFormatException | DateTimeParseException e)
        {
            throw new IOException(file.getName()+": unreadable value: "+e.getMessage(), e);
        }
        if (recordings.isEmpty())
        {
            throw new IOException(file.getName()+": no track points with a time found (is it a GPX or TCX activity?)");
        }
        return recordings;
    }

    private static Document parse(File file) throws IOException
    {
        try
        {
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder=factory.newDocumentBuilder();
            builder.setErrorHandler(new ErrorHandler()
            {
                @Override
                public void warning(SAXParseException e)
                {
                    // not relevant for reading track points
                }

                @Override
                public void error(SAXParseException e) throws SAXException
                {
                    throw e;
                }

                @Override
                public void fatalError(SAXParseException e) throws SAXException
                {
                    throw e;
                }
            });
            return builder.parse(file);
        }
        catch (SAXException | ParserConfigurationException e)
        {
            throw new IOException(file.getName()+": not a readable XML file: "+e.getMessage(), e);
        }
    }

    private static Recording readGpxTrack(Element track)
    {
        Recording           recording=new Recording();
        Map<Long, Sample>   samples=new TreeMap<>();

        for (Element point : descendants(track, "trkpt"))
        {
            Long time=parseTime(text(child(point, "time")));
            if (time==null)
            {
                continue;
            }
            Sample sample=samples.computeIfAbsent(time, Sample::new);
            if (point.hasAttribute("lat") && point.hasAttribute("lon"))
            {
                sample.latitude =Double.valueOf(point.getAttribute("lat"));
                sample.longitude=Double.valueOf(point.getAttribute("lon"));
            }
            sample.elevation  =first(sample.elevation, number(child(point, "ele")));
            sample.heartRate  =first(sample.heartRate, measured(whole(descendant(point, "hr"))));
            sample.cadence    =first(sample.cadence, whole(descendant(point, "cad", "cadence")));
            sample.power      =first(sample.power, whole(descendant(point, "power", "PowerInWatts")));
            sample.temperature=first(sample.temperature, whole(descendant(point, "atemp", "temp")));
        }
        recording.samples.addAll(samples.values());

        String type=text(child(track, "type"));
        String name=text(child(track, "name"));
        recording.sport=sportOf(type!=null ? type : name, type!=null);
        return recording;
    }

    private static String sportOf(String description, boolean isType)
    {
        if (description==null)
        {
            return null;
        }
        String lower=description.toLowerCase();
        if (lower.contains("cycling") || lower.contains("biking"))
        {
            return "Biking";
        }
        if (lower.contains("running"))
        {
            return "Running";
        }
        return isType ? "Other" : null;
    }

    private static Recording readTcxActivity(Element activity)
    {
        Recording           recording=new Recording();
        Map<Long, Sample>   samples=new TreeMap<>();
        double              distance=0;
        int                 calories=0;
        LapAverage          watts=new LapAverage();
        LapAverage          speed=new LapAverage();
        LapAverage          cadence=new LapAverage();

        String sport=activity.getAttribute("Sport");
        recording.sport=sport.isEmpty() ? null : sport;
        recording.notes=text(child(activity, "Notes"));

        for (Element lap : children(activity, "Lap"))
        {
            Double lapDistance=number(child(lap, "DistanceMeters"));
            Double lapCalories=number(child(lap, "Calories"));
            Double lapSeconds =number(child(lap, "TotalTimeSeconds"));
            distance+=lapDistance==null ? 0 : lapDistance;
            calories+=lapCalories==null ? 0 : lapCalories.intValue();
            watts.add(number(descendant(lap, "AvgWatts")), lapSeconds);
            speed.add(number(descendant(lap, "AvgSpeed")), lapSeconds);
            cadence.add(number(child(lap, "Cadence")), lapSeconds);
            recording.maximumSpeed  =highest(recording.maximumSpeed, number(child(lap, "MaximumSpeed")));
            recording.maxPower      =highest(recording.maxPower, whole(descendant(lap, "MaxWatts")));
            recording.maxCadence    =highest(recording.maxCadence, whole(descendant(lap, "MaxBikeCadence")));
            if (recording.notes==null)
            {
                recording.notes=text(child(lap, "Notes"));
            }
        }

        for (Element point : descendants(activity, "Trackpoint"))
        {
            Long time=parseTime(text(child(point, "Time")));
            if (time==null)
            {
                continue;
            }
            Sample  sample  =samples.computeIfAbsent(time, Sample::new);
            Element position=child(point, "Position");
            if (position!=null)
            {
                Double latitude =number(child(position, "LatitudeDegrees"));
                Double longitude=number(child(position, "LongitudeDegrees"));
                if (latitude!=null && longitude!=null)
                {
                    sample.latitude =latitude;
                    sample.longitude=longitude;
                }
            }
            Element heartRate=child(point, "HeartRateBpm");
            sample.elevation=first(sample.elevation, number(child(point, "AltitudeMeters")));
            sample.distance =first(sample.distance, number(child(point, "DistanceMeters")));
            sample.heartRate=first(sample.heartRate, measured(heartRate==null ? null : whole(child(heartRate, "Value"))));
            sample.cadence  =first(sample.cadence, whole(child(point, "Cadence")));
            sample.cadence  =first(sample.cadence, whole(descendant(point, "RunCadence")));
            sample.power    =first(sample.power, whole(descendant(point, "Watts")));
        }
        recording.samples.addAll(samples.values());

        recording.totalDistance=distance>0 ? distance : null;
        recording.calories     =calories>0 ? calories : null;
        recording.averagePower =watts.value();
        recording.averageSpeed =speed.value();
        recording.averageCadence=cadence.value()==null ? null : (int)Math.round(cadence.value());
        return recording;
    }

    /** Average over laps, weighted by their duration */
    private static final class LapAverage
    {
        private double  total;
        private double  seconds;

        void add(Double value, Double lapSeconds)
        {
            if (value!=null)
            {
                double weight=lapSeconds==null || lapSeconds<=0 ? 1 : lapSeconds;
                total   +=value*weight;
                seconds +=weight;
            }
        }

        Double value()
        {
            return seconds>0 ? total/seconds : null;
        }
    }

    private static <T extends Comparable<T>> T highest(T current, T candidate)
    {
        return current==null || (candidate!=null && candidate.compareTo(current)>0) ? candidate : current;
    }

    private static void addIfNotEmpty(List<Recording> recordings, Recording recording)
    {
        if (!recording.samples.isEmpty())
        {
            recordings.add(recording);
        }
    }

    private static Long parseTime(String text)
    {
        if (text==null)
        {
            return null;
        }
        try
        {
            return OffsetDateTime.parse(text).toEpochSecond();
        }
        catch (DateTimeParseException e)
        {
            // No time zone given: the file formats prescribe UTC
            return LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC);
        }
    }

    private static <T> T first(T current, T candidate)
    {
        return current!=null ? current : candidate;
    }

    /** A heart rate of 0 means the device had no heart rate */
    private static Integer measured(Integer heartRate)
    {
        return heartRate!=null && heartRate>0 ? heartRate : null;
    }

    private static Double number(Element element)
    {
        String text=text(element);
        return text==null ? null : Double.valueOf(text);
    }

    private static Integer whole(Element element)
    {
        Double value=number(element);
        return value==null ? null : (int)Math.round(value);
    }

    private static String text(Element element)
    {
        if (element==null)
        {
            return null;
        }
        String text=element.getTextContent().trim();
        return text.isEmpty() ? null : text;
    }

    private static List<Element> descendants(Element parent, String localName)
    {
        List<Element>   found=new ArrayList<>();
        NodeList        nodes=parent.getElementsByTagNameNS("*", localName);
        for (int i=0; i<nodes.getLength(); i++)
        {
            found.add((Element)nodes.item(i));
        }
        return found;
    }

    private static Element descendant(Element parent, String... localNames)
    {
        for (String localName : localNames)
        {
            NodeList nodes=parent.getElementsByTagNameNS("*", localName);
            if (nodes.getLength()>0)
            {
                return (Element)nodes.item(0);
            }
        }
        return null;
    }

    private static List<Element> children(Element parent, String localName)
    {
        List<Element> found=new ArrayList<>();
        for (Node node=parent.getFirstChild(); node!=null; node=node.getNextSibling())
        {
            if (node instanceof Element && localName.equals(node.getLocalName()))
            {
                found.add((Element)node);
            }
        }
        return found;
    }

    private static Element child(Element parent, String localName)
    {
        List<Element> found=children(parent, localName);
        return found.isEmpty() ? null : found.get(0);
    }
}
