package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The dialogue with an ELM327 or one of its many relatives.
 *
 * It only asks. Nothing here can change or delete anything in the car: ask() lets nothing else through.
 */
public final class Elm {
    /** The adapter is fine, but the car doesn't say anything. Most of the time the ignition is off. */
    public static final class Silent extends IOException {
        Silent(String answer) {
            super(answer);
        }
    }

    /** Services that read: values, freeze frame, codes, test results, pending codes, car information, permanent codes. */
    private static final Pattern READING = Pattern.compile("(01|02|06|09)[0-9A-F]{2}([0-9A-F]{2})?|03|07|0A");
    private static final Pattern VOLTS = Pattern.compile("(\\d{1,2}[.,]\\d{1,2})\\s*V?");

    private final Link link;
    private final Log log;
    private String version = "";
    private int protocol = -1;
    /** It knows how to answer. */
    private boolean settled;
    /** What has to be added to the adapter's volts, see Correction. */
    private volatile double correction;

    public Elm(Link link, Log log) {
        this.link = link;
        this.log = log;
    }

    /** Wakes the adapter up and brings it into a known state. */
    public void begin() throws IOException {
        settled = false;
        // A command that somebody left half-way would swallow the first one
        try {
            command("ATI", 1500);
        } catch (IOException ignored) {
            // It may just have been asleep
        }
        String hello = command("ATZ", 5000);
        settle();
        version = tidy(hello);
        if (!version.toUpperCase(Locale.ROOT).contains("ELM")) version = tidy(command("ATI", 2000));
        protocol = -1;
    }

    private void settle() throws IOException {
        settled = false;
        command("ATE0", 2000);
        command("ATL0", 2000);
        command("ATS0", 2000);
        command("ATH1", 2000);
        // Long answers in full, and waiting only as long as this car needs
        command("ATAL", 2000);
        command("ATAT1", 2000);
        command("ATSP0", 2000);
        settled = true;
    }

    private static String tidy(String answer) {
        String last = "";
        for (String line : answer.split("[\r\n>]+")) {
            line = line.trim();
            if (!line.isEmpty() && !line.startsWith("AT") && !line.equals("OK")) last = line;
        }
        return last;
    }

    public String version() {
        return version;
    }

    /** See Log.hush. */
    void hush(boolean hushed) {
        log.hush(hushed);
    }

    public void correct(double volts) {
        correction = volts;
    }

    public double correction() {
        return correction;
    }

    /** Volts at the car's socket, measured by the adapter itself, so the ignition can be off. NaN if it can't. */
    public double volts() throws IOException {
        return uncorrected() + correction;
    }

    /** The same as the adapter says it. */
    public double uncorrected() throws IOException {
        Matcher found = VOLTS.matcher(command("ATRV", 1500));
        if (!found.find()) return Double.NaN;
        double volts = Double.parseDouble(found.group(1).replace(',', '.'));
        // Without a calibration some copies say 0.0 or something wild
        return volts > 3 && volts < 32 ? volts : Double.NaN;
    }

    /** Finds out how the car talks. That can take a few seconds. */
    public void greetCar() throws IOException {
        String answer = command("0100", 15000);
        if (!answered(answer)) {
            // Next time it should start from scratch and not stay with a guess
            command("ATSP0", 2000);
            throw new Silent(tidy(answer));
        }
        Matcher number = Pattern.compile("A?([0-9A-C])\\s*$").matcher(tidy(command("ATDPN", 2000)));
        protocol = number.find() ? Integer.parseInt(number.group(1), 16) : 6;
    }

    private static boolean answered(String answer) {
        for (String line : answer.split("[\r\n>]+")) {
            if (line.replace(" ", "").matches("[0-9A-Fa-f]{10,}")) return true;
        }
        return false;
    }

    /** For the report, by the names that mechanics know. */
    public String protocol() {
        switch (protocol) {
            case 1: return "SAE J1850 PWM";
            case 2: return "SAE J1850 VPW";
            case 3: return "ISO 9141-2";
            case 4: return "ISO 14230-4 KWP (5 baud)";
            case 5: return "ISO 14230-4 KWP";
            case 6: return "ISO 15765-4 CAN 11 bit, 500 kbit/s";
            case 7: return "ISO 15765-4 CAN 29 bit, 500 kbit/s";
            case 8: return "ISO 15765-4 CAN 11 bit, 250 kbit/s";
            case 9: return "ISO 15765-4 CAN 29 bit, 250 kbit/s";
            default: return protocol < 0 ? "" : "CAN (" + Integer.toHexString(protocol).toUpperCase(Locale.ROOT) + ")";
        }
    }

    boolean can() {
        return protocol < 0 || protocol > 5;
    }

    /** Asks the car. An empty list: it doesn't have that. */
    public List<Reply> car(String request) throws IOException {
        String answer = "";
        for (int attempt = 0; attempt < 2; attempt++) {
            answer = command(request, 8000);
            String plain = answer.toUpperCase(Locale.ROOT);
            if (plain.contains("UNABLE") || plain.contains("BUS INIT") && plain.contains("ERROR")) throw new Silent(tidy(answer));
            // Disturbed on the way: once more
            if (!plain.contains("BUFFER") && !plain.contains("ERROR") && !plain.contains("STOPPED") && !plain.contains("<")) break;
        }
        int service = Integer.parseInt(request.substring(0, 2), 16) + 0x40;
        int pid = request.length() > 2 ? Integer.parseInt(request.substring(2, 4), 16) : -1;
        List<Reply> fitting = new ArrayList<>();
        for (Reply reply : Reply.parse(answer, can())) {
            if (reply.at(0) == service && (pid < 0 || reply.at(1) == pid)) fitting.add(reply);
        }
        return fitting;
    }

    /** For the recording: the answer just as it came. */
    public String raw(String request) throws IOException {
        return command(request, 8000);
    }

    private String command(String command, int millis) throws IOException {
        if (!command.startsWith("AT") && !READING.matcher(command).matches()) {
            throw new IllegalArgumentException("Autko only reads: " + command);
        }
        try {
            String answer = link.ask(command, millis);
            // It repeats what it hears, although it was told not to. So it was without power for a moment, most likely because the starter
            // took it all. Bluetooth has a chip of its own and may not even have noticed
            if (settled && answer.trim().startsWith(command)) {
                log.note("the adapter has forgotten everything, " + command);
                settle();
                answer = link.ask(command, millis);
            }
            log.add(command, answer);
            return answer;
        } catch (IOException e) {
            log.add(command, "! " + e.getMessage());
            throw e;
        }
    }
}
