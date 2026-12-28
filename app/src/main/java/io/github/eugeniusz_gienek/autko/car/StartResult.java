package io.github.eugeniusz_gienek.autko.car;

/** What's left of a starting test: the numbers, and what they mean. */
public final class StartResult {
    public long time;
    /** Which car it was, empty if it hasn't told. */
    public String vin = "";
    public double rest = Double.NaN, lowest = Double.NaN, after = Double.NaN;
    /** The longest try, in seconds. */
    public double longest;
    public int tries;
    public boolean started;
    public StartTest.Grade grade = StartTest.Grade.TOO_QUICK;
    /** Nobody has compared the adapter with anything yet. */
    public boolean about;
    /** By how much it may have been more, then. */
    public double doubt;

    /** The same two as in Battery.of */
    public static StartResult of(StartTest test, double celsius, boolean trusted, double assumed) {
        StartResult result = new StartResult();
        result.time = System.currentTimeMillis();
        result.rest = test.rest();
        result.lowest = test.lowest();
        result.after = test.after();
        result.tries = test.attempts.size();
        for (StartTest.Attempt attempt : test.attempts) result.longest = Math.max(result.longest, attempt.millis / 1000.0);
        result.started = test.state() == StartTest.State.STARTED;
        result.grade = test.grade(celsius);
        if (trusted) return result;
        result.about = true;
        result.doubt = Correction.USUAL - assumed;
        // Bad if the adapter is right, but fine if it's wrong as usual? Then nobody knows
        StartTest.Grade best = StartTest.grade(result.lowest + result.doubt, celsius);
        if (weak(best)) result.grade = best;
        else if (weak(StartTest.grade(result.lowest - assumed, celsius))) result.grade = StartTest.Grade.UNSURE;
        return result;
    }

    private static boolean weak(StartTest.Grade grade) {
        return grade == StartTest.Grade.WEAK || grade == StartTest.Grade.VERY_WEAK;
    }

    public boolean weak() {
        return weak(grade);
    }

    /** Fine if this adapter is like others of its kind, which is likely but not certain. */
    public boolean probablyFine() {
        return grade == StartTest.Grade.UNSURE && doubt < 0.01;
    }

    public Level level() {
        if (weak() || !started) return Level.SOON;
        return tries > 1 || grade == StartTest.Grade.FAIR || grade == StartTest.Grade.UNSURE && !probablyFine() ? Level.LATER : Level.FINE;
    }
}
