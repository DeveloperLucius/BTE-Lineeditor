package de.bte.roadpath;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest die Zwischenablage. Zwei Formen:
 * - Pfad: Zeilen "51.39784, 12.27477" (optional mit /tpll davor)
 * - Striche: wie oben, aber jeder Strich beginnt mit einer Zeile "# Nummer" und hat 2 oder 3 Punkte
 */
public final class PathParser {
    private static final Pattern LINE = Pattern.compile(
            "^(?:/?tpll\\s+)?(-?\\d+(?:\\.\\d+)?)\\s*[,; ]\\s*(-?\\d+(?:\\.\\d+)?)$");
    public static final int MAX_POINTS = 500;
    public static final int MAX_DASHES = 1000;

    public record Point(double lat, double lon) {}

    public record Parsed(List<List<Point>> segments, boolean dashes) {
        /** Die Holzaxt wird nur für Poly-Selections gebraucht (Pfad oder gebogene Striche). */
        public boolean needsAxe() { return !dashes || segments.stream().anyMatch(s -> s.size() > 2); }
        public int pointCount() { return segments.stream().mapToInt(List::size).sum(); }
    }

    public static Parsed parse(String text) {
        List<List<Point>> segments = new ArrayList<>();
        List<Point> current = new ArrayList<>();
        boolean dashes = false;
        int number = 0;
        if (text == null) text = "";
        for (String raw : text.split("\\R")) {
            number++;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                dashes = true;
                if (!current.isEmpty()) { segments.add(current); current = new ArrayList<>(); }
                continue;
            }
            Matcher m = LINE.matcher(line);
            if (!m.matches()) throw new IllegalArgumentException("Zeile " + number + " der Zwischenablage ist keine Koordinate.");
            Point p = new Point(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)));
            if (p.lat() < 47 || p.lat() > 55.2 || p.lon() < 5.5 || p.lon() > 15.5)
                throw new IllegalArgumentException("Zeile " + number + " liegt nicht in Deutschland.");
            current.add(p);
        }
        if (!current.isEmpty()) segments.add(current);

        if (dashes) {
            if (segments.isEmpty()) throw new IllegalArgumentException("Keine Striche in der Zwischenablage.");
            if (segments.size() > MAX_DASHES) throw new IllegalArgumentException("Zu viele Striche (maximal " + MAX_DASHES + ").");
            for (int i = 0; i < segments.size(); i++) {
                int n = segments.get(i).size();
                if (n < 2 || n > 3) throw new IllegalArgumentException("Strich " + (i + 1) + " hat " + n + " Punkte (erlaubt: 2 oder 3).");
            }
        } else {
            if (segments.isEmpty() || segments.get(0).size() < 2)
                throw new IllegalArgumentException("Mindestens 2 Koordinaten in die Zwischenablage kopieren.");
            if (segments.get(0).size() > MAX_POINTS)
                throw new IllegalArgumentException("Zu viele Punkte (maximal " + MAX_POINTS + ").");
        }
        return new Parsed(segments, dashes);
    }
}
