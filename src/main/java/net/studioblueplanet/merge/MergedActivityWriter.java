package net.studioblueplanet.merge;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.IntSummaryStatistics;
import java.util.Locale;
import java.util.function.Function;

/**
 * Writes a merged recording as TCX or GPX.
 */
public final class MergedActivityWriter
{
    private static final String TCX_NS      ="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2";
    private static final String ACTIVITY_NS ="http://www.garmin.com/xmlschemas/ActivityExtension/v2";
    private static final String GPX_NS      ="http://www.topografix.com/GPX/1/1";
    private static final String GPXTPX_NS   ="http://www.garmin.com/xmlschemas/TrackPointExtension/v1";

    private MergedActivityWriter()
    {
    }

    public static byte[] toTcx(Recording recording, String creator)
    {
        Document    document=newDocument();
        Element     root=document.createElementNS(TCX_NS, "TrainingCenterDatabase");
        document.appendChild(root);
        root.appendChild(document.createComment(" Merged by "+creator.replace("--", "- -")+" "));

        Element activity=add(add(root, "Activities"), "Activity");
        String  sport=recording.sport;
        activity.setAttribute("Sport", "Biking".equals(sport) || "Running".equals(sport) ? sport : "Other");
        add(activity, "Id", time(recording.start()));

        Element lap=add(activity, "Lap");
        lap.setAttribute("StartTime", time(recording.start()));
        add(lap, "TotalTimeSeconds", String.valueOf(recording.end()-recording.start()));
        add(lap, "DistanceMeters", decimal(recording.totalDistance==null ? 0 : recording.totalDistance, 1));
        if (recording.maximumSpeed!=null)
        {
            add(lap, "MaximumSpeed", decimal(recording.maximumSpeed, 2));
        }
        add(lap, "Calories", String.valueOf(recording.calories==null ? 0 : recording.calories));
        IntSummaryStatistics heartRate=statistics(recording, sample -> sample.heartRate);
        if (heartRate.getCount()>0)
        {
            add(add(lap, "AverageHeartRateBpm"), "Value", String.valueOf(Math.round(heartRate.getAverage())));
            add(add(lap, "MaximumHeartRateBpm"), "Value", String.valueOf(heartRate.getMax()));
        }
        add(lap, "Intensity", "Active");
        if (recording.averageCadence!=null)
        {
            add(lap, "Cadence", String.valueOf(Math.min(254, recording.averageCadence)));
        }
        add(lap, "TriggerMethod", "Manual");

        Element track=add(lap, "Track");
        for (Sample sample : recording.samples)
        {
            Element point=add(track, "Trackpoint");
            add(point, "Time", time(sample.time));
            if (sample.latitude!=null && sample.longitude!=null)
            {
                Element position=add(point, "Position");
                add(position, "LatitudeDegrees", decimal(sample.latitude, 7));
                add(position, "LongitudeDegrees", decimal(sample.longitude, 7));
            }
            if (sample.elevation!=null)
            {
                add(point, "AltitudeMeters", decimal(sample.elevation, 1));
            }
            if (sample.distance!=null)
            {
                add(point, "DistanceMeters", decimal(sample.distance, 1));
            }
            if (sample.heartRate!=null)
            {
                add(add(point, "HeartRateBpm"), "Value", sample.heartRate.toString());
            }
            if (sample.cadence!=null)
            {
                add(point, "Cadence", String.valueOf(Math.min(254, sample.cadence)));
            }
            if (sample.power!=null)
            {
                Element tpx=addNs(add(point, "Extensions"), ACTIVITY_NS, "TPX");
                add(tpx, "Watts", sample.power.toString());
            }
        }

        if (recording.notes!=null)
        {
            add(lap, "Notes", recording.notes);
        }
        IntSummaryStatistics power=statistics(recording, sample -> sample.power);
        if (power.getCount()>0 || recording.averageSpeed!=null || recording.maxCadence!=null)
        {
            Element lx=addNs(add(lap, "Extensions"), ACTIVITY_NS, "LX");
            if (recording.averageSpeed!=null)
            {
                add(lx, "AvgSpeed", decimal(recording.averageSpeed, 2));
            }
            if (recording.maxCadence!=null)
            {
                add(lx, "MaxBikeCadence", String.valueOf(Math.min(254, recording.maxCadence)));
            }
            if (power.getCount()>0)
            {
                // The device's own figures see peaks between the stored points
                double average=recording.averagePower!=null ? recording.averagePower : power.getAverage();
                int    maximum=recording.maxPower!=null ? recording.maxPower : power.getMax();
                add(lx, "AvgWatts", String.valueOf(Math.round(average)));
                add(lx, "MaxWatts", String.valueOf(maximum));
            }
        }
        return serialize(document);
    }

