package io.github.eugeniusz_gienek.autko;

import android.view.Gravity;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;

import java.util.List;

/** An earlier check, with everything that belonged to it. No adapter needed. */
final class ResultPage extends Page {
    private final Store.Entry entry;

    ResultPage(MainActivity at, Store.Entry entry) {
        super(at);
        this.entry = entry;
    }

    @Override
    String title() {
        return Look.when(at, entry.time);
    }

    @Override
    void build() {
        List<Finding> findings = Judge.findings(entry.check, session.codes());
        Level level = session.today(entry.check, entry.level);
        CarView car = Look.add(body, new CarView(at), 4);
        car.show(level, false, false, false);
        TextView headline = Look.add(body, Look.bold(at, at.getString(Words.headline(level, entry.check)), 27), 14);
        headline.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView words = Look.add(body, Look.body(at, at.getString(Answer.text(level, entry.check))), 8);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        if (level == Level.STOP) Look.add(body, Look.button(at, R.string.road, true, () -> at.open(new RoadPage(at, entry.check, findings))), 22);
        Answer.show(at, body, entry.check, findings);
        Look.add(body, Look.button(at, R.string.report, level != Level.STOP, () -> at.open(new ReportPage(at, entry.check, findings))), 22);
    }
}
