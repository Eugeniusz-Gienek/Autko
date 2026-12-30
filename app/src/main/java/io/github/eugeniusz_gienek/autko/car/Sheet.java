package io.github.eugeniusz_gienek.autko.car;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** One drive in numbers, a line every few seconds. It's kept as a text that every spreadsheet can open. */
public final class Sheet {
    /** What's worth remembering, if the car tells it. The others hardly say anything over time. */
    static final Value[] FAST = {Value.RPM, Value.SPEED, Value.COOLANT, Value.LOAD, Value.TRIM_SHORT_1, Value.TRIM_LONG_1, Value.TRIM_SHORT_2, Value.TRIM_LONG_2, Value.VOLTAGE};
    /** These change slowly. Once a minute is enough, and the adapter has more time for the others. */
    static final Value[] SLOW = {Value.INTAKE_AIR, Value.OUTSIDE, Value.OIL, Value.CATALYST_1, Value.FUEL_LEVEL, Value.BAROMETER, Value.THROTTLE, Value.MANIFOLD, Value.AIR_FLOW,
            Value.TIMING, Value.FUEL_RATE};

    public final String vin;
    /** When the engine started, or when Autko joined in. Milliseconds. */
    public final long began;
    /** Nobody has compared the adapter's volts with anything yet. */
    public final boolean about;
    public final List<Value> columns;
    /** Seconds, volts at the socket, and then the columns. NaN where there's nothing. */
    public final List<double[]> rows = new ArrayList<>();

    public Sheet(String vin, boolean about, long began, List<Value> columns) {
        this.vin = vin;
        this.about = about;
        this.began = began;
        this.columns = new ArrayList<>(columns);
    }

    /** All that's known about one of them. */
    public double[] column(Value value) {
        return column(columns.indexOf(value) + 2, columns.contains(value));
    }

    public double[] volts() {
        return column(1, true);
    }

    private double[] column(int at, boolean there) {
        double[] all = new double[rows.size()];
        for (int i = 0; i < all.length; i++) all[i] = there ? rows.get(i)[at] : Double.NaN;
        return all;
    }

    // ---- As a text

    String head() {
        StringBuilder head = new StringBuilder("#autko 1 ").append(began).append(' ').append(vin).append(about ? " about" : "").append("\nseconds,volts");
        for (Value value : columns) head.append(',').append(value.name());
        return head.append('\n').toString();
    }

    static String line(double[] row) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < row.length; i++) line.append(i == 0 ? "" : ",").append(number(row[i]));
        return line.append('\n').toString();
    }

    private static String number(double number) {
        if (Double.isNaN(number)) return "";
        String text = String.format(Locale.ROOT, "%.2f", number);
        while (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }

    /** Null if it isn't one. Half a line at the end is no problem: that's where the phone ran out of power. */
    static Sheet parse(String text) {
        String[] lines = text.split("\n");
        String[] first = lines[0].split(" ", -1);
        if (lines.length < 2 || first.length < 4 || !first[0].equals("#autko")) return null;
        List<Value> columns = new ArrayList<>();
        String[] names = lines[1].split(",");
        try {
            for (int i = 2; i < names.length; i++) columns.add(Value.valueOf(names[i]));
            Sheet sheet = new Sheet(first[3], first.length > 4, Long.parseLong(first[2]), columns);
            for (int i = 2; i < lines.length; i++) {
                String[] cells = lines[i].split(",", -1);
                if (cells.length != names.length) continue;
                double[] row = new double[cells.length];
                for (int c = 0; c < cells.length; c++) row[c] = cells[c].isEmpty() ? Double.NaN : Double.parseDouble(cells[c]);
                sheet.rows.add(row);
            }
            return sheet;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** For a spreadsheet: with date and time, and without the vehicle number, because that's nobody's business. */
    public String table() {
        SimpleDateFormat time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        StringBuilder all = new StringBuilder("time,seconds,volts");
        for (Value value : columns) all.append(',').append(value.name().toLowerCase(Locale.ROOT)).append(value.unit.isEmpty() ? "" : " " + value.unit);
        all.append('\n');
        for (double[] row : rows) all.append(time.format(new Date(began + (long) (row[0] * 1000)))).append(',').append(line(row));
        return all.toString();
    }

    // ---- For the sums

    /** The one in the middle. A few odd ones don't change it. NaN if there are none. */
    static double median(double... numbers) {
        double[] known = Arrays.stream(numbers).filter(n -> !Double.isNaN(n)).sorted().toArray();
        if (known.length == 0) return Double.NaN;
        return known.length % 2 == 1 ? known[known.length / 2] : (known[known.length / 2 - 1] + known[known.length / 2]) / 2;
    }
}
