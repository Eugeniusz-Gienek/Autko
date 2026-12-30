package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** The last things that were said, for finding out why something didn't work. */
public final class Log {
    private static final int FIRST = 400, LAST = 1200;
    /** How it began, that's where most trouble is. */
    private final List<String> beginning = new ArrayList<>();
    private final Deque<String> lines = new ArrayDeque<>();
    private final long start = System.currentTimeMillis();
    private boolean worth;
    /** The same question again and again: how often, and between what the answers were. */
    private String again;
    private int times;
    private double least, most;
    private long since;
    private volatile boolean hushed;

    /** While driving everything repeats every few seconds. Then only trouble is interesting. */
    public void hush(boolean hushed) {
        this.hushed = hushed;
    }

    public synchronized void add(String what, String answer) {
        if (hushed && !answer.startsWith("!") && !answer.contains("ERROR") && !answer.contains("UNABLE")) return;
        String flat = answer.replace('\r', ' ').replace('\n', ' ').replace(">", "").replaceAll(" +", " ").trim();
        // Which car it is, is nobody's business. It could end up in a public bug report
        if (what.equals("0902")) flat = "(" + flat.length() + " characters)";
        if (what.equals("ATRV") && flat.matches("[0-9.]+V?") && battery(Double.parseDouble(flat.replace("V", "")))) return;
        note(what + " → " + flat);
    }

    /** The voltage gets asked many times a second. As long as it stays the same, that's one line. */
    private boolean battery(double volts) {
        List<String> all = beginning.size() < FIRST ? beginning : null;
        String last = all != null ? all.isEmpty() ? null : all.get(all.size() - 1) : lines.peekLast();
        if (again == null || !again.equals(last) || Math.max(most, volts) - Math.min(least, volts) > 0.21) {
            least = most = volts;
            times = 1;
            since = System.currentTimeMillis();
            note(String.format(java.util.Locale.ROOT, "ATRV → %.1fV", volts));
            again = all != null && !all.isEmpty() ? all.get(all.size() - 1) : lines.peekLast();
            return true;
        }
        least = Math.min(least, volts);
        most = Math.max(most, volts);
        times++;
        String line = last.replaceAll(" → .*", "") + String.format(java.util.Locale.ROOT, " → %.1fV to %.1fV, %d times in %.1f s", least, most, times, (System.currentTimeMillis() - since) / 1000.0);
        if (all != null) {
            all.set(all.size() - 1, line);
        } else {
            lines.removeLast();
            lines.add(line);
        }
        again = line;
        return true;
    }

    /** Something else than "it's searching". */
    public synchronized boolean worth() {
        return worth;
    }

    public long start() {
        return start;
    }

    public synchronized void note(String line) {
        if (!line.startsWith("–")) worth = true;
        long millis = System.currentTimeMillis() - start;
        String whole = String.format(java.util.Locale.ROOT, "%7.2f  %s", millis / 1000.0, line);
        if (beginning.size() < FIRST) {
            beginning.add(whole);
            return;
        }
        lines.add(whole);
        while (lines.size() > LAST) lines.removeFirst();
    }

    public synchronized String text() {
        StringBuilder all = new StringBuilder();
        for (String line : beginning) all.append(line).append('\n');
        if (lines.size() == LAST) all.append("…\n");
        for (String line : lines) all.append(line).append('\n');
        return all.toString();
    }
}
