package io.github.eugeniusz_gienek.autko;

import android.widget.LinearLayout;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Level;

import java.util.List;

/** One trouble, explained: what it is, how bad it is, what to do. */
final class FindingPage extends Page {
    private final Check check;
    private final Finding finding;
    private final List<Finding> all;

    FindingPage(MainActivity at, Check check, Finding finding, List<Finding> all) {
        super(at);
        this.check = check;
        this.finding = finding;
        this.all = all;
    }

    @Override
    String title() {
        return at.getString(R.string.finding);
    }

    @Override
    void build() {
        LinearLayout chip = Look.row(at);
        chip.setBackground(Look.shape(at, Look.soft(finding.level), 20));
        int pad = Look.dp(at, 16);
        chip.setPadding(pad, pad, pad, pad);
        chip.addView(Look.icon(at, Look.sign(finding.level), Look.color(finding.level), 32));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(pad);
        chip.addView(Look.bold(at, at.getString(Words.urgency(finding.level)), 18), wide);

        Look.add(body, Look.bold(at, Words.title(at, finding), 25), 6);
        Look.add(body, chip, 16);
        Look.add(body, Look.body(at, at.getString(Words.meaning(finding.trouble))), 18);
        if (finding.once) Look.add(body, Look.body(at, at.getString(R.string.once)), 12);
        LinearLayout card = Look.add(body, Look.card(at), 20);
        card.addView(Look.heading(at, R.string.what_to_do));
        Look.add(card, Look.body(at, at.getString(Words.advice(finding.trouble))), 6);
        if (!finding.codes.isEmpty()) {
            LinearLayout garage = Look.add(body, Look.card(at), 12);
            garage.addView(Look.heading(at, R.string.for_garage));
            for (Code code : finding.codes) {
                Look.add(garage, Look.bold(at, code.name + " · " + at.getString(Words.kind(code.kind)), 17), 10);
                String official = session.codes().title(code.name);
                Look.add(garage, Look.quiet(at, official.isEmpty() ? at.getString(R.string.no_title) : official), 2);
            }
        }
        if (finding.level == Level.STOP) Look.add(body, Look.button(at, R.string.road, true, () -> at.open(new RoadPage(at, check, all))), 20);
        Look.add(body, Look.button(at, R.string.report, false, () -> at.open(new ReportPage(at, check, all))), finding.level == Level.STOP ? 12 : 20);
    }
}
