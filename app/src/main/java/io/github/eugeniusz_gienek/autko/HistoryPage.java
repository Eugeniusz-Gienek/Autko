package io.github.eugeniusz_gienek.autko;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.Level;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The earlier checks. A battery that gets weaker from week to week shows here. With several cars there's one more page in between. */
final class HistoryPage extends Page {
    /** null: all of them. */
    private final String vin;

    HistoryPage(MainActivity at) {
        this(at, null);
    }

    HistoryPage(MainActivity at, String vin) {
        super(at);
        this.vin = vin;
    }

    @Override
    String title() {
        return at.getString(R.string.history);
    }

    @Override
    void build() {
        Store store = session.store();
        List<String> cars = store.cars();
        if (store.entries().isEmpty() || vin != null && !cars.contains(vin)) {
            Look.add(body, Look.body(at, at.getString(R.string.history_none)), 6);
            return;
        }
        if (vin == null && cars.size() > 1) {
            Look.add(body, Look.body(at, at.getString(R.string.history_cars)), 6);
            for (String car : cars) {
                Store.Entry newest = null;
                // A strong battery doesn't make a car healthy, so a check counts more than a starting test
                for (Store.Entry entry : store.entries(car)) if (newest == null || newest.check == null && entry.check != null) newest = entry;
                Level level = newest.check == null ? newest.level : session.today(newest.check, newest.level);
                String title = newest.check == null ? title(newest) : at.getString(Words.headline(level));
                Look.add(body, Look.entry(at, Look.sign(level), Look.color(level), Cars.label(at, session, car),
                        Look.when(at, newest.time) + "\n" + title, () -> at.open(new HistoryPage(at, car))), body.getChildCount() == 1 ? 16 : 10);
            }
        } else {
            one(vin == null ? cars.get(0) : vin);
        }
        Look.add(body, Look.button(at, vin == null ? R.string.history_clear : R.string.history_clear_car, false, () -> new AlertDialog.Builder(at)
                .setTitle(vin == null ? R.string.history_clear : R.string.history_clear_car).setMessage(R.string.history_clear_text)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.delete, (d, w) -> {
                    if (vin == null) {
                        store.forgetEntries();
                        session.drives.forget();
                    } else {
                        store.forgetEntries(vin);
                        session.drives.forget(vin);
                    }
                    rebuild();
                }).show()), 22);
    }

    private String title(Store.Entry entry) {
        return at.getString(entry.start != null ? Words.start(entry.start).title : Words.headline(entry.level));
    }

    private void one(String car) {
        LinearLayout card = Look.add(body, Look.card(at), 4);
        card.addView(Look.bold(at, Cars.label(at, session, car), 22));
        if (car.isEmpty()) {
            Look.add(card, Look.quiet(at, at.getString(R.string.car_unknown_text)), 6);
        } else {
            String brand = session.brands().of(car);
            Look.add(card, Look.quiet(at, (brand.isEmpty() ? "" : brand + "\n") + at.getString(R.string.report_vin) + ": " + car), 6);
            Look.add(card, Look.button(at, session.store().carName(car).isEmpty() ? R.string.car_name : R.string.car_name_change, false, () -> name(car)), 14);
        }
        Store.Entry newest = session.store().last(car);
        if (newest != null) {
            Look.add(body, Look.entry(at, R.drawable.ic_graph, R.color.accent, at.getString(R.string.over), at.getString(R.string.over_text), () -> at.open(new OverPage(at, newest.check))), 10);
        }
        for (Store.Entry entry : session.store().entries(car)) {
            StringBuilder below = new StringBuilder();
            String title;
            if (entry.start != null) {
                title = at.getString(R.string.start_test);
                below.append(title(entry)).append("\n").append(at.getString(R.string.number_lowest)).append(": ").append(Words.lowest(at, entry.start));
                if (!entry.start.started) below.append("\n").append(at.getString(R.string.number_not_running));
            } else {
                title = title(entry);
                below.append(at.getString(entry.check.running ? R.string.history_running : R.string.history_off,
                        Double.isNaN(entry.check.volts) ? "–" : (entry.check.trusted ? "" : "≈ ") + Look.volts(at, entry.check.volts)));
                Set<String> codes = new LinkedHashSet<>();
                for (Code code : entry.check.codes) codes.add(code.name);
                if (!codes.isEmpty()) below.append("\n").append(String.join(", ", codes));
            }
            Look.add(body, Look.entry(at, Look.sign(entry.level), Look.color(entry.level), title, Look.when(at, entry.time) + "\n" + below,
                    () -> at.open(entry.check == null ? new StartPage(at, entry.start) : new ResultPage(at, entry))), body.getChildCount() <= 2 ? 16 : 10);
        }
    }

    private void name(String car) {
        EditText edit = new EditText(at);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setText(session.store().carName(car));
        edit.setTextSize(22);
        edit.setSingleLine();
        FrameLayout around = new FrameLayout(at);
        around.setPadding(Look.dp(at, 22), Look.dp(at, 8), Look.dp(at, 22), 0);
        around.addView(edit);
        new AlertDialog.Builder(at).setTitle(R.string.car_name).setMessage(R.string.car_name_text).setView(around)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, (d, w) -> {
                    session.store().carName(car, edit.getText().toString().trim());
                    rebuild();
                }).show();
    }
}
