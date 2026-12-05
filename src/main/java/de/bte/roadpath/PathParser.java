package de.bte.roadpath;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest Zeilen der Form "51.39784, 12.27477" (optional mit /tpll davor). */
public final class PathParser {
    private static final Pattern LINE = Pattern.compile(
            "^(?:/?tpll\\s+)?(-?\\d+(?:\\.\\d+)?)\\s*[,; ]\\s*(-?\\d+(?:\\.\\d+)?)$");
    public static final int MAX_POINTS = 500;

    public record Point(double lat, double lon) {}

    public static List<Point> parse(String text) {
        List<Point> points = new ArrayList<>();
        if (text == null) text = "";
        int number = 0;
        for (String raw : text.split("\\R")) {
            number++;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = LINE.matcher(line);
            if (!m.matches()) throw new IllegalArgumentException("Zeile " + number + " der Zwischenablage ist keine Koordinate.");
            Point p = new Point(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)));
            if (p.lat() < 47 || p.lat() > 55.2 || p.lon() < 5.5 || p.lon() > 15.5)
                throw new IllegalArgumentException("Zeile " + number + " liegt nicht in Deutschland.");
            points.add(p);
        }
        if (points.size() < 2) throw new IllegalArgumentException("Mindestens 2 Koordinaten in die Zwischenablage kopieren.");
        if (points.size() > MAX_POINTS) throw new IllegalArgumentException("Zu viele Punkte (maximal " + MAX_POINTS + ").");
        return points;
    }
}
