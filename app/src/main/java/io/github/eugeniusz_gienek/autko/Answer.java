package io.github.eugeniusz_gienek.autko;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Battery;
import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.Trend;

import java.util.List;

/** What a check says, card by card. The same for the one that has just been made and for earlier ones. */
final class Answer {
    private Answer() {
    }

    static int text(Level level, Check check) {
        if (Words.today(level, check)) return R.string.level_today_text;
        switch (level) {
            case FINE: return R.string.level_fine_text;
            case LATER: return R.string.level_later_text;
            case SOON: return R.string.level_soon_text;
            default: return R.string.level_stop_text;
        }
    }

    /** @return the battery's volts, see battery */
    static TextView show(MainActivity at, LinearLayout into, Check check, List<Finding> findings) {
        for (Finding finding : findings) {
            Look.add(into, Look.entry(at, Look.sign(finding.level), Look.color(finding.level), Words.title(at, finding),
                    at.getString(R.string.tap_for_more), () -> at.open(new FindingPage(at, check, finding, findings))), into.getChildCount() == 0 ? 22 : 12);
        }
        StartResult test = Session.get(at).start(check);
        if (test != null && test.level() != Level.FINE) {
            Look.add(into, Look.entry(at, Look.sign(test.level()), Look.color(test.level()), at.getString(Words.start(test).title),
                    at.getString(R.string.start_test) + "\n" + at.getString(R.string.tap_for_more), () -> at.open(new StartPage(at, test))), into.getChildCount() == 0 ? 22 : 12);
        }
        if (Session.get(at).newest(check)) {
            for (Trend trend : Session.get(at).trends(check)) {
                if (trend.level == Level.FINE) continue;
                Look.add(into, Look.entry(at, Look.sign(trend.level), Look.color(trend.level), at.getString(Words.title(trend.says)),
                        at.getString(R.string.over) + "\n" + at.getString(R.string.tap_for_more), () -> at.open(new OverPage(at, check))), into.getChildCount() == 0 ? 22 : 12);
            }
        }
        TextView volts = battery(at, into, check, false);
        if (Judge.forgetful(check)) {
            LinearLayout card = Look.add(into, Look.card(at), 12);
            Look.add(card, Look.bold(at, at.getString(R.string.forgetful), 18), 0);
            Look.add(card, Look.quiet(at, at.getString(R.string.forgetful_text)), 4);
        }
        return volts;
    }

    /**
     * @param asleep the car hasn't said anything yet, there's only the adapter
     * @return the volts, for somebody who knows newer ones later
     */
    static TextView battery(MainActivity at, LinearLayout into, Check check, boolean asleep) {
        Battery battery = check.battery();
        boolean unsure = battery == Battery.UNSURE, assumed = unsure && check.assumed != 0;
        LinearLayout card = Look.add(into, Look.card(at), into.getChildCount() == 0 ? 22 : 12);
        LinearLayout top = Look.row(at);
        top.addView(Look.icon(at, R.drawable.ic_battery, assumed ? R.color.fine : unsure || battery == Battery.UNKNOWN ? R.color.quiet : Look.color(battery.level), 30));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(Look.dp(at, 16));
        top.addView(Look.bold(at, at.getString(assumed ? R.string.battery_probably : Words.title(battery)), 18), wide);
        TextView number = Look.bold(at, volts(at, check), 20);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        beside.setMarginStart(Look.dp(at, 10));
        top.addView(number, beside);
        card.addView(top);
        String text = assumed ? at.getString(asleep ? R.string.battery_probably_text : R.string.battery_probably_awake, Look.volts(at, check.assumed))
                : unsure && !asleep ? at.getString(R.string.battery_unsure_awake) : at.getString(Words.text(battery));
        Look.add(card, Look.quiet(at, text), 8);
        if (check.lost() > 0) Look.add(card, Look.quiet(at, at.getString(R.string.battery_lost, Look.volts(at, check.volts))), 8);
        // Only as long as it's this adapter
        Session session = Session.get(at);
        if (unsure && session.connected() && !session.pretending() && (asleep || check == session.check)) {
            Look.add(card, Look.button(at, R.string.have_multimeter, false, () -> at.open(new VoltagePage(at))), 14);
        }
        return number;
    }

    /** What the battery has, and whether that's sure. */
    static String volts(MainActivity at, Check check) {
        return volts(at, check, check.best());
    }

    static String volts(MainActivity at, Check check, double now) {
        return Double.isNaN(check.volts) ? "–" : (check.trusted || check.lost() > 0 ? "" : "≈ ") + Look.volts(at, now);
    }

    static void limits(MainActivity at, LinearLayout into) {
        TextView limits = Look.add(into, Look.quiet(at, at.getString(R.string.limits)), 22);
        limits.setGravity(Gravity.CENTER_HORIZONTAL);
    }
}
