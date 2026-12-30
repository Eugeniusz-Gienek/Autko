package io.github.eugeniusz_gienek.autko.car;

/** What the voltage says about the battery and about what charges it. */
public enum Battery {
    UNKNOWN(Level.FINE),
    /** It looks bad, but many adapters measure too low, and nobody has compared this one yet. */
    UNSURE(Level.FINE),
    // The engine is off
    FULL(Level.FINE), PARTLY(Level.LATER), LOW(Level.SOON), EMPTY(Level.SOON),
    // The engine runs
    CHARGING(Level.FINE), CHARGING_LITTLE(Level.FINE), NOT_CHARGING(Level.SOON), TOO_MUCH(Level.SOON);

    public final Level level;

    Battery(Level level) {
        this.level = level;
    }

    /**
     * @param trusted whether the adapter has been compared with something better, see Correction
     * @param assumed how much of these volts has only been added because such adapters are usually wrong, 0 if trusted
     */
    public static Battery of(double volts, boolean running, boolean trusted, double assumed) {
        if (trusted) return of(volts, running);
        double measured = volts - assumed;
        Battery worst = of(measured, running), best = of(volts + Correction.doubt(assumed), running);
        if (worst == TOO_MUCH) return worst;
        // Even if it measures as much too low as they do, it's bad: then it can be said
        if (best.level != Level.FINE && best != TOO_MUCH) return best;
        if (worst.level != Level.FINE) return UNSURE;
        // Fine either way
        Battery battery = of(volts, running);
        return battery.level == Level.FINE ? battery : worst;
    }

    private static Battery of(double volts, boolean running) {
        if (Double.isNaN(volts)) return UNKNOWN;
        // Trucks and some campers have two batteries in a row
        if (volts > 18) volts /= 2;
        if (running) {
            if (volts > 15.3) return TOO_MUCH;
            if (volts >= 13.1) return CHARGING;
            // Many newer cars stop charging for a while on purpose, to save fuel
            return volts >= 12.3 ? CHARGING_LITTLE : NOT_CHARGING;
        }
        // The adapter measures at the socket and not at the battery, and some of the car is awake: a bit less is normal
        if (volts >= 12.35) return FULL;
        if (volts >= 12.05) return PARTLY;
        return volts >= 11.6 ? LOW : EMPTY;
    }
}