    public static byte[] toGpx(Recording recording, String creator)
    {
        if (!recording.hasPositions())
        {
            throw new IllegalArgumentException("GPX needs positions; save as TCX instead");
        }
        Document    document=newDocument();
        Element     root=document.createElementNS(GPX_NS, "gpx");
        root.setAttribute("version", "1.1");
        root.setAttribute("creator", creator);
        document.appendChild(root);

        Element track=add(root, "trk");
        add(track, "name", "Merged activity");
        if (recording.sport!=null)
        {
            add(track, "type", "Biking".equals(recording.sport) ? "cycling" : recording.sport.toLowerCase(Locale.ROOT));
        }
        Element segment=add(track, "trkseg");
        for (Sample sample : recording.samples)
        {
            if (sample.latitude==null || sample.longitude==null)
            {
                continue;
            }
            Element point=add(segment, "trkpt");
            point.setAttribute("lat", decimal(sample.latitude, 7));
            point.setAttribute("lon", decimal(sample.longitude, 7));
            if (sample.elevation!=null)
            {
                add(point, "ele", decimal(sample.elevation, 1));
            }
            add(point, "time", time(sample.time));
            if (sample.power!=null || sample.heartRate!=null || sample.cadence!=null || sample.temperature!=null)
            {
                Element extensions=add(point, "extensions");
                if (sample.power!=null)
                {
                    add(extensions, "power", sample.power.toString());
                }
                if (sample.heartRate!=null || sample.cadence!=null || sample.temperature!=null)
                {
                    Element garmin=addNs(extensions, GPXTPX_NS, "gpxtpx:TrackPointExtension");
                    if (sample.temperature!=null)
                    {
                        addNs(garmin, GPXTPX_NS, "gpxtpx:atemp").setTextContent(sample.temperature.toString());
                    }
                    if (sample.heartRate!=null)
                    {
                        addNs(garmin, GPXTPX_NS, "gpxtpx:hr").setTextContent(sample.heartRate.toString());
                    }
                    if (sample.cadence!=null)
                    {
                        addNs(garmin, GPXTPX_NS, "gpxtpx:cad").setTextContent(sample.cadence.toString());
                    }
                }
            }
        }
        return serialize(document);
    }

    private static IntSummaryStatistics statistics(Recording recording, Function<Sample, Integer> value)
    {
        return recording.samples.stream().map(value).filter(number -> number!=null)
                                .mapToInt(Integer::intValue).summaryStatistics();
    }

    /** Adds a child in the same namespace as its parent */
    private static Element add(Element parent, String name)
    {
        return addNs(parent, parent.getNamespaceURI(), name);
    }

    private static void add(Element parent, String name, String text)
    {
        add(parent, name).setTextContent(text);
    }

    private static Element addNs(Element parent, String namespace, String name)
    {
        Element child=parent.getOwnerDocument().createElementNS(namespace, name);
        parent.appendChild(child);
        return child;
    }

    private static String time(long epochSeconds)
    {
        return Instant.ofEpochSecond(epochSeconds).toString();
    }

    private static String decimal(double value, int decimals)
    {
        return String.format(Locale.ROOT, "%."+decimals+"f", value);
    }

    private static Document newDocument()
    {
        try
        {
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().newDocument();
        }
        catch (ParserConfigurationException e)
        {
            throw new IllegalStateException("No XML support in this Java runtime", e);
        }
    }

    private static byte[] serialize(Document document)
    {
        try
        {
            ByteArrayOutputStream   output=new ByteArrayOutputStream();
            Transformer             transformer=TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformer.transform(new DOMSource(document), new StreamResult(output));
            return output.toByteArray();
        }
        catch (TransformerException e)
        {
            throw new IllegalStateException("Could not write XML: "+e.getMessage(), e);
        }
    }
}
