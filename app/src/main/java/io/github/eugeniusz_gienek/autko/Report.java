package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.CodeList;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.Trend;
import io.github.eugeniusz_gienek.autko.car.Trouble;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What a mechanic wants to know, for the screen and as a text to send. */
final class Report {
    static final class Part {
        final String title;
        final List<String[]> rows = new ArrayList<>();
        final List<String> lines = new ArrayList<>();
        /** Its curve belongs to this part. */
        StartResult test;
        /** Their graphs, too. */
        final List<Trend> trends = new ArrayList<>();

        Part(String title) {
            this.title = title;
        }
    }

    final List<Part> parts = new ArrayList<>();
    final String heading;
    /** Empty if it's about a real car. */
    private final String example;
    private final Context c;

    /** @param c decides on the language. It can be another one than the app's. @param trends empty if it's an old check @param name what the car is called, or empty */
    Report(Context c, Check check, List<Finding> findings, CodeList list, StartResult test, List<Trend> trends, String name) {
        this.c = c;
        // First and last, and not only on the screen: this text gets sent around, and somebody might buy a battery because of it
        example = check.example ? c.getString(R.string.report_example) : "";
        heading = (check.example ? example + " · " : "") + c.getString(R.string.report_title);
        if (check.example) part(example).lines.add(c.getString(R.string.report_example_text));
        Level level = Judge.level(check, findings);
        if (test != null && test.level().compareTo(level) > 0) level = test.level();
        if (Trend.level(trends).compareTo(level) > 0) level = Trend.level(trends);
        Part car = part(c.getString(R.string.report_car));
        if (!name.isEmpty()) car.rows.add(new String[] {c.getString(R.string.report_name), name});
        car.rows.add(new String[] {c.getString(R.string.report_time), Look.when(c, check.time)});
        car.rows.add(new String[] {c.getString(R.string.report_result), c.getString(Words.headline(level, check))});
        car.rows.add(new String[] {c.getString(R.string.report_vin), check.example ? example : check.vin.isEmpty() ? c.getString(R.string.report_not_told) : check.vin});
        car.rows.add(new String[] {c.getString(R.string.report_engine), c.getString(check.running ? R.string.report_running : R.string.report_off)});
        car.rows.add(new String[] {c.getString(R.string.report_lamp), c.getString(check.lamp ? R.string.yes : R.string.no)});
        car.rows.add(new String[] {c.getString(R.string.report_voltage), Double.isNaN(check.volts) ? c.getString(R.string.report_not_told)
                : (check.trusted ? "" : "≈ ") + Look.volts(c, check.volts) + (check.lost() > 0 ? ", " + c.getString(R.string.report_lost) : "")});

        Part codes = part(c.getString(R.string.report_codes));
        if (check.codes.isEmpty()) codes.lines.add(c.getString(R.string.report_no_codes));
        for (Code code : check.codes) {
            Trouble trouble = list.trouble(code.name);
            if (trouble == null) trouble = Code.fromMaker(code.name) ? Trouble.MAKER : Trouble.OTHER;
            String official = list.title(code.name);
            codes.lines.add(code.name + " · " + c.getString(Words.kind(code.kind)) + (code.from.isEmpty() ? "" : " · " + code.from) + "\n" + c.getString(Words.title(trouble))
                    + "\n" + (official.isEmpty() ? c.getString(R.string.no_title) : official));
        }
        if (!check.frozen.isEmpty()) {
            Part frozen = part(c.getString(R.string.report_frozen, check.frozenCode));
            for (Map.Entry<Value, Double> each : check.frozen.entrySet()) frozen.rows.add(row(c, each.getKey(), each.getValue()));
        }
        if (test != null) {
            Part start = part(c.getString(R.string.start_test) + ", " + Look.when(c, test.time));
            start.lines.add(c.getString(Words.start(test).title));
            start.rows.addAll(Words.numbers(c, test));
            start.test = test;
        }
        Part over = null;
        for (Trend trend : trends) {
            // The report is for what's known. What isn't known yet is on the page for that
            if (trend.points.size() < 3) continue;
            if (over == null) over = part(c.getString(R.string.over));
            over.trends.add(trend);
        }
        Part values = part(c.getString(R.string.report_values));
        for (Map.Entry<Value, Double> each : check.values.entrySet()) values.rows.add(row(c, each.getKey(), each.getValue()));
        if (!check.monitors.isEmpty()) {
            Part tests = part(c.getString(R.string.report_monitors));
            for (Map.Entry<Check.Monitor, Boolean> each : check.monitors.entrySet()) {
                tests.rows.add(new String[] {c.getString(ValueWords.name(each.getKey())), c.getString(each.getValue() ? R.string.monitor_done : R.string.monitor_open)});
            }
        }
        Part how = part(c.getString(R.string.report_how));
        how.rows.add(new String[] {c.getString(R.string.report_adapter), check.adapter + (check.version.isEmpty() ? "" : " (" + check.version + ")")});
        how.rows.add(new String[] {c.getString(R.string.report_protocol), check.protocol});
        how.rows.add(new String[] {c.getString(R.string.app_name), BuildConfig.VERSION_NAME});
    }

    private Part part(String title) {
        Part part = new Part(title);
        parts.add(part);
        return part;
    }

    static String[] row(Context c, Value value, double read) {
        return new String[] {ValueWords.name(c, value), value(c, value, read)};
    }

    static String value(Context c, Value value, double read) {
        return String.format(Look.locale(c), "%." + value.digits() + "f", read) + (value.unit.isEmpty() ? "" : " " + Look.unit(c, value.unit));
    }

    /** Name, what it means, and the last ten numbers with their dates. */
    private String trend(Trend trend) {
        StringBuilder text = new StringBuilder("• ").append(c.getString(Words.name(trend.kind))).append(" (").append(Words.unit(c, trend.kind)).append(")");
        if (trend.level != Level.FINE) text.append(": ").append(c.getString(Words.title(trend.says)));
        text.append("\n  ");
        String numbers = Words.numbers(c, trend);
        if (!numbers.isEmpty()) text.append(numbers).append("\n  ");
        SimpleDateFormat day = new SimpleDateFormat("d.MM", Look.locale(c));
        int from = Math.max(0, trend.points.size() - 10);
        for (int i = from; i < trend.points.size(); i++) {
            double[] point = trend.points.get(i);
            text.append(i == from ? "" : ", ").append(day.format(new Date((long) point[0]))).append(": ").append(String.format(Look.locale(c), trend.kind == Trend.Kind.HEAT ? "%.0f" : "%.1f", point[1]));
        }
        return text.append('\n').toString();
    }

    /** What the picture shows, for a message without pictures. */
    private String curve(StartResult test) {
        Locale locale = Look.locale(c);
        StringBuilder text = new StringBuilder(c.getString(R.string.report_curve, String.format(locale, "%.1f", test.every()))).append(':');
        for (double volts : test.even(test.every())) text.append(String.format(locale, " %.1f", volts));
        return text.toString();
    }

    String text() {
        StringBuilder text = new StringBuilder("Autko · ").append(heading).append('\n');
        for (Part part : parts) {
            text.append('\n').append(part.title).append('\n');
            for (String line : part.lines) text.append("• ").append(line.replace("\n", "\n  ")).append('\n');
            for (String[] row : part.rows) text.append(row[0]).append(": ").append(row[1]).append('\n');
            if (part.test != null && part.test.curve.size() > 5) text.append(curve(part.test)).append('\n');
            for (Trend trend : part.trends) text.append(trend(trend));
        }
        if (!example.isEmpty()) text.append('\n').append(example).append('\n');
        return text.toString();
    }
}
