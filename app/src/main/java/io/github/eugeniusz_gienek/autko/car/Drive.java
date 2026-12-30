package io.github.eugeniusz_gienek.autko.car;

import java.util.Arrays;

/** What's left of a drive after years, when its table is long gone: a few numbers that can be compared with other drives. */
public final class Drive {
    /** From here on the engine is warm, and it regulates the fuel by itself. */
    static final double WARM = 70;

    public String vin = "";
    /** Milliseconds, also its name. */
    public long began;
    /** How long the engine ran, in seconds. */
    public double seconds;
    public double km = Double.NaN;
    /** What the alternator made of it, after the first minute. */
    public double charging = Double.NaN, least = Double.NaN, most = Double.NaN;
    /** The coolant, first and hottest, and after how many seconds it was warm. */
    public double cold = Double.NaN, hottest = Double.NaN, warmAfter = Double.NaN;
    /** By how many percent the warm engine changes the fuel, short and long together. */
    public double trim = Double.NaN;
    /** Revs of the warm engine while the car stands. */
    public double idle = Double.NaN;
    public double outside = Double.NaN;
    /** How it started, if Autko was there already: see StartResult. */
    public double rest = Double.NaN, lowest = Double.NaN, deepest = Double.NaN, longest = Double.NaN;
    public int tries;
    /** Nobody had compared the adapter's volts with anything yet. */
    public boolean about;

    static Drive of(Sheet sheet) {
        Drive drive = new Drive();
        drive.vin = sheet.vin;
        drive.began = sheet.began;
        drive.about = sheet.about;
        if (sheet.rows.isEmpty()) return drive;
        double[] volts = sheet.volts(), car = sheet.column(Value.VOLTAGE), coolant = sheet.column(Value.COOLANT), speed = sheet.column(Value.SPEED), rpm = sheet.column(Value.RPM);
        double[] first = trims(sheet, Value.TRIM_SHORT_1, Value.TRIM_LONG_1), second = trims(sheet, Value.TRIM_SHORT_2, Value.TRIM_LONG_2);
        int rows = sheet.rows.size();
        double[] charging = nothing(rows), one = nothing(rows), two = nothing(rows), idle = nothing(rows);
        double km = 0;
        boolean moves = false;
        for (int i = 0; i < rows; i++) {
            double now = sheet.rows.get(i)[0], before = i == 0 ? now : sheet.rows.get(i - 1)[0];
            drive.seconds = now;
            // Without a sensor for that, ten minutes have to do
            boolean warm = Double.isNaN(coolant[i]) ? now > 600 : coolant[i] >= WARM;
            if (now >= 60) charging[i] = Correction.best(volts[i], car[i], true);
            if (warm) {
                one[i] = first[i];
                two[i] = second[i];
                if (speed[i] == 0) idle[i] = rpm[i];
                if (!Double.isNaN(coolant[i]) && Double.isNaN(drive.warmAfter)) drive.warmAfter = now;
            }
            if (!Double.isNaN(coolant[i])) {
                if (Double.isNaN(drive.cold)) drive.cold = coolant[i];
                if (!(coolant[i] <= drive.hottest)) drive.hottest = coolant[i];
            }
            if (!Double.isNaN(speed[i])) {
                moves = true;
                // A gap is no drive
                km += speed[i] * Math.min(now - before, 30) / 3600;
            }
        }
        if (moves) drive.km = km;
        drive.charging = Sheet.median(charging);
        for (double volt : charging) {
            if (!Double.isNaN(volt) && !(volt >= drive.least)) drive.least = volt;
            if (!Double.isNaN(volt) && !(volt <= drive.most)) drive.most = volt;
        }
        double left = Sheet.median(one), right = Sheet.median(two);
        // With two banks the worse one counts
        drive.trim = Double.isNaN(right) || Math.abs(left) >= Math.abs(right) ? left : right;
        drive.idle = Sheet.median(idle);
        drive.outside = Sheet.median(sheet.column(Value.OUTSIDE));
        return drive;
    }

    private static double[] nothing(int rows) {
        double[] all = new double[rows];
        Arrays.fill(all, Double.NaN);
        return all;
    }

    /** The car moves from the short one to the long one after a while, so only both together say something. */
    private static double[] trims(Sheet sheet, Value quick, Value slow) {
        double[] one = sheet.column(quick), two = sheet.column(slow);
        for (int i = 0; i < one.length; i++) one[i] = Double.isNaN(two[i]) ? one[i] : Double.isNaN(one[i]) ? two[i] : one[i] + two[i];
        return one;
    }

    void started(StartResult start) {
        rest = start.rest;
        lowest = start.lowest;
        deepest = start.deepest;
        longest = start.longest;
        tries = start.tries;
    }

    // ---- One line of text. Whatever a later version adds or doesn't know any more is no problem

    String line() {
        StringBuilder line = new StringBuilder("began=").append(began).append("\tvin=").append(vin);
        put(line, "seconds", seconds);
        put(line, "km", km);
        put(line, "charging", charging);
        put(line, "least", least);
        put(line, "most", most);
        put(line, "cold", cold);
        put(line, "hottest", hottest);
        put(line, "warmAfter", warmAfter);
        put(line, "trim", trim);
        put(line, "idle", idle);
        put(line, "outside", outside);
        put(line, "rest", rest);
        put(line, "lowest", lowest);
        put(line, "deepest", deepest);
        put(line, "longest", longest);
        if (tries > 0) line.append("\ttries=").append(tries);
        if (about) line.append("\tabout=true");
        return line.append('\n').toString();
    }

    private static void put(StringBuilder line, String name, double value) {
        if (!Double.isNaN(value)) line.append('\t').append(name).append('=').append(Math.round(value * 1000) / 1000.0);
    }

    /** Null if it isn't one. */
    static Drive parse(String line) {
        Drive drive = new Drive();
        try {
            for (String cell : line.split("\t")) {
                int at = cell.indexOf('=');
                if (at < 0) return null;
                String value = cell.substring(at + 1);
                switch (cell.substring(0, at)) {
                    case "began": drive.began = Long.parseLong(value); break;
                    case "vin": drive.vin = value; break;
                    case "tries": drive.tries = Integer.parseInt(value); break;
                    case "about": drive.about = value.equals("true"); break;
                    case "seconds": drive.seconds = Double.parseDouble(value); break;
                    case "km": drive.km = Double.parseDouble(value); break;
                    case "charging": drive.charging = Double.parseDouble(value); break;
                    case "least": drive.least = Double.parseDouble(value); break;
                    case "most": drive.most = Double.parseDouble(value); break;
                    case "cold": drive.cold = Double.parseDouble(value); break;
                    case "hottest": drive.hottest = Double.parseDouble(value); break;
                    case "warmAfter": drive.warmAfter = Double.parseDouble(value); break;
                    case "trim": drive.trim = Double.parseDouble(value); break;
                    case "idle": drive.idle = Double.parseDouble(value); break;
                    case "outside": drive.outside = Double.parseDouble(value); break;
                    case "rest": drive.rest = Double.parseDouble(value); break;
                    case "lowest": drive.lowest = Double.parseDouble(value); break;
                    case "deepest": drive.deepest = Double.parseDouble(value); break;
                    case "longest": drive.longest = Double.parseDouble(value); break;
                    default:
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return drive.began == 0 ? null : drive;
    }
}
