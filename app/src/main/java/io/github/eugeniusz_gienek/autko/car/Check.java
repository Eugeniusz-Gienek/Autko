package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Everything that one look at the car brought. */
public final class Check {
    public enum Step { BATTERY, CAR, CODES, VALUES }

    public interface Progress {
        void at(Step step);
    }

    /** A test that the car does on itself while it drives. */
    public enum Monitor {
        MISFIRE, FUEL, COMPONENTS,
        CATALYST, HEATED_CATALYST, EVAPORATION, SECONDARY_AIR, PETROL_FILTER, OXYGEN, OXYGEN_HEATER, EGR,
        HYDROCARBON_CATALYST, NITROGEN, BOOST, EXHAUST_SENSOR, SOOT_FILTER
    }

    private static final Monitor[] PETROL = {Monitor.CATALYST, Monitor.HEATED_CATALYST, Monitor.EVAPORATION, Monitor.SECONDARY_AIR,
            Monitor.PETROL_FILTER, Monitor.OXYGEN, Monitor.OXYGEN_HEATER, Monitor.EGR};
    private static final Monitor[] DIESEL = {Monitor.HYDROCARBON_CATALYST, Monitor.NITROGEN, null, Monitor.BOOST,
            null, Monitor.EXHAUST_SENSOR, Monitor.SOOT_FILTER, Monitor.EGR};

    public long time;
    public String adapter = "", version = "", protocol = "", vin = "";
    /** Measured by the adapter, NaN if it can't. */
    public double volts = Double.NaN;
    /** The adapter's volts have been compared with something better. */
    public boolean trusted;
    /** How much more the car's own computer measures than the adapter. NaN if it doesn't say. */
    public double offset = Double.NaN;
    public boolean running;
    /** From "Try without a car" or a recording. Nobody shall ever repair anything because of it. */
    public boolean example;
    /** How much of the volts has only been added because such adapters are usually wrong. Doesn't matter if it's trusted. */
    public double assumed;
    /** The engine light, or how the car would like it to be. */
    public boolean lamp;
    public final List<Code> codes = new ArrayList<>();
    public final Map<Value, Double> values = new EnumMap<>(Value.class);
    /** How many codes each computer says it has, and whether it wants the light on. One question is enough to see if that has changed. */
    public String memory = "";
    /** What it was like when the first fault got written down. */
    public String frozenCode = "";
    public final Map<Value, Double> frozen = new EnumMap<>(Value.class);
    /** Whether each test is through. The ones that this car doesn't have are missing. */
    public final Map<Monitor, Boolean> monitors = new EnumMap<>(Monitor.class);

    public double value(Value value) {
        Double known = values.get(value);
        return known == null ? Double.NaN : known;
    }

    public Battery battery() {
        return battery(volts, value(Value.VOLTAGE), running, trusted, assumed);
    }

    static Battery battery(double volts, double car, boolean running, boolean trusted, double assumed) {
        double best = Correction.best(volts, car, running);
        return best > volts ? Battery.of(best, running, true, 0) : Battery.of(volts, running, trusted, assumed);
    }

    /** The same car a while later, when its computers are asleep and only the adapter still says something. No engine runs then. */
    public Check resting(double now) {
        Check later = new Check();
        later.time = System.currentTimeMillis();
        later.adapter = adapter;
        later.version = version;
        later.protocol = protocol;
        later.vin = vin;
        later.volts = now;
        later.trusted = trusted;
        later.assumed = assumed;
        later.example = example;
        later.lamp = lamp;
        later.memory = memory;
        later.codes.addAll(codes);
        later.values.putAll(values);
        // They were about the running engine
        for (Value value : new Value[] {Value.RPM, Value.SPEED, Value.LOAD, Value.MANIFOLD, Value.TIMING, Value.AIR_FLOW, Value.RUNNING, Value.FUEL_RATE, Value.VOLTAGE}) {
            later.values.remove(value);
        }
        // What gets lost on the way to the adapter is still the same
        if (lost() > 0) later.values.put(Value.VOLTAGE, now + lost());
        later.frozenCode = frozenCode;
        later.frozen.putAll(frozen);
        later.monitors.putAll(monitors);
        return later;
    }

