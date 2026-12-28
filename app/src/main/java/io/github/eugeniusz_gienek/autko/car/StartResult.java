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

    public static StartResult of(StartTest test, double celsius, boolean trusted) {
        StartResult result = new StartResult();
        result.time = System.currentTimeMillis();
        result.rest = test.rest();
        result.lowest = test.lowest();
        result.after = test.after();
        result.tries = test.attempts.size();
        for (StartTest.Attempt attempt : test.attempts) result.longest = Math.max(result.longest, attempt.millis / 1000.0);
        result.started = test.state() == StartTest.State.STARTED;
        result.grade = test.grade(celsius);
        if (!trusted && result.weak() && !weak(StartTest.grade(result.lowest + Correction.USUAL, celsius))) result.grade = StartTest.Grade.UNSURE;
        return result;
    }

    private static boolean weak(StartTest.Grade grade) {
        return grade == StartTest.Grade.WEAK || grade == StartTest.Grade.VERY_WEAK;
    }

    public boolean weak() {
        return weak(grade);
    }

    public Level level() {
        if (weak() || !started) return Level.SOON;
        return tries > 1 || grade == StartTest.Grade.FAIR || grade == StartTest.Grade.UNSURE ? Level.LATER : Level.FINE;
    }
}
