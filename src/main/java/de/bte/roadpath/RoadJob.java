package de.bte.roadpath;

import java.util.List;
import java.util.Locale;

/** Ablauf: //sel poly, dann je Punkt /tpll + Rechtsklick, am Ende /sconnect. */
public final class RoadJob {
    /** Alles, was der Ablauf vom Spiel braucht. */
    public interface Game {
        void command(String command);       // ohne den ersten Schrägstrich
        double[] position();                // x, y, z
        boolean clickGround();              // false: (noch) kein Boden unter den Füßen
        void say(String message);
    }

    static final long COMMAND_GAP = 350;    // max. ~3 Befehle/s, Servergrenze ist 5/s
    static final long SETTLE = 400;
    static final long TIMEOUT = 8000;

    private enum State { START, TELEPORT, WAIT, FINISH, PAUSED, DONE }

    private final Game game;
    private final List<PathParser.Point> points;
    private final String block;
    private State state = State.START;
    private int index;
    private long lastCommand = -COMMAND_GAP, nextAction, waitStart, stableSince;
    private double[] before, last, clicked;

    public RoadJob(Game game, List<PathParser.Point> points, String block) {
        this.game = game;
        this.points = points;
        this.block = block;
    }

    public boolean done() { return state == State.DONE; }

    public void tick(long now) {
        if (state == State.PAUSED || state == State.DONE || now < nextAction) return;
        switch (state) {
            case START -> { if (send(now, "/sel poly")) state = State.TELEPORT; }
            case TELEPORT -> {
                double[] pos = game.position();
                PathParser.Point p = points.get(index);
                if (send(now, String.format(Locale.ROOT, "tpll %.10f, %.10f", p.lat(), p.lon()))) {
                    before = pos;
                    last = pos;
                    waitStart = stableSince = now;
                    state = State.WAIT;
                }
            }
            case WAIT -> await(now);
            case FINISH -> {
                if (send(now, "sconnect " + block + " open")) {
                    state = State.DONE;
                    game.say("Fertig: " + points.size() + " Punkte verbunden.");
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
        if (arrived && now - stableSince >= SETTLE && game.clickGround()) {
            advance(now, pos);
        } else if (now - waitStart >= TIMEOUT) {
            state = State.PAUSED;
            game.say("Pause bei Punkt " + (index + 1) + "/" + points.size() + ": Teleport oder Boden nicht erkannt. "
                    + "Stell dich auf den richtigen Punkt und nutze /road weiter. Sonst /road nochmal oder /road stop.");
        }
    }

    /** BTE ist ungefähr 1:1, also muss der Sprung zur Entfernung der Koordinaten passen. */
    private boolean plausible(double[] pos) {
        if (index == 0) return true;
        double expected = meters(points.get(index - 1), points.get(index));
        return Math.abs(distance(pos, clicked) - expected) <= Math.max(3, expected * 0.25);
    }

    private void advance(long now, double[] pos) {
        clicked = pos;
        index++;
        if (index % 10 == 0 && index < points.size()) game.say("Punkt " + index + "/" + points.size());
        nextAction = now + SETTLE;
        state = index < points.size() ? State.TELEPORT : State.FINISH;
    }

    /** Klickt an der aktuellen Position und macht beim nächsten Punkt weiter. */
    public void resume(long now) {
        if (state != State.PAUSED) { game.say("Nichts pausiert."); return; }
        if (game.clickGround()) advance(now, game.position());
        else game.say("Unter dir ist kein Boden in Reichweite.");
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
