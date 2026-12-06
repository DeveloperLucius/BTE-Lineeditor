package de.bte.roadpath;

import java.util.List;
import java.util.Locale;

/**
 * Ablauf pro Segment:
 * - Poly (Pfad oder Strich mit 3 Punkten): //sel poly, je Punkt /tpll + Rechtsklick, dann /sconnect <block> open
 * - Cuboid (Strich mit 2 Punkten): //sel cuboid, je Punkt /tpll + //pos1 bzw. //pos2, dann //sline <block>
 */
public final class RoadJob {
    /** Alles, was der Ablauf vom Spiel braucht. */
    public interface Game {
        void command(String command);       // ohne den ersten Schrägstrich
        double[] position();                // x, y, z
        /** Bodenblock {x,y,z} unter den Füßen oder null. Bei click=true zusätzlich Rechtsklick mit der Axt. */
        int[] ground(boolean click);
        void say(String message);
    }

    /** Befehl für den geraden Strich zwischen pos1 und pos2. Bei Bedarf hier ändern. */
    static final String LINE_COMMAND = "sline ";

    static final long COMMAND_GAP = 350;    // max. ~3 Befehle/s, Servergrenze ist 5/s
    static final long SETTLE = 400;
    static final long TIMEOUT = 8000;

    private enum State { SELECT, TELEPORT, WAIT, ACT, FINISH, PAUSED, DONE }

    private final Game game;
    private final List<List<PathParser.Point>> segments;
    private final boolean dashes;
    private final String block;
    private State state = State.SELECT;
    private int seg, index;
    private String mode = "", pending;
    private long lastCommand = -COMMAND_GAP, nextAction, waitStart, stableSince;
    private double[] before, last, clicked;

    public RoadJob(Game game, List<List<PathParser.Point>> segments, boolean dashes, String block) {
        this.game = game;
        this.segments = segments;
        this.dashes = dashes;
        this.block = block;
    }

    public boolean done() { return state == State.DONE; }

    private boolean poly() { return !dashes || segments.get(seg).size() != 2; }
    private List<PathParser.Point> points() { return segments.get(seg); }

    public void tick(long now) {
        if (state == State.PAUSED || state == State.DONE || now < nextAction) return;
        switch (state) {
            case SELECT -> {
                String m = poly() ? "poly" : "cuboid";
                // Cuboid bleibt gewählt, Poly wird für jede Linie neu begonnen
                boolean needed = !(m.equals("cuboid") && mode.equals("cuboid"));
                if (!needed || send(now, "/sel " + m)) {
                    mode = m;
                    index = 0;
                    clicked = null;
                    state = State.TELEPORT;
                }
            }
            case TELEPORT -> {
                double[] pos = game.position();
                PathParser.Point p = points().get(index);
                if (send(now, String.format(Locale.ROOT, "tpll %.10f, %.10f", p.lat(), p.lon()))) {
                    before = pos;
                    last = pos;
                    waitStart = stableSince = now;
                    state = State.WAIT;
                }
            }
            case WAIT -> await(now);
            case ACT -> { if (send(now, pending)) advance(now, clicked); }
            case FINISH -> {
                String cmd = poly() ? "sconnect " + block + " open" : LINE_COMMAND + block;
                if (send(now, cmd)) {
                    int points = points().size();
                    seg++;
                    if (seg >= segments.size()) {
                        state = State.DONE;
                        game.say(dashes ? "Fertig: " + segments.size() + " Striche." : "Fertig: " + points + " Punkte verbunden.");
                    } else {
                        if (seg % 10 == 0) game.say("Strich " + seg + "/" + segments.size());
                        nextAction = now + SETTLE;
                        state = State.SELECT;
                    }
                }
            }
            default -> { }
        }
    }

    private void await(long now) {
        double[] pos = game.position();
        if (distance(pos, last) > 0.01 || Math.abs(pos[1] - last[1]) > 0.01) stableSince = now;
        last = pos;
        boolean arrived = distance(pos, before) > 0.5 && plausible(pos);
        if (arrived && now - stableSince >= SETTLE) {
            int[] g = game.ground(poly());
            if (g != null) { onGround(now, pos, g); return; }
        }
        if (now - waitStart >= TIMEOUT) {
            state = State.PAUSED;
            String where = dashes ? "Strich " + (seg + 1) + "/" + segments.size() + ", Punkt " + (index + 1)
                    : "Punkt " + (index + 1) + "/" + points().size();
            game.say("Pause bei " + where + ": Teleport oder Boden nicht erkannt. "
                    + "Stell dich auf den richtigen Punkt und nutze /road weiter. Sonst /road nochmal oder /road stop.");
        }
    }

    /** Der Boden ist da: Poly hat schon geklickt, Cuboid setzt jetzt pos1/pos2 mit den Koordinaten des Bodenblocks. */
    private void onGround(long now, double[] pos, int[] g) {
        if (poly()) { advance(now, pos); return; }
        pending = (index == 0 ? "/pos1 " : "/pos2 ") + g[0] + "," + g[1] + "," + g[2];
        clicked = pos;
        state = State.ACT;
    }

    /** BTE ist ungefähr 1:1, also muss der Sprung zur Entfernung der Koordinaten passen. */
    private boolean plausible(double[] pos) {
        if (index == 0 || clicked == null) return true;
        double expected = meters(points().get(index - 1), points().get(index));
        return Math.abs(distance(pos, clicked) - expected) <= Math.max(3, expected * 0.25);
    }

    private void advance(long now, double[] pos) {
        clicked = pos;
        index++;
        if (!dashes && index % 10 == 0 && index < points().size()) game.say("Punkt " + index + "/" + points().size());
        nextAction = now + SETTLE;
        state = index < points().size() ? State.TELEPORT : State.FINISH;
    }

    /** Setzt den Punkt an der aktuellen Position und macht beim nächsten weiter. */
    public void resume(long now) {
        if (state != State.PAUSED) { game.say("Nichts pausiert."); return; }
        int[] g = game.ground(poly());
        if (g == null) { game.say("Unter dir ist kein Boden in Reichweite."); return; }
        nextAction = now;
        onGround(now, game.position(), g);
    }

    public void retry() {
        if (state != State.PAUSED) { game.say("Nichts pausiert."); return; }
        state = State.TELEPORT;
    }

    private boolean send(long now, String command) {
        if (now - lastCommand < COMMAND_GAP) return false;
        lastCommand = now;
        game.command(command);
        return true;
    }

    static double distance(double[] a, double[] b) { return Math.hypot(a[0] - b[0], a[2] - b[2]); }

    static double meters(PathParser.Point a, PathParser.Point b) {
        double dLat = Math.toRadians(b.lat() - a.lat()), dLon = Math.toRadians(b.lon() - a.lon());
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(a.lat()))
                * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6371008.8 * Math.asin(Math.sqrt(h));
    }
}
