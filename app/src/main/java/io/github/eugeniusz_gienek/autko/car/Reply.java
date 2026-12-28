package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What one of the car's computers answered, without the wrapping of the bus. */
public final class Reply {
    /** Address of the computer, like 7E8 for the engine. */
    public final String from;
    public final int[] data;

    Reply(String from, int[] data) {
        this.from = from;
        this.data = data;
    }

    int at(int i) {
        return i < data.length ? data[i] : 0;
    }

    /**
     * Takes an ELM327's text apart: one line for each message on the bus, with headers on (ATH1).
     *
     * @param can whether the car speaks CAN. The older buses have three bytes of header and a checksum at the end
     */
    static List<Reply> parse(String text, boolean can) {
        // Computers can answer at the same time, so their lines may be mixed
        Map<String, List<int[]>> lines = new LinkedHashMap<>();
        for (String raw : text.split("[\r\n]+")) {
            String line = raw.replace(" ", "").replace(">", "").trim();
            if (!line.matches("[0-9A-Fa-f]{6,}")) continue;
            // 11 bits of address are three digits and make the length odd, 29 bits are eight
            int header = !can ? 6 : line.length() % 2 == 1 ? 3 : 8;
            if (line.length() < header + 2) continue;
            int[] bytes = new int[(line.length() - header) / 2];
            for (int i = 0; i < bytes.length; i++) {
                bytes[i] = Integer.parseInt(line.substring(header + 2 * i, header + 2 * i + 2), 16);
            }
            String from = line.substring(0, header).toUpperCase(java.util.Locale.ROOT);
            // On the older buses only the third byte says who it is
            if (!can) from = from.substring(4);
            List<int[]> known = lines.get(from);
            if (known == null) lines.put(from, known = new ArrayList<>());
            known.add(bytes);
        }
        List<Reply> replies = new ArrayList<>();
        for (Map.Entry<String, List<int[]>> of : lines.entrySet()) {
            if (can) joined(of.getKey(), of.getValue(), replies);
            else {
                for (int[] line : of.getValue()) {
                    if (line.length > 1) replies.add(new Reply(of.getKey(), java.util.Arrays.copyOf(line, line.length - 1)));
                }
            }
        }
        return replies;
    }

    /** Long answers come in pieces on CAN (ISO 15765-2). */
    private static void joined(String from, List<int[]> frames, List<Reply> into) {
        int[] whole = null;
        int filled = 0, next = 0;
        for (int[] frame : frames) {
            int kind = frame[0] >> 4;
            if (kind == 0) {
                int length = Math.min(frame[0] & 15, frame.length - 1);
                if (length > 0) into.add(new Reply(from, java.util.Arrays.copyOfRange(frame, 1, 1 + length)));
            } else if (kind == 1 && frame.length > 2) {
                whole = new int[(frame[0] & 15) << 8 | frame[1]];
                filled = Math.min(whole.length, frame.length - 2);
                System.arraycopy(frame, 2, whole, 0, filled);
                next = 1;
            } else if (kind == 2 && whole != null) {
                // A piece got lost: better nothing than something wrong
                if ((frame[0] & 15) != next) { whole = null; continue; }
                next = next + 1 & 15;
                int more = Math.min(whole.length - filled, frame.length - 1);
                System.arraycopy(frame, 1, whole, filled, more);
                filled += more;
                if (filled == whole.length) {
                    into.add(new Reply(from, whole));
                    whole = null;
                }
            }
        }
    }
}
