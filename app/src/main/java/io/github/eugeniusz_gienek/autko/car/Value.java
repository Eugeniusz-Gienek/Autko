package io.github.eugeniusz_gienek.autko.car;

/** The values that every car may tell about itself (SAE J1979, service 01), and how to read them. */
public enum Value {
    LOAD(0x04, 1, "%"), COOLANT(0x05, 1, "°C"),
    TRIM_SHORT_1(0x06, 1, "%"), TRIM_LONG_1(0x07, 1, "%"), TRIM_SHORT_2(0x08, 1, "%"), TRIM_LONG_2(0x09, 1, "%"),
    FUEL_PRESSURE(0x0A, 1, "kPa"), MANIFOLD(0x0B, 1, "kPa"), RPM(0x0C, 2, "/min"), SPEED(0x0D, 1, "km/h"),
    TIMING(0x0E, 1, "°"), INTAKE_AIR(0x0F, 1, "°C"), AIR_FLOW(0x10, 2, "g/s"), THROTTLE(0x11, 1, "%"),
    O2_1(0x14, 2, "V"), O2_2(0x15, 2, "V"), O2_3(0x16, 2, "V"), O2_4(0x17, 2, "V"),
    O2_5(0x18, 2, "V"), O2_6(0x19, 2, "V"), O2_7(0x1A, 2, "V"), O2_8(0x1B, 2, "V"),
    RUNNING(0x1F, 2, "s"), KM_WITH_LAMP(0x21, 2, "km"), RAIL_RELATIVE(0x22, 2, "kPa"), RAIL(0x23, 2, "kPa"),
    LAMBDA_1(0x24, 4, "λ"), LAMBDA_2(0x25, 4, "λ"), LAMBDA_5(0x28, 4, "λ"), LAMBDA_6(0x29, 4, "λ"),
    EGR(0x2C, 1, "%"), EGR_ERROR(0x2D, 1, "%"), PURGE(0x2E, 1, "%"), FUEL_LEVEL(0x2F, 1, "%"),
    WARM_UPS(0x30, 1, ""), KM_SINCE_CLEARED(0x31, 2, "km"), BAROMETER(0x33, 1, "kPa"),
    LAMBDA_1_CURRENT(0x34, 4, "λ"), LAMBDA_2_CURRENT(0x35, 4, "λ"), LAMBDA_5_CURRENT(0x38, 4, "λ"), LAMBDA_6_CURRENT(0x39, 4, "λ"),
    CATALYST_1(0x3C, 2, "°C"), CATALYST_2(0x3D, 2, "°C"), CATALYST_3(0x3E, 2, "°C"), CATALYST_4(0x3F, 2, "°C"),
    VOLTAGE(0x42, 2, "V"), LOAD_ABSOLUTE(0x43, 2, "%"), LAMBDA_WANTED(0x44, 2, "λ"),
    THROTTLE_RELATIVE(0x45, 1, "%"), OUTSIDE(0x46, 1, "°C"), THROTTLE_B(0x47, 1, "%"),
    PEDAL_D(0x49, 1, "%"), PEDAL_E(0x4A, 1, "%"), THROTTLE_WANTED(0x4C, 1, "%"),
    MINUTES_WITH_LAMP(0x4D, 2, "min"), MINUTES_SINCE_CLEARED(0x4E, 2, "min"), ETHANOL(0x52, 1, "%"),
    RAIL_ABSOLUTE(0x59, 2, "kPa"), PEDAL(0x5A, 1, "%"), HYBRID_BATTERY(0x5B, 1, "%"), OIL(0x5C, 1, "°C"),
    INJECTION(0x5D, 2, "°"), FUEL_RATE(0x5E, 2, "l/h"), TORQUE_WANTED(0x61, 1, "%"), TORQUE(0x62, 1, "%"),
    TORQUE_REFERENCE(0x63, 2, "Nm"), ODOMETER(0xA6, 4, "km");

    public final int pid;
    /** How many bytes it takes at least. */
    final int bytes;
    public final String unit;

    Value(int pid, int bytes, String unit) {
        this.pid = pid;
        this.bytes = bytes;
        this.unit = unit;
    }

    public static Value of(int pid) {
        for (Value value : values()) if (value.pid == pid) return value;
        return null;
    }

    /** @param d the bytes behind the PID. NaN if there are too few */
    public double read(int... d) {
        if (d.length < bytes) return Double.NaN;
        int a = d[0], word = bytes > 1 ? a << 8 | d[1] : 0;
        switch (this) {
            case COOLANT: case INTAKE_AIR: case OUTSIDE: case OIL: return a - 40;
            case TRIM_SHORT_1: case TRIM_LONG_1: case TRIM_SHORT_2: case TRIM_LONG_2: case EGR_ERROR: return a / 1.28 - 100;
            case FUEL_PRESSURE: return a * 3;
            case MANIFOLD: case SPEED: case BAROMETER: case WARM_UPS: return a;
            case RPM: return word / 4.0;
            case TIMING: return a / 2.0 - 64;
            case AIR_FLOW: return word / 100.0;
            case O2_1: case O2_2: case O2_3: case O2_4: case O2_5: case O2_6: case O2_7: case O2_8: return a / 200.0;
            case RUNNING: case KM_WITH_LAMP: case KM_SINCE_CLEARED: case MINUTES_WITH_LAMP: case MINUTES_SINCE_CLEARED:
            case TORQUE_REFERENCE: return word;
            case RAIL_RELATIVE: return word * 0.079;
            case RAIL: case RAIL_ABSOLUTE: return word * 10;
            case LAMBDA_1: case LAMBDA_2: case LAMBDA_5: case LAMBDA_6:
            case LAMBDA_1_CURRENT: case LAMBDA_2_CURRENT: case LAMBDA_5_CURRENT: case LAMBDA_6_CURRENT:
            case LAMBDA_WANTED: return word / 32768.0;
            case CATALYST_1: case CATALYST_2: case CATALYST_3: case CATALYST_4: return word / 10.0 - 40;
            case VOLTAGE: return word / 1000.0;
            case LOAD_ABSOLUTE: return word * 100 / 255.0;
            case INJECTION: return word / 128.0 - 210;
            case FUEL_RATE: return word / 20.0;
            case TORQUE_WANTED: case TORQUE: return a - 125;
            case ODOMETER: return ((long) a << 24 | d[1] << 16 | d[2] << 8 | d[3]) / 10.0;
            default: return a * 100 / 255.0;
        }
    }

    /** How many digits after the point make sense. */
    public int digits() {
        switch (unit) {
            case "V": case "λ": return 2;
            case "g/s": case "l/h": return 1;
            case "°": return 1;
            default: return this == TRIM_SHORT_1 || this == TRIM_LONG_1 || this == TRIM_SHORT_2 || this == TRIM_LONG_2 ? 1 : 0;
        }
    }
}
