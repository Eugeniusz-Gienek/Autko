package io.github.eugeniusz_gienek.autko;

import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;

/** To hold under a mechanic's nose, or to send. */
final class ReportPage extends Page {
    ReportPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.report_title);
    }

    @Override
    void build() {
        Check check = session.check;
        if (check == null) {
            Look.add(body, Look.body(at, at.getString(R.string.report_none)), 6);
            Look.add(body, Look.button(at, R.string.again, true, () -> {
                at.home();
                session.start();
            }), 20);
            return;
        }
        Report report = new Report(at, check, session.findings, session.codes());
        if (session.pretending()) Look.add(body, Look.quiet(at, at.getString(R.string.pretending)), 0);
        Look.add(body, Look.button(at, R.string.share, true, () -> at.go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, at.getString(R.string.report_title)).putExtra(Intent.EXTRA_TEXT, report.text()), null))), 4);
        for (Report.Part part : report.parts) {
            LinearLayout card = Look.add(body, Look.card(at), 14);
            TextView title = Look.bold(at, part.title, 19);
            if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
            card.addView(title);
            for (String line : part.lines) {
                TextView text = Look.text(at, line, 17, R.color.ink);
                text.setTextIsSelectable(true);
                Look.add(card, text, 10);
            }
            for (String[] row : part.rows) card.addView(Look.pair(at, row[0], row[1]));
        }
    }
}