    /** See memory. Null if the car doesn't answer right now. */
    public static String memory(Elm elm) throws IOException {
        try {
            return memory(elm.car("0101"));
        } catch (Elm.Silent e) {
            return null;
        }
    }

    private static String memory(List<Reply> replies) {
        // They may answer in any order
        java.util.TreeSet<String> all = new java.util.TreeSet<>();
        for (Reply reply : replies) all.add(reply.from + " " + reply.at(2));
        return all.isEmpty() ? null : all.toString();
    }

    /** The adapter's volts, or the car's own if the adapter clearly gets less. */
    public double best() {
        return Correction.best(volts, value(Value.VOLTAGE), running);
    }

    /** How much less the adapter gets than the car has, 0 if that's nothing special. */
    public double lost() {
        return Double.isNaN(volts) ? 0 : best() - volts;
    }

    /** Takes the assumption back if it makes no sense. */
    public void sensible() {
        if (trusted || assumed == 0 || Correction.plausible(volts, running)) return;
        volts -= assumed;
        assumed = 0;
    }

    /** @throws Elm.Silent if only the adapter answered: then there's still the voltage, see before() */
    public static Check of(Elm elm, Check before, Progress progress) throws IOException {
        Check check = before != null ? before : before(elm, progress);
        progress.at(Step.CAR);
        elm.greetCar();
        check.protocol = elm.protocol();
        Set<Value> supported = supported(elm);
        check.running = one(elm, Value.RPM, supported) > 300;

        progress.at(Step.CODES);
        List<Reply> replies = elm.car("0101");
        String memory = memory(replies);
        if (memory != null) check.memory = memory;
        for (Reply reply : replies) {
            if ((reply.at(2) & 0x80) != 0) check.lamp = true;
            // The one with the most tests is the engine's
            Map<Monitor, Boolean> tests = monitors(reply);
            if (tests.size() > check.monitors.size()) {
                check.monitors.clear();
                check.monitors.putAll(tests);
            }
        }
        codes(elm, "03", Code.Kind.STORED, check.codes);
        codes(elm, "07", Code.Kind.PENDING, check.codes);
        // Only newer cars know that one
        if (elm.can()) codes(elm, "0A", Code.Kind.PERMANENT, check.codes);

        progress.at(Step.VALUES);
        for (Value value : supported) {
            double read = one(elm, value, supported);
            if (!Double.isNaN(read)) check.values.put(value, read);
        }
        check.running = check.value(Value.RPM) > 300;
        for (Code code : check.codes) {
            if (code.kind == Code.Kind.STORED) {
                check.freezeFrame(elm);
                break;
            }
        }
        check.vin = vin(elm);
        // Both at the same time, as well as it goes
        double first = elm.uncorrected(), car = one(elm, Value.VOLTAGE, supported), second = elm.uncorrected();
        if (Math.abs(first - second) < 0.15) check.offset = car - (first + second) / 2;
        // With the engine running, that's what counts. Without it the first one was better, with less switched on
        if (check.running) {
            double volts = elm.volts();
            if (!Double.isNaN(volts)) check.volts = volts;
        }
        return check;
    }

    /** What works without the car's computers: the battery. */
    public static Check before(Elm elm, Progress progress) throws IOException {
        progress.at(Step.BATTERY);
        Check check = new Check();
        check.time = System.currentTimeMillis();
        check.version = elm.version();
        check.volts = elm.volts();
        return check;
    }

