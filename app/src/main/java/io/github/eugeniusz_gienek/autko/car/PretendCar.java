package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.Locale;

/**
 * A car with an adapter that exists only in here, for trying Autko out and for the tests. It talks exactly like an
 * ELM327 in a small car with an automatic gearbox, so everything above it works as with a real one.
 *
 * tools/pretend-adapter does the same on a small board with real Bluetooth. What they pretend should stay the same.
 */
public final class PretendCar implements Link {
    /** What's wrong with it. */
    public enum Story { HEALTHY, WEAK_BATTERY, HARD_START, MISFIRE, SMALL_THING, OVERHEATING, NOT_CHARGING, SEVERAL, IGNITION_OFF }

    public final Story story;
    /** How long the adapter takes to answer. The tests are in a hurry. */
    private final int delay;
    private final long born = System.nanoTime();
    private boolean echo = true, spaces = true, headers;
    private long starting = -1;
    private int silent;
    /** How much the adapter measures wrong. */
    public double error;

    public PretendCar(Story story, int delay) {
        this.story = story;
        this.delay = delay;
    }

    /** Somebody turns the key in a few seconds, if the engine doesn't run already. */
    public void startSoon() {
        if (!running()) starting = System.nanoTime();
    }

    private double seconds(long since) {
        return (System.nanoTime() - since) / 1e9;
    }

    private boolean running() {
        switch (story) {
            case MISFIRE: case OVERHEATING: case NOT_CHARGING: return true;
            default: return starting >= 0 && Double.isNaN(cranking(seconds(starting))) && volts() > 13;
        }
    }

    /** The voltage while the starter turns, NaN when it doesn't. */
    private double cranking(double t) {
        t -= 5;
        double lowest = story == Story.WEAK_BATTERY ? 7.3 : 10.4;
        int tries = story == Story.HARD_START ? 4 : story == Story.WEAK_BATTERY ? 2 : 1;
        double lasts = story == Story.HARD_START ? 1.6 : story == Story.WEAK_BATTERY ? 2.2 : 0.9;
        for (int i = 0; i < tries; i++) {
            double from = i * (lasts + 2.5);
            // Before it turns, it takes the most
            if (t >= from && t < from + 0.12) return lowest - 2.2;
            if (t >= from && t < from + lasts) return lowest + 0.5 * (t - from) / lasts + 0.15 * Math.sin(t * 40);
        }
        return Double.NaN;
    }

    private double endOfCranking() {
        return 5 + (story == Story.HARD_START ? 3 * 4.1 + 1.6 : story == Story.WEAK_BATTERY ? 4.7 + 2.2 : 0.9);
    }

    double volts() {
        double rest = story == Story.WEAK_BATTERY ? 11.9 : 12.6;
        if (starting >= 0) {
            double t = seconds(starting), low = cranking(t);
            if (!Double.isNaN(low)) return low;
            return t > endOfCranking() ? Math.min(14.3, 13.2 + (t - endOfCranking())) : t > 5 ? rest - 0.1 : rest;
        }
        switch (story) {
            case MISFIRE: case OVERHEATING: return 14.2;
            case NOT_CHARGING: return 11.9;
            default: return rest;
        }
    }

    private String stored() {
        switch (story) {
            case MISFIRE: return "0302";
            case SMALL_THING: return "0455";
            case OVERHEATING: return "0217";
            case NOT_CHARGING: return "0562";
            case SEVERAL: return "0301 0171 0420 C100";
            default: return "";
        }
    }

    private String pending() {
        switch (story) {
            case MISFIRE: return "0302 0300";
            case HARD_START: return "0335";
            default: return stored();
        }
    }

    private int value(Value value) {
        boolean running = running();
        double warm = Math.min(1, seconds(born) / 60);
        switch (value) {
            case LOAD: return running ? 56 : 0;
            case COOLANT: return 40 + (story == Story.OVERHEATING ? 121 : running ? 84 : 9);
            case TRIM_SHORT_1: return 128 + (int) (3 * Math.sin(seconds(born) * 2));
            case TRIM_LONG_1: return story == Story.SEVERAL ? 128 + 31 : 131;
            case MANIFOLD: return running ? 34 : 99;
            case RPM: return running ? (int) (4 * (story == Story.MISFIRE ? 780 + 90 * Math.sin(seconds(born) * 9) : 820 + 8 * Math.sin(seconds(born) * 3))) : 0;
            case SPEED: return 0;
            case TIMING: return running ? 142 : 128;
            case INTAKE_AIR: return 40 + 11;
            case THROTTLE: return 38;
            case O2_1: case O2_2: return running ? 60 + (int) (55 * Math.sin(seconds(born) * 5)) : 90;
            case RUNNING: return running ? (int) seconds(born) + 240 : 0;
            case KM_WITH_LAMP: return stored().isEmpty() ? 0 : 63;
            case FUEL_LEVEL: return 148;
            case WARM_UPS: return 34;
            case KM_SINCE_CLEARED: return 2418;
            case BAROMETER: return 100;
            case CATALYST_1: return running ? (int) (10 * (40 + 380 + 60 * warm)) : 510;
            case VOLTAGE: return (int) (1000 * (volts() - 0.1));
            case OUTSIDE: return 40 + 4;
            default: return 0;
        }
    }

