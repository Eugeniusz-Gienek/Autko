package io.github.eugeniusz_gienek.autko;

import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** For somebody who has installed Autko and doesn't know yet that it needs an adapter: what it is, and which one to get. */
final class NeedPage extends Page {
    NeedPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.need);
    }

    @Override
    void build() {
        Look.add(body, Look.bold(at, at.getString(R.string.need_title), 24), 6);
        Look.add(body, Look.body(at, at.getString(R.string.need_text)), 8);

        LinearLayout which = Look.add(body, Look.card(at), 18);
        which.addView(Look.heading(at, R.string.need_which));
        int[] points = {R.string.need_1, R.string.need_2, R.string.need_3};
        for (int i = 0; i < points.length; i++) {
            LinearLayout row = Look.row(at);
            row.setGravity(Gravity.TOP);
            TextView number = Look.bold(at, String.valueOf(i + 1), 18);
            number.setTextColor(at.getColor(R.color.accent));
            row.addView(number, new LinearLayout.LayoutParams(Look.dp(at, 28), LinearLayout.LayoutParams.WRAP_CONTENT));
            row.addView(Look.body(at, at.getString(points[i])), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            Look.add(which, row, 14);
        }
        Look.add(which, Look.quiet(at, at.getString(R.string.need_tested)), 16);

        LinearLayout car = Look.add(body, Look.card(at), 14);
        car.addView(Look.heading(at, R.string.need_car));
        Look.add(car, Look.body(at, at.getString(R.string.need_car_text)), 8);

        // No shop gets recommended, and Autko itself has no internet: that's the browser's job
        Look.add(body, Look.button(at, R.string.need_search, true, () -> at.go(new Intent(Intent.ACTION_VIEW,
                new Uri.Builder().scheme("https").authority("duckduckgo.com").path("/").appendQueryParameter("q", at.getString(R.string.need_words)).build()))), 20);
        Look.add(body, Look.button(at, R.string.try_without, false, () -> at.open(new PretendPage(at))), 12);
    }
}
