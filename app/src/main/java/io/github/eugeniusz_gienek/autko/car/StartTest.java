package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Watches the voltage while somebody starts the engine. The starter is by far the hardest work that a battery has, so
 * how deep the voltage falls says more than any number measured at rest.
 *
 * In the first moment the starter stands still and takes far more than later. That pulls down every battery, a new one too,
 * and a fast adapter sees it. The usual limit of 9.6 V is about the time after that, while the starter turns. So the first
 * moment gets measured, but it doesn't count.
 */
public final class StartTest {
    public enum State { RESTING, READY, CRANKING, STARTED }

    public enum Grade { STRONG, FAIR, WEAK, VERY_WEAK, TOO_QUICK, /** Weak, but maybe it's only the adapter that measures too low. */ UNSURE,
        /** From Autko 0.3.2 and older, which took the first moment for the whole. */ OLD }

    /** One try of the starter. */
    public static final class Attempt {
        /** While the starter turned, and in the very first moment. NaN if it was over before that. */
        public double lowest = Double.NaN, deepest;
        public long millis;
        /** Milliseconds and volts, without the first moment. */
        private final List<double[]> turning = new ArrayList<>();

        private double mean() {
            double sum = 0;
            for (double[] each : turning) sum += each[1];
            return sum / turning.size();
        }

        /** The lowest that it was for a quarter of a second. Each cylinder makes a small wave of its own, and that evens it out. */
        private void lowest() {
            for (int from = 0; from < turning.size(); from++) {
                double sum = 0;
                int count = 0, to = from;
                while (to < turning.size() && turning.get(to)[0] - turning.get(from)[0] <= WAVE) {
                    sum += turning.get(to++)[1];
                    count++;
                }
                // The end is only a part of a wave. If it was that short, the part has to do
                if (from == 0 || to < turning.size()) if (!(sum / count > lowest)) lowest = sum / count;
            }
        }
    }

    private static final double FALL = 1.0;
    /** Milliseconds until the starter turns, and how long a few cylinders take. */
    private static final int FIRST_MOMENT = 300, WAVE = 250;

    /** By how much the adapter may be measuring too low, if nobody knows. */
    private final double doubt;

    /** Seconds and volts, all of it. */
    public final List<double[]> curve = new ArrayList<>();
    public final List<Attempt> attempts = new ArrayList<>();
    private final List<Double> quiet = new ArrayList<>();
    private State state = State.RESTING;
    /** What it was just now without the starter, and since the last try. */
    private double level, settled = Double.NaN;
    private double rest = Double.NaN, after = Double.NaN;
    private long first = -1, last, since, startedAt, rising;
    private Attempt now;
    /** The engine was running already. */
    private boolean running;

    public StartTest() {
        this(0);
    }

    private StartTest(double doubt) {
        this.doubt = doubt;
    }

    /** The first two are the same as in Battery.of, and the last one is from Check.lost */
    public static StartTest with(boolean trusted, double assumed, double lost) {
        return new StartTest((trusted ? 0 : Correction.doubt(assumed)) + lost);
    }

    public State state() {
        return state;
    }

    /** So much voltage usually comes from the alternator. */
    public boolean alreadyRunning() {
        return running;
    }

    /** The car says that its engine is off. Then it's a battery just after a drive or at a charger, or an adapter that measures too high. */
    public void standing() {
        running = false;
    }

    public double rest() {
        return rest;
    }

    /** What the alternator made of it, NaN before the engine runs. */
    public double after() {
        return after;
    }

    /** The lowest of all tries while the starter turned, NaN if it was too quick for that. */
    public double lowest() {
        double lowest = Double.NaN;
        for (Attempt attempt : attempts) if (!Double.isNaN(attempt.lowest) && !(attempt.lowest > lowest)) lowest = attempt.lowest;
        return lowest;
    }

    /** The very first moment included. */
    public double deepest() {
        double deepest = Double.NaN;
        for (Attempt attempt : attempts) if (!(attempt.deepest > deepest)) deepest = attempt.deepest;
        return deepest;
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
                level = rest;
                last = millis;
                state = State.READY;
                return;
            case READY:
                if (volts < level - FALL) {
                    now = new Attempt();
                    now.deepest = volts;
                    since = millis;
                    rising = -1;
                    attempts.add(now);
                    state = State.CRANKING;
                } else if (charging(volts)) {
                    started(millis, volts);
                } else {
                    // Lights and the like pull it down slowly or a little, the starter does it at once
                    level += (volts - level) * (1 - Math.exp((last - millis) / 500.0));
                    if (!(volts > settled)) settled = volts;
                }
                last = millis;
                return;
            case CRANKING:
                now.deepest = Math.min(now.deepest, volts);
                if (charging(volts)) {
                    turned(rising < 0 ? millis : rising);
                    started(millis, volts);
                    return;
                }
                boolean turning = millis - since >= FIRST_MOMENT;
                double steady = now.turning.isEmpty() ? Double.NaN : now.mean();
                // The starter lets go, and the voltage jumps up. It doesn't have to reach the old level for that, after so much work
                double up = Double.isNaN(steady) ? level - 0.5 : steady + 0.55 * (level - steady);
                if (volts > up) {
                    if (rising < 0) {
                        rising = millis;
                        return;
                    }
                    turned(rising);
                    level = settled = volts;
                    last = millis;
                    state = State.READY;
                    return;
                }
                rising = -1;
                if (turning) now.turning.add(new double[] {millis, volts});
                now.millis = millis - since;
                return;
            default:
                // It takes the alternator a few seconds to get going
                if (millis - startedAt < 6000) after = Math.max(after, volts);
        }
    }

    private boolean charging(double volts) {
        // An adapter that shows too little would never see the engine running, so the jump upwards has to do
        if (volts >= rest + 0.5 && volts + doubt >= 12.9) return true;
        // Just after a drive a battery rests higher, and some alternators don't go much above that. After a try no battery gets there alone
        return !attempts.isEmpty() && volts + doubt >= 13.2 && (doubt < 0.01 || volts >= settled + 0.8);
    }

    private void turned(long millis) {
        now.millis = millis - since;
        now.lowest();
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

    /** Nobody waits any longer, maybe in the middle of a try. */
    public void end() {
        if (state != State.CRANKING) return;
        now.lowest();
        state = State.READY;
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
