package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Stays with the car after the check. With the engine off it only looks at the battery, many times a second, so that nobody has to
 * tell it when the engine gets started. With the engine on it writes down how the car is doing, every few seconds.
 */
public final class Watch {
    /** Who wants to know. All of it happens on the thread that calls run(). */
    public interface Where {
        /** It's over, or somebody else needs the car. */
        boolean over();

        /** Milliseconds from a clock that never jumps. */
        long now();

        void sleep(long millis);

        /** How the adapter gets judged, see StartTest.with. */
        StartTest test();

        /** With the engine off. */
        void volts(double volts);

        /** Somebody has just started the engine, and that's how the battery took it. */
        void started(StartTest test) throws IOException;

        /** The engine runs. @param row volts first, and then the columns */
        void drives(List<Value> columns, double[] row) throws IOException;

        /** The engine doesn't run any more. */
        void stopped();

        /** The engine is off, the car is awake and nobody does anything: a good moment to ask it something. */
        void stands() throws IOException;

        /** The ignition is off, too: the car doesn't answer any more. */
        void asleep();
    }

    /** How often it asks for the values, and for how many times the slow ones stay as they are. */
    private static final int EVERY = 5000, SLOWLY = 12;
    /** The lamps take a bit from the battery. So somebody has turned the key. */
    private static final double KEY = 0.2;
    /** A battery at rest changes, too. After a minute it gets measured again. */
    private static final int FRESH = 60000;

    private final Elm elm;
    private final Where where;
    private final Set<Value> has;
    /** The last seconds, so that a new measurement at rest doesn't have a gap at the beginning. */
    private final Deque<double[]> before = new ArrayDeque<>();
    private StartTest test;
    private long begun;
    /** The newest volts, and those from just before the car said that its engine is off. */
    private double newest = Double.NaN, off = Double.NaN;
    /** Nothing has happened while it was looking at the battery. */
    private boolean calm;

    /** @param has what this car tells, see Check.supported. Empty if it hasn't said anything yet */
    public Watch(Elm elm, Collection<Value> has, Where where) {
        this.elm = elm;
        this.where = where;
        this.has = new java.util.LinkedHashSet<>(has);
    }

    public void run(boolean running) throws IOException {
        while (!where.over()) {
            boolean drove = running;
            if (running) drive();
            // An awake car answers at once. One that's asleep needs seconds to say nothing, and in that time nobody looks at the battery
            boolean awake = true;
            for (running = false; !running && !where.over(); ) {
                quiet(awake ? 10000 : 120000);
                if (where.over()) return;
                double level = newest;
                try {
                    double rpm = Check.one(elm, Value.RPM, has);
                    awake = !Double.isNaN(rpm);
                    running = rpm > 300;
                } catch (Elm.Silent e) {
                    awake = false;
                }
                if (!running) off = level;
                if (!running && awake && calm) where.stands();
                if (!awake && drove) {
                    drove = false;
                    where.asleep();
                }
                // It was busy with something else, so it may have missed the beginning
                test = null;
            }
        }
    }

    /** Until the car doesn't say any more that its engine runs. */
    private void drive() throws IOException {
        try {
            values();
        } finally {
            elm.hush(false);
        }
    }

    private void values() throws IOException {
        List<Value> columns = new ArrayList<>();
        for (Value value : Sheet.FAST) if (has.contains(value)) columns.add(value);
        int fast = columns.size();
        for (Value value : Sheet.SLOW) if (has.contains(value)) columns.add(value);
        double[] row = new double[columns.size() + 1];
        int silent = 0;
        for (int round = 0; !where.over(); round++) {
            long began = where.now();
            double rpm;
            try {
                rpm = Check.one(elm, Value.RPM, has);
            } catch (Elm.Silent e) {
                rpm = Double.NaN;
            }
            if (!(rpm > 300)) {
                // Once may be a disturbance
                if (++silent >= 2) break;
                where.sleep(300);
                continue;
            }
            silent = 0;
            row[0] = elm.volts();
            for (int i = 0; i < columns.size(); i++) {
                if (columns.get(i) == Value.RPM) row[i + 1] = rpm;
                else if (i < fast || round % SLOWLY == 0) row[i + 1] = Check.one(elm, columns.get(i), has);
            }
            if (where.over()) return;
            where.drives(columns, row.clone());
            if (round == 2) elm.hush(true);
            while (!where.over() && where.now() - began < EVERY) where.sleep(100);
        }
        if (!where.over()) where.stopped();
    }

    /**
     * Looks at the battery until there's a reason to ask the car: the engine has been started, somebody has turned the key, or it has been
     * a while.
     */
    public void quiet(long most) throws IOException {
        long start = where.now(), changed = start, ended = 0;
        double level = Double.NaN;
        boolean moved = false;
        calm = false;
        while (!where.over()) {
            long now = where.now();
            double volts = elm.volts();
            if (!Double.isNaN(volts)) {
                where.volts(volts);
                newest = volts;
                look(now, volts);
                // It looks like a running engine, but the car has just said that it isn't one. No reason to ask again and again
                if (test.alreadyRunning() && Math.abs(test.rest() - off) < 0.3) test.standing();
                boolean cranking = test.state() == StartTest.State.CRANKING;
                if (cranking) ended = now;
                if (test.state() == StartTest.State.STARTED) {
                    if (!test.attempts.isEmpty() && !test.done(now)) continue;
                    if (!test.attempts.isEmpty()) where.started(test);
                    test = null;
                    return;
                }
                if (test.alreadyRunning()) return;
                // Between two tries, too, nobody should ask anything
                if (cranking || ended != 0 && now - ended < 8000) continue;
                if (ended != 0) {
                    // It didn't start. Whoever sits in the car knows that already
                    test = null;
                    return;
                }
                if (Double.isNaN(level)) level = volts;
                if (Math.abs(volts - level) >= KEY) {
                    level = volts;
                    changed = now;
                    moved = true;
                }
                // Most people turn the key right through to the starter, and that's the moment that counts
                if (moved && now - changed > 2500) return;
            }
            if (now - start > most) {
                calm = !moved;
                return;
            }
            where.sleep(50);
        }
    }

    private void look(long now, double volts) {
        before.add(new double[] {now, volts});
        while (now - before.peek()[0] > 3000) before.remove();
        if (test == null || test.attempts.isEmpty() && now - begun > FRESH) {
            test = where.test();
            begun = now;
            for (double[] each : before) test.add((long) each[0], each[1]);
            return;
        }
        test.add(now, volts);
    }
}
