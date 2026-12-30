package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.List;

/**
 * How something changes from drive to drive. A single number can be odd for many reasons, so nothing gets said before several
 * drives agree. A wrong alarm costs more trust than a late one, and the car's own computer is still there for the sudden things.
 */
public final class Trend {
    public enum Kind {
        /** Volts before the start, volts while the starter turns, volts from the alternator. */
        REST, STARTING, CHARGING,
        /** Percent of fuel, more or less than planned. */
        TRIM,
        /** The hottest of the coolant in each drive. */
        HEAT
    }

    public enum Says {
        /** Not enough drives yet. */
        EARLY,
        /** This car, or this way of using Autko, never brings any. */
        NOTHING,
        STEADY,
        LESS_CHARGED, FADING, CHARGES_LESS, CHARGES_TOO_MUCH, TOO_RICH, TOO_LEAN, STAYS_COLD, GETS_HOTTER
    }

    /** How many drives in the end have to agree, and how many earlier ones it takes to know what's usual. */
    static final int AGREE = 3, USUAL = 5;
    /** Nobody drives three times in one hour to find out something about a battery. */
    private static final long DAY = 24 * 3600 * 1000L;

    public final Kind kind;
    /** When, and how much. The oldest first. */
    public final List<double[]> points = new ArrayList<>();
    public Says says = Says.EARLY;
    public Level level = Level.FINE;
    /** The newest ones and the ones before, each the one in the middle. NaN if there aren't enough. */
    public double recent = Double.NaN, usual = Double.NaN;

    private Trend(Kind kind) {
        this.kind = kind;
    }

    /** How many drives it takes until it can say something. */
    public int needs() {
        return kind == Kind.TRIM || kind == Kind.HEAT ? AGREE : AGREE + USUAL;
    }

    private void says(Says says, Level level) {
        this.says = says;
        this.level = level;
    }

    public static List<Trend> of(List<Drive> drives) {
        List<Trend> all = new ArrayList<>();
        for (Kind kind : Kind.values()) all.add(of(kind, drives));
        return all;
    }

    /** The worst of them. */
    public static Level level(List<Trend> trends) {
        Level worst = Level.FINE;
        for (Trend trend : trends) if (trend.level.compareTo(worst) > 0) worst = trend.level;
        return worst;
    }

    private static Trend of(Kind kind, List<Drive> drives) {
        Trend trend = new Trend(kind);
        List<Double> judged = new ArrayList<>();
        boolean compared = false, volts = kind == Kind.REST || kind == Kind.STARTING || kind == Kind.CHARGING;
        for (Drive drive : drives) compared |= !drive.about;
        for (Drive drive : drives) {
            // Since the adapter has been compared it says something else. That's no change of the car
            if (volts && compared && drive.about) continue;
            double shown = Double.NaN, counts;
            switch (kind) {
                case REST:
                    // Just after another drive a battery always looks good
                    shown = drive.rest < 12.85 ? drive.rest : Double.NaN;
                    counts = shown;
                    break;
                case STARTING:
                    shown = drive.lowest;
                    // In the cold every battery gives less, and that's allowed
                    counts = shown - StartTest.limit(drive.outside);
                    break;
                case CHARGING:
                    if (drive.seconds >= 180) shown = drive.charging;
                    counts = shown;
                    break;
                case TRIM:
                    shown = counts = drive.trim;
                    break;
                default:
                    // On the way to the baker's no engine gets warm
                    if (drive.seconds >= 900) shown = drive.hottest;
                    counts = shown;
            }
            if (Double.isNaN(shown)) continue;
            trend.points.add(new double[] {drive.began, shown});
            judged.add(counts);
        }
        int count = judged.size();
        if (count == 0) {
            // After so many it won't come any more. The battery's ones only need Autko to be there before the start
            if (drives.size() >= AGREE + USUAL && kind != Kind.REST && kind != Kind.STARTING) trend.says = Says.NOTHING;
            return trend;
        }
        if (count < trend.needs()) return trend;
        double first = trend.points.get(0)[0], last = trend.points.get(count - 1)[0];
        double recent = middle(judged, count - AGREE, count), usual = middle(judged, 0, count - AGREE);
        trend.recent = middle(trend.points, count - AGREE, count);
        trend.usual = trend.middleOf(count - AGREE);
        // Each of them has to be clearly on the same side, or it's only chance
        double clearly = kind == Kind.HEAT ? 5 : kind == Kind.REST ? 0.15 : 0.25;
        boolean below = !Double.isNaN(usual), above = below;
        for (int i = count - AGREE; i < count; i++) {
            below &= judged.get(i) <= usual - clearly;
            above &= judged.get(i) >= usual + clearly;
        }
        boolean weeks = last - first >= 7 * DAY;
        trend.says = Says.STEADY;
        switch (kind) {
            case REST:
                if (weeks && below && usual - recent >= 0.25 && recent < 12.3) trend.says(Says.LESS_CHARGED, Level.LATER);
                break;
            case STARTING:
                // Clearly deeper than before, and not much left to the limit. A strong one may become a bit less strong
                if (weeks && below && usual - recent >= 0.4 && recent < 0.6) trend.says(Says.FADING, Level.LATER);
                break;
            case CHARGING:
                // Newer cars charge with more or less on purpose, so only a clear change counts
                if (recent > 15.2) trend.says(Says.CHARGES_TOO_MUCH, Level.SOON);
                else if (weeks && below && usual - recent >= 0.5 && recent < 13.4) trend.says(Says.CHARGES_LESS, Level.LATER);
                break;
            case TRIM: {
                // Up to 10 % is everyday life. From about 25 % on the car itself writes a code down
                boolean all = true;
                for (int i = count - AGREE; i < count; i++) all &= Math.abs(judged.get(i)) >= 10 && judged.get(i) > 0 == recent > 0;
                if (all) trend.says(recent < 0 ? Says.TOO_RICH : Says.TOO_LEAN, Math.abs(recent) >= 20 ? Level.SOON : Level.LATER);
                break;
            }
            default: {
                boolean cold = true;
                for (int i = count - AGREE; i < count; i++) cold &= judged.get(i) < 72;
                if (cold) trend.says(Says.STAYS_COLD, Level.LATER);
                else if (weeks && above && count >= AGREE + USUAL && recent - usual >= 8 && recent >= 106) trend.says(Says.GETS_HOTTER, Level.SOON);
            }
        }
        return trend;
    }

    private double middleOf(int before) {
        return before == 0 ? Double.NaN : middle(points, 0, before);
    }

    private static double middle(List<?> all, int from, int to) {
        double[] some = new double[to - from];
        for (int i = from; i < to; i++) {
            Object each = all.get(i);
            some[i - from] = each instanceof double[] ? ((double[]) each)[1] : (Double) each;
        }
        return Sheet.median(some);
    }

    /** Whether most drives are too short for the battery. That's no fault, but good to know. */
    public static boolean shortTrips(List<Drive> drives) {
        if (drives.size() < 8) return false;
        int few = 0;
        for (Drive drive : drives.subList(drives.size() - 8, drives.size())) if (drive.seconds < 600) few++;
        return few >= 6;
    }
}
