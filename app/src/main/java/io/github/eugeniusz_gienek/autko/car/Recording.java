package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A real car in a text file: every question that only reads, and what the car said. For trying things out without the
 * car, and for finding out why Autko doesn't get along with one.
 *
 * The file has nothing in it that says which car it was. The VIN is replaced.
 */
public final class Recording implements Link {
    private static final String FIRST = "Autko recording 1";

    private final Map<String, List<String>> answers = new HashMap<>();
    private final Map<String, Integer> next = new HashMap<>();

    public interface Progress {
        /** @return false to stop */
        boolean at(int done, int of);
    }

    /** Asks for everything there is, a few rounds of the values included, as they change. */
    public static String record(Elm elm, String about, Progress progress) throws IOException {
        StringBuilder file = new StringBuilder(FIRST).append("\n# ").append(about.replace('\n', ' ')).append('\n');
        List<String> once = new ArrayList<>();
        for (String at : new String[] {"ATI", "ATDPN", "ATRV"}) once.add(at);
        for (int block = 0; block <= 0xC0; block += 0x20) once.add(String.format("01%02X", block));
        once.add("0101");
        once.add("0141");
        once.add("03");
        once.add("07");
        once.add("0A");
        once.add("020000");
        once.add("020200");
        List<String> values = new ArrayList<>();
        for (Value value : Check.supported(elm)) {
            values.add(String.format("01%02X", value.pid));
            once.add(String.format("02%02X00", value.pid));
        }
        for (int pid : new int[] {0x03, 0x12, 0x13, 0x1C, 0x1D, 0x41, 0x4F, 0x50, 0x51}) once.add(String.format("01%02X", pid));
        for (int test = 0; test <= 0xE0; test += 0x20) once.add(String.format("06%02X", test));
        for (int test : new int[] {0x01, 0x02, 0x21, 0x31, 0x39, 0x3A, 0x3B, 0x3C, 0x3D, 0x41, 0x42, 0xA1, 0xA2, 0xA3, 0xA4}) once.add(String.format("06%02X", test));
        for (int pid : new int[] {0x00, 0x04, 0x06, 0x08, 0x0A, 0x0B}) once.add(String.format("09%02X", pid));
        int rounds = 5, of = once.size() + rounds * (values.size() + 1), done = 0;
        for (String request : once) {
            write(file, request, elm.raw(request));
            if (!progress.at(++done, of)) return "";
        }
        // Only that the car has one, and in which form it comes
        write(file, "0902", hidden(elm.raw("0902"), elm.can()));
        for (int round = 0; round < rounds; round++) {
            for (String request : values) {
                write(file, request, elm.raw(request));
                if (!progress.at(++done, of)) return "";
            }
            write(file, "ATRV", elm.raw("ATRV"));
            done++;
        }
        return file.toString();
    }

    private static void write(StringBuilder file, String request, String answer) {
        file.append('>').append(request).append('\n');
        for (String line : answer.split("[\r\n>]+")) if (!line.trim().isEmpty()) file.append(line.trim()).append('\n');
    }

    /** All characters of the VIN become a "0", which is 30 in the car's language. */
    static String hidden(String answer, boolean can) {
        List<Reply> replies = Reply.parse(answer, can);
        if (replies.isEmpty()) return "NO DATA";
        StringBuilder out = new StringBuilder();
        for (String line : answer.split("[\r\n>]+")) {
            String plain = line.replace(" ", "").trim();
            if (!plain.matches("[0-9A-Fa-f]{6,}")) continue;
            int keep;
            if (can) {
                int header = plain.length() % 2 == 1 ? 3 : 8;
                // First piece: length (2), service, PID, count. The others: only their number
                keep = header + (plain.charAt(header) == '1' ? 10 : plain.charAt(header) == '0' ? 8 : 2);
            } else {
                keep = 12;
            }
            int end = can ? plain.length() : plain.length() - 2;
            out.append(plain, 0, Math.min(keep, plain.length()));
            for (int i = keep; i + 1 < end; i += 2) out.append(plain.startsWith("00", i) ? "00" : "30");
            if (!can) out.append("00");
            out.append('\r');
        }
        return out.toString();
    }

    public Recording(String file) throws IOException {
        if (!file.startsWith(FIRST)) throw new IOException("Not an Autko recording");
        String request = null;
        StringBuilder answer = new StringBuilder();
        for (String line : (file + "\n>").split("\r?\n")) {
            if (line.startsWith(">")) {
                if (request != null) {
                    List<String> known = answers.get(request);
                    if (known == null) answers.put(request, known = new ArrayList<>());
                    known.add(answer.toString());
                }
                request = line.substring(1).trim();
                answer.setLength(0);
            } else if (request != null) {
                answer.append(line).append('\r');
            }
        }
    }

    @Override
    public synchronized String ask(String command, int millis) throws IOException {
        List<String> known = answers.get(command);
        if (known == null) return (command.startsWith("AT") ? command.equals("ATZ") && answers.containsKey("ATI") ? answers.get("ATI").get(0) : "OK" : "NO DATA") + "\r\r>";
        Integer at = next.get(command);
        int now = at == null ? 0 : at;
        next.put(command, (now + 1) % known.size());
        return known.get(now) + "\r>";
    }

    @Override
    public String name() {
        return "Autko";
    }

    @Override
    public void close() {
    }
}
