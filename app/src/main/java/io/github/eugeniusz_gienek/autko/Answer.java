package io.github.eugeniusz_gienek.autko;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Battery;
import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;

import java.util.List;

/** What a check says, card by card. The same for the one that has just been made and for earlier ones. */
final class Answer {
    private Answer() {
    }

    static int text(Level level) {
        switch (level) {
            case FINE: return R.string.level_fine_text;
            case LATER: return R.string.level_later_text;
            case SOON: return R.string.level_soon_text;
            default: return R.string.level_stop_text;
        }
    }

    static void show(MainActivity at, LinearLayout into, Check check, List<Finding> findings) {
        for (Finding finding : findings) {
            Look.add(into, Look.entry(at, Look.sign(finding.level), Look.color(finding.level), Words.title(at, finding),
                    at.getString(R.string.tap_for_more), () -> at.open(new FindingPage(at, check, finding, findings))), into.getChildCount() == 0 ? 22 : 12);
        }
        battery(at, into, check.battery(), check.volts);
        if (Judge.forgetful(check)) {
            LinearLayout card = Look.add(into, Look.card(at), 12);
            Look.add(card, Look.bold(at, at.getString(R.string.forgetful), 18), 0);
            Look.add(card, Look.quiet(at, at.getString(R.string.forgetful_text)), 4);
        }
    }

    static void battery(MainActivity at, LinearLayout into, Battery battery, double volts) {
        LinearLayout card = Look.add(into, Look.card(at), into.getChildCount() == 0 ? 22 : 12);
        LinearLayout top = Look.row(at);
        top.addView(Look.icon(at, R.drawable.ic_battery, battery == Battery.UNSURE || battery == Battery.UNKNOWN ? R.color.quiet : Look.color(battery.level), 30));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(Look.dp(at, 16));
        top.addView(Look.bold(at, at.getString(Words.title(battery)), 18), wide);
        TextView number = Look.bold(at, Double.isNaN(volts) ? "–" : (battery == Battery.UNSURE ? "≈ " : "") + Look.volts(at, volts), 20);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        beside.setMarginStart(Look.dp(at, 10));
        top.addView(number, beside);
        card.addView(top);
        Look.add(card, Look.quiet(at, at.getString(Words.text(battery))), 8);
    }

    static void limits(MainActivity at, LinearLayout into) {
        TextView limits = Look.add(into, Look.quiet(at, at.getString(R.string.limits)), 22);
        limits.setGravity(Gravity.CENTER_HORIZONTAL);
    }
}