    private static final Value[] HAS = {Value.LOAD, Value.COOLANT, Value.TRIM_SHORT_1, Value.TRIM_LONG_1, Value.MANIFOLD, Value.RPM, Value.SPEED,
            Value.TIMING, Value.INTAKE_AIR, Value.THROTTLE, Value.O2_1, Value.O2_2, Value.RUNNING, Value.KM_WITH_LAMP, Value.FUEL_LEVEL, Value.WARM_UPS,
            Value.KM_SINCE_CLEARED, Value.BAROMETER, Value.CATALYST_1, Value.VOLTAGE, Value.OUTSIDE};

    @Override
    public synchronized String ask(String command, int millis) throws IOException {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            throw new IOException("interrupted");
        }
        return (echo ? command + "\r" : "") + answer(command.toUpperCase(Locale.ROOT).replace(" ", "")) + "\r\r>";
    }

    private String answer(String command) {
        if (command.startsWith("AT")) {
            switch (command) {
                case "ATZ": echo = spaces = true; headers = false; return "\r\rELM327 v2.3";
                case "ATI": return "ELM327 v2.3";
                case "ATE0": echo = false; return "OK";
                case "ATS0": spaces = false; return "OK";
                case "ATH1": headers = true; return "OK";
                case "ATRV": return String.format(Locale.ROOT, "%.1fV", volts() + error);
                case "ATDPN": return "A6";
                default: return "OK";
            }
        }
        // The key gets turned after a while, so that one can see how Autko goes on by itself
        if (story == Story.IGNITION_OFF && ++silent < 4) return "SEARCHING...\rUNABLE TO CONNECT";
        int service = Integer.parseInt(command.substring(0, 2), 16);
        int pid = command.length() > 2 ? Integer.parseInt(command.substring(2, 4), 16) : 0;
        String engine = answer(service, pid);
        if (engine.isEmpty()) return "NO DATA";
        StringBuilder all = new StringBuilder(command.equals("0100") ? "SEARCHING...\r" : "");
        all.append(frames("7E8", engine));
        // The gearbox has a computer, too, and joins in
        if (command.equals("0100")) all.append('\r').append(frames("7E9", "410088180001"));
        if (service == 3 || service == 7) all.append('\r').append(frames("7E9", (service == 3 ? "43" : "47") + "00"));
        return all.toString();
    }

    private String answer(int service, int pid) {
        String head = String.format("%02X%02X", service + 0x40, pid);
        switch (service) {
            case 1:
                if (pid % 0x20 == 0) return map(head, pid);
                if (pid == 1) {
                    int count = stored().isEmpty() ? 0 : stored().split(" ").length;
                    return head + String.format("%02X", (count > 0 && story != Story.SMALL_THING ? 0x80 : 0) | count) + "07E500";
                }
                return read(head, pid);
            case 2:
                if (stored().isEmpty()) return "";
                if (pid == 2) return head + "00" + stored().split(" ")[0];
                return read(head + "00", pid);
            case 3: case 7: case 0x0A:
                String codes = service == 7 ? pending() : stored();
                int count = codes.isEmpty() ? 0 : codes.split(" ").length;
                return String.format("%02X%02X", service + 0x40, count) + codes.replace(" ", "");
            case 9:
                if (pid == 0) return head + "54400000";
                if (pid != 2) return "";
                StringBuilder vin = new StringBuilder(head + "01");
                // Not a real one, of course
                for (char c : "AUTKOTESTCAR00001".toCharArray()) vin.append(String.format("%02X", (int) c));
                return vin.toString();
            default: return "";
        }
    }

    private String read(String head, int pid) {
        for (Value value : HAS) {
            if (value.pid != pid) continue;
            int number = value(value);
            // The oxygen sensors have a second byte that says nothing here
            if (value.name().startsWith("O2_")) return head + String.format("%02XFF", number);
            return head + (value.bytes == 1 ? String.format("%02X", number) : String.format("%04X", number));
        }
        return "";
    }

    private static String map(String head, int block) {
        long bits = block == 0 ? 1L << 31 : 0;
        for (Value value : HAS) {
            int bit = value.pid - block;
            if (bit > 0 && bit <= 32) bits |= 1L << 32 - bit;
            else if (bit > 32) bits |= 1;
        }
        return bits == 0 ? "" : head + String.format("%08X", bits);
    }

    /** As it goes over the bus: eight bytes at a time, with a header in front. */
    private String frames(String from, String hex) {
        int length = hex.length() / 2;
        StringBuilder out = new StringBuilder();
        if (length <= 7) return line(from, String.format("%02X", length) + hex);
        out.append(line(from, String.format("1%03X", length) + hex.substring(0, 12)));
        for (int at = 12, n = 1; at < hex.length(); at += 14, n++) {
            StringBuilder piece = new StringBuilder(hex.substring(at, Math.min(hex.length(), at + 14)));
            while (piece.length() < 14) piece.append("00");
            out.append('\r').append(line(from, String.format("2%X", n & 15) + piece));
        }
        return out.toString();
    }

    private String line(String from, String hex) {
        // Without headers a real one leaves out the length, too. Autko always has them on
        String whole = (headers ? from : "") + hex;
        if (!spaces) return whole;
        StringBuilder out = new StringBuilder(headers ? from : "");
        for (int i = 0; i < hex.length(); i += 2) out.append(out.length() > 0 ? " " : "").append(hex, i, i + 2);
        return out.toString();
    }

    @Override
    public String name() {
        return "Autko";
    }

    @Override
    public void close() {
    }
}
