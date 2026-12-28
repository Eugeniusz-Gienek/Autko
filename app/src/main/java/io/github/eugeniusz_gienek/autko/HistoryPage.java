package io.github.eugeniusz_gienek.autko;

import android.app.AlertDialog;

import io.github.eugeniusz_gienek.autko.car.Code;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The earlier checks. A battery that gets weaker from week to week shows here. */
final class HistoryPage extends Page {
    HistoryPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.history);
    }

    @Override
    void build() {
        List<Store.Entry> all = session.store().entries();
        if (all.isEmpty()) {
            Look.add(body, Look.body(at, at.getString(R.string.history_none)), 6);
            return;
        }
        for (Store.Entry entry : all) {
            StringBuilder below = new StringBuilder();
            String title;
            if (entry.start != null) {
                title = at.getString(R.string.start_test);
                below.append(at.getString(Words.start(entry.start).title)).append("\n").append(at.getString(R.string.number_lowest)).append(": ")
                        .append(Double.isNaN(entry.start.lowest) ? at.getString(R.string.number_unseen) : Look.volts(at, entry.start.lowest));
                if (!entry.start.started) below.append("\n").append(at.getString(R.string.number_not_running));
            } else {
                title = at.getString(Words.headline(entry.level));
                below.append(at.getString(entry.check.running ? R.string.history_running : R.string.history_off,
                        Double.isNaN(entry.check.volts) ? "–" : (entry.check.trusted ? "" : "≈ ") + Look.volts(at, entry.check.volts)));
                Set<String> codes = new LinkedHashSet<>();
                for (Code code : entry.check.codes) codes.add(code.name);
                if (!codes.isEmpty()) below.append("\n").append(String.join(", ", codes));
            }
            Look.add(body, Look.entry(at, Look.sign(entry.level), Look.color(entry.level), title, Look.when(at, entry.time) + "\n" + below,
                    entry.check == null ? null : () -> at.open(new ResultPage(at, entry))), body.getChildCount() == 0 ? 4 : 10);
        }
        Look.add(body, Look.button(at, R.string.history_clear, false, () -> new AlertDialog.Builder(at).setTitle(R.string.history_clear)
                .setMessage(R.string.history_clear_text).setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.delete, (d, w) -> {
                    session.store().forgetEntries();
                    rebuild();
                }).show()), 22);
    }
}
