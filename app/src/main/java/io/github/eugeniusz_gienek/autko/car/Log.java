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

    public synchronized void add(String what, String answer) {
        String flat = answer.replace('\r', ' ').replace('\n', ' ').replace(">", "").replaceAll(" +", " ").trim();
        // Which car it is, is nobody's business. It could end up in a public bug report
        if (what.equals("0902")) flat = "(" + flat.length() + " characters)";
        note(what + " → " + flat);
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
