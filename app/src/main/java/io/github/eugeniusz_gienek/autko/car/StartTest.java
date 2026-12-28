package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Watches the voltage while somebody starts the engine. The starter is by far the hardest work that a battery has, so
 * how deep the voltage falls says more than any number measured at rest.
 *
 * The adapter measures a few times a second. The very first moment, when it falls deepest, goes by unseen, but the usual
 * limit of 9.6 V is about the time after it, while the starter turns.
 */
public final class StartTest {
    public enum State { RESTING, READY, CRANKING, STARTED }

    public enum Grade { STRONG, FAIR, WEAK, VERY_WEAK, TOO_QUICK, /** Weak, but maybe it's only the adapter that measures too low. */ UNSURE }

    /** One try of the starter. */
    public static final class Attempt {
        public double lowest;
        public long millis;
    }

    private static final double FALL = 1.0;

    /** By how much the adapter may be measuring too low, if nobody knows. */
    private final double doubt;

    public final List<double[]> curve = new ArrayList<>();
    public final List<Attempt> attempts = new ArrayList<>();
    private final List<Double> quiet = new ArrayList<>();
    private State state = State.RESTING;
    private double rest = Double.NaN, after = Double.NaN;
    private long first = -1, since, startedAt;
    private Attempt now;
    /** The engine was running already. */
    private boolean running;

    public StartTest() {
        this(0);
    }

    private StartTest(double doubt) {
        this.doubt = doubt;
    }

    /** The same two as in Battery.of */
    public static StartTest with(boolean trusted, double assumed) {
        return new StartTest(trusted ? 0 : Correction.USUAL - assumed);
    }

    public State state() {
        return state;
    }

    public boolean alreadyRunning() {
        return running;
    }

    public double rest() {
        return rest;
    }

    /** What the alternator made of it, NaN before the engine runs. */
    public double after() {
        return after;
    }

    /** The lowest of all tries. */
    public double lowest() {
        double lowest = Double.NaN;
        for (Attempt attempt : attempts) if (!(attempt.lowest > lowest)) lowest = attempt.lowest;
        return lowest;
    }

    public void add(long millis, double volts) {
        if (Double.isNaN(volts)) return;
        if (first < 0) first = millis;
        curve.add(new double[] {(millis - first) / 1000.0, volts});
        switch (state) {
            case RESTING:
                quiet.add(volts);
                if (quiet.size() < 6 || millis - first < 1500) return;
                List<Double> sorted = new ArrayList<>(quiet);
                Collections.sort(sorted);
                rest = sorted.get(sorted.size() / 2);
                if (rest >= 13.2 && rest < 18) running = true;
                state = State.READY;
                return;
            case READY:
                if (volts < rest - FALL) {
                    now = new Attempt();
                    now.lowest = volts;
                    since = millis;
                    attempts.add(now);
                    state = State.CRANKING;
                } else if (charging(volts)) {
                    started(millis, volts);
                }
                return;
            case CRANKING:
                now.lowest = Math.min(now.lowest, volts);
                now.millis = millis - since;
                if (charging(volts)) started(millis, volts);
                // Let go of the key. If the engine runs, the alternator shows it in a moment
                else if (volts > rest - 0.6) state = State.READY;
                return;
            default:
                // It takes the alternator a few seconds to get going
                if (millis - startedAt < 6000) after = Math.max(after, volts);
        }
    }

    private boolean charging(double volts) {
        // An adapter that shows too little would never see the engine running, so the jump upwards has to do
        return volts >= rest + 0.5 && volts + doubt >= 12.9;
    }

    private void started(long millis, double volts) {
        state = State.STARTED;
        startedAt = millis;
        after = volts;
    }

    /** Started, and the alternator has had its time. */
    public boolean done(long millis) {
        return state == State.STARTED && millis - startedAt > 4000;
    }

    /**
     * The lowest voltage that's fine while the starter turns. A cold battery can't give as much, so it's 9.6 V at 20 °C,
     * 9.1 V at freezing point and 8.5 V at -18 °C, like in the tables for battery testers.
     */
    static double limit(double celsius) {
        if (Double.isNaN(celsius)) return 9.6;
        if (celsius >= 20) return 9.6;
        if (celsius >= 0) return 9.1 + 0.5 * celsius / 20;
        return Math.max(8.5, 9.1 + 0.6 * celsius / 18);
    }

    public Grade grade(double celsius) {
        return grade(lowest(), celsius);
    }

    static Grade grade(double lowest, double celsius) {
        double limit = limit(celsius);
        if (Double.isNaN(lowest)) return Grade.TOO_QUICK;
        if (lowest >= limit + 0.5) return Grade.STRONG;
        if (lowest >= limit) return Grade.FAIR;
        return lowest >= limit - 1.2 ? Grade.WEAK : Grade.VERY_WEAK;
    }
}
