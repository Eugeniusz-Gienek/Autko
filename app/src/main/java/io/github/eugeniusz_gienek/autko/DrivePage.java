package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.net.Uri;
import android.widget.LinearLayout;

import io.github.eugeniusz_gienek.autko.car.Drive;
import io.github.eugeniusz_gienek.autko.car.PretendPast;
import io.github.eugeniusz_gienek.autko.car.Sheet;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One drive from the beginning to the end, a graph for each value. */
final class DrivePage extends Page {
    private final Drive drive;
    private final boolean example;
    private Sheet sheet;

    DrivePage(MainActivity at, Drive drive, boolean example) {
        super(at);
        this.drive = drive;
        this.example = example;
    }

    @Override
    String title() {
        return Look.when(at, drive.began);
    }

    /** "34 min · 12 km · 14.2 V" */
    static String below(Context c, Drive drive) {
        return took(c, drive.seconds) + (Double.isNaN(drive.km) ? "" : " · " + number(c, drive.km, drive.km < 10 ? 1 : 0, "km"))
                + (Double.isNaN(drive.charging) ? "" : " · " + (drive.about ? "≈ " : "") + Look.volts(c, drive.charging));
    }

    private static String took(Context c, double seconds) {
        return seconds < 90 ? number(c, seconds, 0, "s") : number(c, seconds / 60, 0, "min");
    }

    private static String number(Context c, double value, int digits, String unit) {
        return String.format(Look.locale(c), "%." + digits + "f ", value) + Look.unit(c, unit);
    }

    @Override
    void build() {
        LinearLayout card = Look.add(body, Look.card(at), 4);
        row(card, R.string.drive_took, took(at, drive.seconds));
        if (!Double.isNaN(drive.km)) row(card, R.string.drive_km, number(at, drive.km, 1, "km"));
        String about = drive.about ? "≈ " : "";
        if (!Double.isNaN(drive.rest)) row(card, R.string.over_rest, about + Look.volts(at, drive.rest));
        if (!Double.isNaN(drive.lowest)) row(card, R.string.over_starting, about + Look.volts(at, drive.lowest));
        if (drive.tries > 0) row(card, R.string.number_tries, String.format(Look.locale(at), "%d", drive.tries));
        if (!Double.isNaN(drive.charging)) row(card, R.string.over_charging, about + Look.volts(at, drive.charging));
        if (!Double.isNaN(drive.trim)) row(card, R.string.over_trim, number(at, drive.trim, 1, "%"));
        if (!Double.isNaN(drive.hottest)) row(card, R.string.over_heat, number(at, drive.hottest, 0, "°C"));
        if (!Double.isNaN(drive.warmAfter)) row(card, R.string.drive_warm, took(at, drive.warmAfter));
        if (!Double.isNaN(drive.idle)) row(card, R.string.drive_idle, number(at, drive.idle, 0, "/min"));
        if (!Double.isNaN(drive.outside)) row(card, R.string.v_outside, number(at, drive.outside, 0, "°C"));

        if (sheet == null) sheet = example ? PretendPast.sheet(drive) : session.drives.sheet(drive);
        if (sheet == null) {
            Look.add(body, Look.quiet(at, at.getString(R.string.drive_gone)), 18);
            return;
        }
        Look.add(body, Look.quiet(at, at.getString(R.string.drive_touch)), 18);
        double[] seconds = new double[sheet.rows.size()];
        for (int i = 0; i < seconds.length; i++) seconds[i] = sheet.rows.get(i)[0];
        graph(at.getString(R.string.live_volts), seconds, sheet.volts(), "V", 1, 2);
        for (Value value : sheet.columns) graph(ValueWords.name(at, value), seconds, sheet.column(value), value.unit, value.digits(), span(value));
        if (example) return;
        Look.add(body, Look.button(at, R.string.drive_table, true, this::send), 22);
        Look.add(body, Look.quiet(at, at.getString(R.string.drive_table_text)), 10);
    }

    private void row(LinearLayout card, int name, String value) {
        card.addView(Look.pair(at, at.getString(name), value));
    }

    private void graph(String name, double[] seconds, double[] numbers, String unit, int digits, double span) {
        int there = 0;
        for (double number : numbers) if (!Double.isNaN(number)) there++;
        if (there < 2) return;
        LinearLayout card = Look.add(body, Look.card(at), 14);
        card.addView(Look.bold(at, name, 18));
        GraphView graph = new GraphView(at, seconds, numbers, false, Look.unit(at, unit), digits, span);
        graph.setContentDescription(name);
        Look.add(card, graph, 10);
    }

    private static double span(Value value) {
        switch (value.unit) {
            case "°C": return 20;
            case "V": return 1;
            case "/min": return 1000;
            case "g/s": case "l/h": case "°": return 5;
            default: return 10;
        }
    }

    private void send() {
        String name = "autko-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date(drive.began)) + ".csv";
        Uri file = Shared.put(at, name, sheet.table());
        if (file != null) at.go(Shared.send(at, file));
    }
}
