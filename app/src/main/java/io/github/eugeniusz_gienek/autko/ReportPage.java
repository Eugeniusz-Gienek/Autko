package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.StartResult;

import java.util.List;
import java.util.Locale;

/** To hold under a mechanic's nose, or to send. The mechanic may speak another language than the owner. */
final class ReportPage extends Page {
    private final Check check;
    private final List<Finding> findings;

    ReportPage(MainActivity at, Check check, List<Finding> findings) {
        super(at);
        this.check = check;
        this.findings = findings;
    }

    @Override
    String title() {
        return at.getString(R.string.report_title);
    }

    /** The same app, but its words in another language. */
    static Context in(Context c, String tag) {
        Configuration configuration = new Configuration(c.getResources().getConfiguration());
        configuration.setLocales(new LocaleList(Locale.forLanguageTag(tag)));
        return c.createConfigurationContext(configuration);
    }

    static Report report(MainActivity at, Session session, Context language, Check check, List<Finding> findings) {
        StartResult start = session.start;
        // The newest one, if it belongs to this check. There may be other cars in between
        if (start == null || Math.abs(start.time - check.time) > 12 * 3600 * 1000L || !start.vin.isEmpty() && !start.vin.equals(check.vin)) {
            start = session.pretending() ? null : session.store().start(check);
        }
        String name = check.vin.isEmpty() ? "" : session.store().carName(check.vin), brand = session.brands().of(check.vin);
        return new Report(language, check, findings, session.codes(), start, name.isEmpty() || brand.isEmpty() || name.contains(brand) ? name + (name.isEmpty() ? brand : "") : name + " (" + brand + ")");
    }

    @Override
    void build() {
        String app = Look.locale(at).getLanguage(), chosen = session.store().reportLanguage();
        if (chosen.isEmpty()) chosen = app;

        // A row of its own at the top: whoever holds the phone now sees their language first
        LinearLayout languages = Look.add(body, Look.row(at), 2);
        languages.setBackground(Look.shape(at, R.color.accent_soft, 18));
        for (String tag : LanguagePage.TAGS) {
            if (tag.isEmpty()) continue;
            boolean now = chosen.startsWith(tag);
            TextView name = Look.bold(at, at.getString(LanguagePage.name(tag)), 16);
            name.setGravity(Gravity.CENTER);
            name.setMinHeight(Look.dp(at, 52));
            name.setTextColor(at.getColor(now ? R.color.on_accent : R.color.accent));
            if (now) name.setBackground(Look.shape(at, R.color.accent, 18));
            name.setSelected(now);
            name.setOnClickListener(v -> {
                session.store().reportLanguage(tag);
                rebuild();
            });
            // The longer name gets more room, otherwise it breaks in the middle with large letters
            float room = name.getPaint().measureText(name.getText().toString()) + Look.dp(at, 24);
            languages.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, room));
        }

        Context language = in(at, chosen);
        Report report = report(at, session, language, check, findings);
        if (session.pretending()) Look.add(body, Look.quiet(at, language.getString(R.string.pretending)), 14);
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
        // In the owner's language again, it's the owner who sends it
        Look.add(body, Look.button(at, R.string.share, true, () -> at.go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Autko · " + report.heading).putExtra(Intent.EXTRA_TEXT, report.text()), null))), 20);
    }
}
