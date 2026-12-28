package io.github.eugeniusz_gienek.autko;

import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;

/** What Autko is, what it doesn't do, and where it comes from. */
final class AboutPage extends Page {
    private static final String SOURCE = "https://github.com/Eugeniusz-Gienek/Autko";

    AboutPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.about);
    }

    @Override
    void build() {
        Look.add(body, Look.body(at, at.getString(R.string.about_text)), 6);
        card(R.string.about_reads, R.string.about_reads_text);
        card(R.string.about_private, R.string.about_private_text);
        card(R.string.about_limits, R.string.about_limits_text);
        card(R.string.about_free, R.string.about_free_text);
        Look.add(body, Look.button(at, R.string.about_source, false, () -> at.go(new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE)))), 18);
        Look.add(body, Look.quiet(at, at.getString(R.string.version, BuildConfig.VERSION_NAME)), 18);
    }

    private void card(int title, int text) {
        LinearLayout card = Look.add(body, Look.card(at), 14);
        card.addView(Look.heading(at, title));
        Look.add(card, Look.quiet(at, at.getString(text)), 6);
    }
}
