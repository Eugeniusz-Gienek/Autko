package io.github.eugeniusz_gienek.autko.car;

import java.util.Locale;

/**
 * Many adapters measure too low, some by almost a volt: a Vgate iCar Pro S says 11.1 V when it gets 12.0 V. That would
 * make every healthy battery an empty one. The car's own computer measures, too, and better, so Autko compares.
 */
public final class Correction {
    /** As much as adapters are usually wrong. In the middle between the two that have been measured. */
    static final double USUAL = 1.0;
    /** A battery that nothing charges can't have more than this for long. */
    private static final double MOST_RESTING = 13.15;
    /** The computer is a bit further away from the battery than the socket, so some difference is normal. */
    private static final double NORMAL = 0.25, MOST = 1.8;

    private Correction() {
    }

    /**
     * What to add as long as nobody has compared this adapter with anything, 0 if there's no reason to.
     *
     * Two with this name and this version have been measured at 12.0 V: one says 11.1 V, the other 10.9 V. The first one has always the
     * same difference from 9 to 14 V. Others of the kind may be different again, so it's only an assumption. Autko says "about" and "probably"
     * until the car or a multimeter has confirmed it.
     */
    public static double assumed(String name, String version) {
        return name.toLowerCase(Locale.ROOT).contains("vlink") && version.contains("v2.3") ? USUAL : 0;
    }

    /** By how much more it may still be than what's shown, with something assumed or without. */
    static double doubt(double assumed) {
        return assumed > 0 ? 0 : USUAL;
    }

    /** Whether it makes sense together with what's known: with too much on a resting battery, the adapter can't be that wrong. */
    static boolean plausible(double volts, boolean running) {
        return Double.isNaN(volts) || volts > 18 || volts <= (running ? 15.2 : MOST_RESTING);
    }

    /**
     * What to add to the adapter's volts from now on. NaN if the difference says nothing.
     *
     * @param offset see Check.offset
     */
    public static double learned(double offset) {
        if (Double.isNaN(offset) || offset > MOST || offset < -1) return Double.NaN;
        return offset < NORMAL ? 0 : Math.round(offset * 20) / 20.0;
    }
}
