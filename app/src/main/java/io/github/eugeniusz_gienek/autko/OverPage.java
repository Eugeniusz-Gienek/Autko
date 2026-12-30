package io.github.eugeniusz_gienek.autko;

import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Drive;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.Trend;

import java.util.List;

/** How a car changes from drive to drive, and all of its drives. */
final class OverPage extends Page {
    /** Tells which car it is. Null if there has never been one. */
    private final Check check;
    private int shown = 10;

    OverPage(MainActivity at, Check check) {
        super(at);
        this.check = check;
    }

    @Override
    String title() {
        return at.getString(R.string.over);
    }

    @Override
    void build() {
        if (check == null) {
            Look.add(body, Look.body(at, at.getString(R.string.over_no_car)), 6);
            return;
        }
        List<Drive> drives = session.drives(check);
        if (!check.example && Cars.several(session)) Look.add(body, Look.bold(at, Cars.label(at, session, check.vin), 22), 6);
        Look.add(body, Look.quiet(at, at.getString(check.example ? R.string.over_example : R.string.over_intro)), 6);
        boolean remembers = check.example || session.store().remembers();
        if (!remembers) Look.add(body, Look.body(at, at.getString(R.string.drives_are_off)), 14);
        if (Trend.shortTrips(drives)) tell(at, body, R.drawable.ic_battery, R.color.accent, R.string.over_short, R.string.over_short_text);
        for (Trend trend : Trend.of(drives)) show(at, Look.add(body, Look.card(at), 14), trend, at);

        Look.add(body, Look.heading(at, R.string.drives), 28);
        Drive now = check.example ? null : session.drives.running();
        if (now != null) {
            Look.add(body, Look.entry(at, R.drawable.ic_car, R.color.fine, at.getString(R.string.drive_now), DrivePage.below(at, now), null), 10);
        } else if (drives.isEmpty()) {
            Look.add(body, Look.quiet(at, at.getString(R.string.drives_none)), 8);
        }
        for (int i = drives.size() - 1; i >= Math.max(0, drives.size() - shown); i--) {
            Drive drive = drives.get(i);
            Look.add(body, Look.entry(at, R.drawable.ic_graph, R.color.accent, Look.when(at, drive.began), DrivePage.below(at, drive), () -> at.open(new DrivePage(at, drive, check.example))), 10);
        }
        if (drives.size() > shown) {
            Look.add(body, Look.button(at, R.string.drives_more, false, () -> {
                shown += 50;
                rebuild();
            }), 14);
        }
        if (check.example) return;
        Look.add(body, Look.button(at, remembers ? R.string.drives_off : R.string.drives_on, false, () -> {
            session.store().remembers(!remembers);
            rebuild();
        }), 26);
    }

    private static void tell(MainActivity at, LinearLayout into, int icon, int color, int title, int text) {
        LinearLayout card = Look.add(into, Look.card(at), 14), top = Look.row(at);
        top.addView(Look.icon(at, icon, color, 30));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(Look.dp(at, 14));
        top.addView(Look.bold(at, at.getString(title), 18), wide);
        card.addView(top);
        Look.add(card, Look.quiet(at, at.getString(text)), 8);
    }

    /** @param c decides on the language, for the report */
    static void show(MainActivity at, LinearLayout card, Trend trend, android.content.Context c) {
        TextView name = Look.bold(at, c.getString(Words.name(trend.kind)), 18);
        if (android.os.Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
        card.addView(name);
        if (trend.level != Level.FINE) {
            LinearLayout row = Look.row(at);
            row.addView(Look.icon(at, Look.sign(trend.level), Look.color(trend.level), 24));
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            wide.setMarginStart(Look.dp(at, 10));
            row.addView(Look.bold(at, c.getString(Words.title(trend.says)), 17), wide);
            Look.add(card, row, 8);
        }
        Look.add(card, Look.quiet(at, Words.text(c, trend)), 6);
        int count = trend.points.size();
        if (count == 0) return;
        double[] xs = new double[count], ys = new double[count];
        for (int i = 0; i < count; i++) {
            xs[i] = trend.points.get(i)[0];
            ys[i] = trend.points.get(i)[1];
        }
        GraphView graph = new GraphView(c, xs, ys, true, Words.unit(c, trend.kind), 1, span(trend.kind));
        switch (trend.kind) {
            case REST: graph.usual(12.3, 13); break;
            // For the cold season. In summer it should be a bit more
            case STARTING: graph.usual(9.6, 13); break;
            case CHARGING: graph.usual(13.4, 15); break;
            case TRIM: graph.usual(-10, 10); break;
            default: graph.usual(75, 105);
        }
        if (trend.level != Level.FINE) graph.mark(3, Look.color(trend.level));
        // The words above and the numbers below say the same
        graph.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Look.add(card, graph, 12);
        String numbers = Words.numbers(c, trend);
        if (!numbers.isEmpty()) Look.add(card, Look.quiet(at, numbers), 8);
    }

    private static double span(Trend.Kind kind) {
        switch (kind) {
            case TRIM: return 24;
            case HEAT: return 30;
            case CHARGING: return 2;
            default: return 1.5;
        }
    }
}
