package io.github.eugeniusz_gienek.autko.car;

/**
 * Says when the car deserves another whole look. An answer that's an hour old may be wrong: somebody drives off with "Everything looks
 * good", the alternator gives up on the way, and the next thing they read mustn't be the same sentence again.
 */
public final class Lookout {
    /** A whole look is about thirty questions, so without a reason it doesn't happen often. The number of codes is only one. */
    private static final int WHOLE = 5 * 60000, CODES = 30000;
    /** So much is only noise. */
    private static final double NOISE = 0.1;
    /**
     * How long the battery has to look different. While driving that's longer: newer cars stop charging for a moment on purpose, and one
     * wrong alarm is enough that nobody believes the next one. With a dead alternator there's still at least half an hour.
     */
    public static long driving = 120000;
    private static final long STANDING = 30000;

    private long whole, codes, since = -1;
    private boolean soon = true;

    /** There has just been a whole look. */
    public void looked(long now) {
        whole = codes = now;
        since = -1;
        soon = false;
    }

    /** Something has changed, so the next opportunity is the right one. */
    public void soon() {
        soon = true;
    }

    /** Whether it's time to ask how many codes there are. If it says yes, somebody has to do it. */
    public boolean codes(long now) {
        if (now - codes < CODES) return false;
        codes = now;
        return true;
    }

    /**
     * Whether it's time for a whole look.
     *
     * @param volts from the adapter
     * @param car   from the car's computer, NaN if it hasn't been asked
     */
    public boolean due(long now, Check known, double volts, double car, boolean running) {
        if (soon || known.running != running || now - whole >= WHOLE) return true;
        if (Double.isNaN(volts) || same(known, volts - NOISE, car, running) || same(known, volts + NOISE, car, running)) {
            since = -1;
            return false;
        }
        if (since < 0) since = now;
        return now - since >= (running ? driving : STANDING);
    }

    private static boolean same(Check known, double volts, double car, boolean running) {
        // What gets lost on the way to the adapter now is as much as it was then
        if (Double.isNaN(car) && known.lost() > 0) car = volts + known.lost();
        return Check.battery(volts, car, running, known.trusted, known.assumed).level == known.battery().level;
    }
}
