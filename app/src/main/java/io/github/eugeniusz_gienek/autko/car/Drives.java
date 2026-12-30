package io.github.eugeniusz_gienek.autko.car;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * All drives that Autko was part of: a table for each, and a summary of all of them in one file.
 *
 * Every line is on the disk as soon as it's known. Android may end Autko at any time, and the battery of a phone may be empty.
 */
public final class Drives {
    /** After such a break it's another drive. Traffic lights and lost connections are shorter. Milliseconds. */
    public static final long BREAK = 180000;
    /** Starting the engine and switching it off again is no drive. Seconds. */
    private static final int SHORTEST = 60;
    /** All tables together. That's several hundred hours. The summaries stay for good, they're tiny. */
    private static final long MOST = 40_000_000;

    private final File folder, list;
    private List<Drive> known;
    /** The one that's going on. */
    private Sheet now;
    private StartResult start;
    private long last;

    public Drives(File folder) {
        this.folder = folder;
        list = new File(folder, "drives.txt");
    }

    /** The engine runs, and that's how the car is doing. @param about see Sheet @param row volts first, and then the columns */
    public synchronized void add(String vin, boolean about, long time, List<Value> columns, double[] row) {
        if (now != null && (time - last > BREAK || time < last || !now.vin.equals(vin) || now.about != about || !now.columns.equals(columns))) end();
        if (now == null) {
            now = new Sheet(vin, about, time, columns);
            folder.mkdirs();
            write(file(now.began), now.head(), false);
        }
        last = time;
        double[] whole = new double[row.length + 1];
        whole[0] = (time - now.began) / 1000.0;
        System.arraycopy(row, 0, whole, 1, row.length);
        now.rows.add(whole);
        write(file(now.began), Sheet.line(whole), true);
    }

    /** Whether the engine ran a moment ago, so that a start is only one at a traffic light. */
    public synchronized boolean goingOn(long time) {
        return now != null && time - last <= BREAK;
    }

    /** It has been started just now. That belongs to the drive that comes. */
    public synchronized void started(StartResult start) {
        end();
        this.start = start;
    }

    /** Nobody needs to call it, but then the drive is finished earlier. */
    public synchronized void end() {
        // Before, or this one would look like one that nobody has finished
        all();
        Sheet done = now;
        StartResult began = start;
        now = null;
        start = null;
        if (done != null) finish(done, began);
    }

    /** Ends it if it's over for sure. */
    public synchronized void endIfOver(long time) {
        if (now != null && time - last > BREAK) end();
    }

    private void finish(Sheet sheet, StartResult began) {
        Drive drive = Drive.of(sheet);
        if (drive.seconds < SHORTEST && began == null) {
            file(sheet.began).delete();
            return;
        }
        if (began != null && Math.abs(began.time - sheet.began) < BREAK) drive.started(began);
        all().add(drive);
        folder.mkdirs();
        write(list, drive.line(), true);
        tidy();
    }

    /** The oldest first. The one that's going on isn't among them. */
    public synchronized List<Drive> of(String vin) {
        List<Drive> some = new ArrayList<>();
        for (Drive drive : all()) if (drive.vin.equals(vin)) some.add(drive);
        return some;
    }

    private List<Drive> all() {
        if (known != null) return known;
        known = new ArrayList<>();
        for (String line : read(list).split("\n")) {
            Drive drive = Drive.parse(line);
            if (drive != null) known.add(drive);
        }
        // Autko was gone before it could sum these up
        for (File file : sheets()) {
            long began = began(file);
            boolean there = now != null && now.began == began;
            for (Drive drive : known) there |= drive.began == began;
            if (there) continue;
            Sheet sheet = Sheet.parse(read(file));
            if (sheet == null || sheet.rows.isEmpty()) file.delete();
            else finish(sheet, null);
        }
        known.sort((a, b) -> Long.compare(a.began, b.began));
        return known;
    }

    /** The table of a drive, null if it has been too long ago. */
    public synchronized Sheet sheet(Drive drive) {
        return Sheet.parse(read(file(drive.began)));
    }

    /** What the one that's going on looks like until now, null if there's none. */
    public synchronized Drive running() {
        return now == null ? null : Drive.of(now);
    }

    public synchronized void forget(String vin) {
        if (now != null && now.vin.equals(vin)) {
            file(now.began).delete();
            now = null;
        }
        List<Drive> stay = new ArrayList<>();
        StringBuilder lines = new StringBuilder();
        for (Drive drive : all()) {
            if (drive.vin.equals(vin)) {
                file(drive.began).delete();
            } else {
                stay.add(drive);
                lines.append(drive.line());
            }
        }
        known = stay;
        write(list, lines.toString(), false);
    }

    public synchronized void forget() {
        now = null;
        start = null;
        known = new ArrayList<>();
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
    }

    // ---- Files

    private File file(long began) {
        return new File(folder, began + ".csv");
    }

    private static long began(File file) {
        return Long.parseLong(file.getName().replace(".csv", ""));
    }

    private File[] sheets() {
        File[] all = folder.listFiles((folder, name) -> name.matches("[0-9]+\\.csv"));
        if (all == null) return new File[0];
        Arrays.sort(all, (a, b) -> Long.compare(began(a), began(b)));
        return all;
    }

    private void tidy() {
        File[] all = sheets();
        long size = 0;
        for (File file : all) size += file.length();
        for (int i = 0; i < all.length - 1 && size > MOST; i++) {
            size -= all[i].length();
            all[i].delete();
        }
    }

    private static void write(File file, String text, boolean behind) {
        try (FileOutputStream out = new FileOutputStream(file, behind)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // No space left. The car can still be watched
        }
    }

    private static String read(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) all.write(buffer, 0, n);
            return new String(all.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}
