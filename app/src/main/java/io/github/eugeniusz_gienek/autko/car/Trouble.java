package io.github.eugeniusz_gienek.autko.car;

/**
 * What can be wrong with a car, as far as its owner needs to know: a few dozen groups instead of 9533 codes.
 * Which code belongs where is in codes.tsv (made by tools/make-codes.py), the words are in the string resources.
 */
public enum Trouble {
    MISFIRE(Level.SOON),
    IGNITION(Level.SOON),
    LEAN(Level.SOON),
    RICH(Level.SOON),
    OXYGEN(Level.LATER),
    CATALYST(Level.LATER),
    EVAPORATION(Level.LATER),
    EGR(Level.LATER),
    AIR(Level.SOON),
    THROTTLE(Level.SOON),
    COOLANT(Level.SOON),
    OVERHEATING(Level.STOP),
    FAN(Level.SOON),
    OIL_PRESSURE(Level.STOP),
    OIL(Level.SOON),
    ROTATION(Level.SOON),
    TIMING(Level.SOON),
    KNOCK(Level.LATER),
    INJECTOR(Level.SOON),
    FUEL(Level.SOON),
    TURBO(Level.SOON),
    GLOW(Level.LATER),
    SOOT(Level.SOON),
    NITROGEN(Level.SOON),
    EXHAUST(Level.LATER),
    SECONDARY_AIR(Level.LATER),
    IDLE(Level.LATER),
    CHARGING(Level.SOON),
    STARTER(Level.SOON),
    SPEED(Level.SOON),
    BRAKE_SWITCH(Level.SOON),
    BRAKES(Level.SOON),
    STEERING(Level.SOON),
    TYRES(Level.LATER),
    AIRBAG(Level.SOON),
    CLIMATE(Level.LATER),
    COMFORT(Level.LATER),
    GEARBOX(Level.SOON),
    GEARBOX_HOT(Level.STOP),
    NETWORK(Level.SOON),
    COMPUTER(Level.SOON),
    KEY(Level.SOON),
    HIGH_VOLTAGE(Level.SOON),
    FUEL_LEVEL(Level.LATER),
    MAKER(Level.SOON),
    OTHER(Level.SOON),
    LAMP_ONLY(Level.SOON);

    /** How bad it usually is. */
    public final Level level;

    Trouble(Level level) {
        this.level = level;
    }
}
