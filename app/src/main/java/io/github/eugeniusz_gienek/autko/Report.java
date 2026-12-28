package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.CodeList;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Trouble;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a mechanic wants to know, for the screen and as a text to send. */
final class Report {
    static final class Part {
        final String title;
        final List<String[]> rows = new ArrayList<>();
        final List<String> lines = new ArrayList<>();

        Part(String title) {
            this.title = title;
        }
    }

    final List<Part> parts = new ArrayList<>();

    Report(Context c, Check check, List<Finding> findings, CodeList list) {
        Part car = part(c.getString(R.string.report_car));
        car.rows.add(new String[] {c.getString(R.string.report_time), Look.when(c, check.time)});
        car.rows.add(new String[] {c.getString(R.string.report_result), c.getString(Words.headline(Judge.level(check, findings)))});
        car.rows.add(new String[] {c.getString(R.string.report_vin), check.vin.isEmpty() ? c.getString(R.string.report_not_told) : check.vin});
        car.rows.add(new String[] {c.getString(R.string.report_engine), c.getString(check.running ? R.string.report_running : R.string.report_off)});
        car.rows.add(new String[] {c.getString(R.string.report_lamp), c.getString(check.lamp ? R.string.yes : R.string.no)});
        car.rows.add(new String[] {c.getString(R.string.report_voltage), Double.isNaN(check.volts) ? c.getString(R.string.report_not_told) : Look.volts(c, check.volts)});

        Part codes = part(c.getString(R.string.report_codes));
        if (check.codes.isEmpty()) codes.lines.add(c.getString(R.string.report_no_codes));
        for (Code code : check.codes) {
            Trouble trouble = list.trouble(code.name);
            if (trouble == null) trouble = Code.fromMaker(code.name) ? Trouble.MAKER : Trouble.OTHER;
            String official = list.title(code.name);
            codes.lines.add(code.name + " · " + c.getString(Words.kind(code.kind)) + " · " + code.from + "\n" + c.getString(Words.title(trouble))
                    + "\n" + (official.isEmpty() ? c.getString(R.string.no_title) : official));
        }
        if (!check.frozen.isEmpty()) {
            Part frozen = part(c.getString(R.string.report_frozen, check.frozenCode));
            for (Map.Entry<Value, Double> each : check.frozen.entrySet()) frozen.rows.add(row(c, each.getKey(), each.getValue()));
        }
        if (StartPage.last != null && System.currentTimeMillis() - StartPage.lastTime < 24 * 3600 * 1000L) {
            Part start = part(c.getString(R.string.start_test) + ", " + Look.when(c, StartPage.lastTime));
            start.lines.add(c.getString(Words.start(StartPage.last, StartPage.lastGrade).title));
            start.rows.addAll(Words.numbers(c, StartPage.last));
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
        return String.format(Look.locale(c), "%." + value.digits() + "f", read) + (value.unit.isEmpty() ? "" : " " + value.unit);
    }

    String text() {
        StringBuilder text = new StringBuilder("Autko\n");
        for (Part part : parts) {
            text.append('\n').append(part.title).append('\n');
            for (String line : part.lines) text.append("• ").append(line.replace("\n", "\n  ")).append('\n');
            for (String[] row : part.rows) text.append(row[0]).append(": ").append(row[1]).append('\n');
        }
        return text.toString();
    }
}
