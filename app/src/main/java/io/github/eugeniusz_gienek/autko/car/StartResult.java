package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** What's left of a starting test: the numbers, and what they mean. */
public final class StartResult {
    private static final double SLOW = 3;

    public long time;
    /** Which car it was, empty if it hasn't told. */
    public String vin = "";
    /** At rest, while the starter turned, in the very first moment, and with the engine running. */
    public double rest = Double.NaN, lowest = Double.NaN, deepest = Double.NaN, after = Double.NaN;
    /** Seconds and volts around the start, for the picture. Empty if it's from an older Autko. */
    public final List<double[]> curve = new ArrayList<>();
    /** The longest try, in seconds. */
    public double longest;
    public int tries;
    public boolean started;
    public StartTest.Grade grade = StartTest.Grade.TOO_QUICK;
    /** Nobody has compared the adapter with anything yet. */
    public boolean about;
    /** By how much it may have been more, then. */
    public double doubt;

    /** The same as in StartTest.with */
    public static StartResult of(StartTest test, double celsius, boolean trusted, double assumed, double lost) {
        test.end();
        StartResult result = new StartResult();
        result.time = System.currentTimeMillis();
        result.rest = test.rest();
        result.lowest = test.lowest();
        result.deepest = test.deepest();
        result.draw(test);
        result.after = test.after();
        result.tries = test.attempts.size();
        for (StartTest.Attempt attempt : test.attempts) result.longest = Math.max(result.longest, attempt.millis / 1000.0);
        result.started = test.state() == StartTest.State.STARTED;
        result.grade = test.grade(celsius);
        if (trusted && lost == 0) return result;
        if (trusted) assumed = 0;
        result.about = true;
        result.doubt = (trusted ? 0 : Correction.doubt(assumed)) + lost;
        // Bad if the adapter is right, but fine if it's wrong as usual? Then nobody knows
        StartTest.Grade best = StartTest.grade(result.lowest + result.doubt, celsius);
        if (weak(best)) result.grade = best;
        else if (weak(StartTest.grade(result.lowest - assumed, celsius))) result.grade = StartTest.Grade.UNSURE;
        return result;
    }

    /** From a second before the first try until the end, but not more points than a phone has room for. */
    private void draw(StartTest test) {
        if (test.curve.isEmpty()) return;
        double from = 0, to = test.curve.get(test.curve.size() - 1)[0];
        for (double[] point : test.curve) {
            if (point[1] > rest - 1) continue;
            from = Math.max(0, point[0] - 1);
            break;
        }
        double step = (to - from) / 120;
        double[] low = null, high = null;
        for (double[] point : test.curve) {
            if (point[0] < from) continue;
            if (low != null && point[0] - Math.min(low[0], high[0]) > step) {
                add(low, high, from);
                low = high = null;
            }
            // The lowest and the highest of every piece, so that no dip gets lost
            if (low == null || point[1] < low[1]) low = point;
            if (high == null || point[1] > high[1]) high = point;
        }
        if (low != null) add(low, high, from);
    }

    private void add(double[] low, double[] high, double from) {
        double[] one = low[0] <= high[0] ? low : high, two = one == low ? high : low;
        curve.add(new double[] {one[0] - from, one[1]});
        if (two != one) curve.add(new double[] {two[0] - from, two[1]});
    }

    /** The same for a message that can only hold text: the lowest of every so many seconds, about 60 in all at most. */
    public double[] even(double every) {
        double[] even = new double[(int) (curve.get(curve.size() - 1)[0] / every + 0.001) + 1];
        Arrays.fill(even, Double.NaN);
        for (double[] point : curve) {
            int at = Math.min(even.length - 1, (int) (point[0] / every + 0.001));
            if (!(point[1] > even[at])) even[at] = point[1];
        }
        // A slower adapter leaves gaps
        for (int i = 1; i < even.length; i++) if (Double.isNaN(even[i])) even[i] = even[i - 1];
        return even;
    }

    public double every() {
        return Math.max(1, Math.ceil(curve.get(curve.size() - 1)[0] / 6 - 0.001)) / 10;
    }

    private static boolean weak(StartTest.Grade grade) {
        return grade == StartTest.Grade.WEAK || grade == StartTest.Grade.VERY_WEAK;
    }

    public boolean weak() {
        return weak(grade);
    }

    /** A healthy engine catches within a second or two. */
    public boolean slow() {
        return longest >= SLOW;
    }

    /** The car has been driven or charged not long ago, and the battery looks better than it is. */
    public boolean fresh() {
        return rest + doubt >= 12.85;
    }

    /** Fine if this adapter is like others of its kind, which is likely but not certain. */
    public boolean probablyFine() {
        return grade == StartTest.Grade.UNSURE && doubt < 0.01;
    }

    public Level level() {
        if (weak() || !started || tries > 1) return Level.SOON;
        return slow() || grade == StartTest.Grade.FAIR || grade == StartTest.Grade.UNSURE && !probablyFine() ? Level.LATER : Level.FINE;
    }
}