    static void codes(Elm elm, String service, Code.Kind kind, List<Code> into) throws IOException {
        for (Reply reply : elm.car(service)) {
            // CAN says first how many there are. The others fill up with zeros
            for (int i = elm.can() ? 2 : 1; i + 1 < reply.data.length; i += 2) {
                if ((reply.data[i] | reply.data[i + 1]) == 0) continue;
                String name = Code.name(reply.data[i], reply.data[i + 1]);
                boolean known = false;
                for (Code code : into) known |= code.name.equals(name) && (code.kind == kind || code.kind == Code.Kind.STORED) && code.from.equals(reply.from);
                if (!known) into.add(new Code(name, kind, reply.from));
            }
        }
    }

    /** Which values this car has, by its own account: a bit for each. */
    public static Set<Value> supported(Elm elm) throws IOException {
        Set<Value> all = new LinkedHashSet<>();
        for (int block = 0; block <= 0xA0; block += 0x20) {
            boolean more = false;
            for (Reply reply : elm.car(String.format("01%02X", block))) {
                for (int bit = 1; bit <= 32; bit++) {
                    if ((reply.at(2 + (bit - 1) / 8) >> 7 - (bit - 1) % 8 & 1) == 0) continue;
                    if (bit == 32) more = true;
                    Value value = Value.of(block + bit);
                    if (value != null) all.add(value);
                }
            }
            if (!more) break;
        }
        return all;
    }

    /** One value, or NaN. If several computers answer, the engine's comes first. */
    public static double one(Elm elm, Value value, Set<Value> supported) throws IOException {
        if (!supported.contains(value)) return Double.NaN;
        for (Reply reply : elm.car(String.format("01%02X", value.pid))) {
            double read = value.read(java.util.Arrays.copyOfRange(reply.data, 2, Math.max(2, reply.data.length)));
            if (!Double.isNaN(read)) return read;
        }
        return Double.NaN;
    }

    static Map<Monitor, Boolean> monitors(Reply reply) {
        Map<Monitor, Boolean> tests = new EnumMap<>(Monitor.class);
        int b = reply.at(3), there = reply.at(4), open = reply.at(5);
        Monitor[] always = {Monitor.MISFIRE, Monitor.FUEL, Monitor.COMPONENTS};
        for (int i = 0; i < 3; i++) if ((b >> i & 1) != 0) tests.put(always[i], (b >> i + 4 & 1) == 0);
        Monitor[] some = (b & 8) == 0 ? PETROL : DIESEL;
        for (int i = 0; i < 8; i++) if (some[i] != null && (there >> i & 1) != 0) tests.put(some[i], (open >> i & 1) == 0);
        return tests;
    }

    private void freezeFrame(Elm elm) throws IOException {
        for (Reply reply : elm.car("020200")) {
            if (reply.data.length >= 5 && (reply.at(3) | reply.at(4)) != 0) frozenCode = Code.name(reply.at(3), reply.at(4));
        }
        if (frozenCode.isEmpty()) return;
        Value[] interesting = {Value.RPM, Value.SPEED, Value.LOAD, Value.COOLANT, Value.INTAKE_AIR, Value.THROTTLE, Value.MANIFOLD,
                Value.AIR_FLOW, Value.TRIM_SHORT_1, Value.TRIM_LONG_1, Value.RUNNING, Value.VOLTAGE};
        for (Value value : interesting) {
            if (!values.containsKey(value)) continue;
            for (Reply reply : elm.car(String.format("02%02X00", value.pid))) {
                double read = value.read(java.util.Arrays.copyOfRange(reply.data, Math.min(3, reply.data.length), reply.data.length));
                if (!Double.isNaN(read)) {
                    frozen.put(value, read);
                    break;
                }
            }
        }
    }

    static String vin(Elm elm) throws IOException {
        StringBuilder vin = new StringBuilder();
        for (Reply reply : elm.car("0902")) {
            // Behind service and PID there's a count on CAN, and the number of the line on the older ones
            for (int i = 3; i < reply.data.length; i++) {
                int c = reply.data[i];
                if (c >= '0' && c <= '9' || c >= 'A' && c <= 'Z') vin.append((char) c);
            }
            if (vin.length() >= 17) break;
        }
        return vin.length() == 17 ? vin.toString() : "";
    }
}
