package io.github.eugeniusz_gienek.autko;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;

import java.util.List;

/** The answer to "How's my car?", and everything that's in the way of it. */
final class HomePage extends Page {
    private CarView car;
    private TextView headline, words;
    /** What changes all the time, while the rest of the answer stays as it is. */
    private TextView heard, volts;
    private LinearLayout rest;
    private String showing = "";

    HomePage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.app_name);
    }

    @Override
    void build() {
        car = Look.add(body, new CarView(at), 4);
        headline = Look.add(body, Look.bold(at, "", 27), 14);
        headline.setGravity(Gravity.CENTER_HORIZONTAL);
        words = Look.add(body, Look.body(at, ""), 8);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        // TalkBack reads it by itself when it changes
        headline.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        rest = Look.add(body, Look.column(at), 0);
        showing = "";
        changed();
    }

    @Override
    void shown() {
        changed();
    }

    @Override
    void changed() {
        Session.Phase phase = session.phase;
        Check check = session.check;
        // Only if there's really something new, or somebody's finger lands on something else
        String now = phase + " " + (phase == Session.Phase.CHECKING ? session.step : "") + (phase == Session.Phase.DONE ? session.answer : "")
                + (phase == Session.Phase.NO_IGNITION ? session.volts : "") + (phase == Session.Phase.CHOOSE ? session.nearby.size() : "") + session.pretending()
                + session.connected() + Reminder.allowed(at);
        if (now.equals(showing)) {
            if (phase == Session.Phase.DONE && check != null) numbers(check);
            return;
        }
        showing = now;
        heard = volts = null;
        rest.removeAllViews();
        switch (phase) {
            case IDLE: case SEARCHING:
                face(null, true, false, false);
                boolean first = session.store().adapter() == null;
                say(R.string.searching, at.getString(first ? R.string.searching_first : R.string.searching_text));
                last();
                // Who has never had one connected may not know where it goes, or that it takes one at all
                if (first) {
                    button(R.string.socket, false, () -> at.open(new SocketAskPage(at)));
                    button(R.string.need, false, () -> at.open(new NeedPage(at)));
                }
                break;
            case NO_BLUETOOTH:
                face(null, false, false, true);
                say(R.string.no_bluetooth, at.getString(R.string.no_bluetooth_text));
                button(R.string.try_without, true, () -> at.open(new PretendPage(at)));
                break;
            case NEEDS_PERMISSION: permission(); break;
            case BLUETOOTH_OFF:
                face(null, false, false, true);
                say(R.string.bluetooth_off, at.getString(R.string.bluetooth_off_text));
                button(R.string.bluetooth_on, true, at::switchBluetoothOn);
                last();
                break;
            case LOCATION_OFF:
                face(null, false, false, true);
                say(R.string.location_off, at.getString(R.string.location_off_text));
                button(R.string.location_on, true, () -> at.go(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
                last();
                break;
            case NOT_FOUND: notFound(); break;
            case CHOOSE:
                face(null, true, false, false);
                say(R.string.choose, at.getString(R.string.choose_text));
                for (Finder.Near near : session.nearby) {
                    if (!near.likely && !session.store().adapters().contains(near.device.getAddress())) continue;
                    Look.add(rest, Look.entry(at, R.drawable.ic_plug, R.color.accent, ChoosePage.name(at, session, near), ChoosePage.below(at, session, near), () -> session.choose(near)), 12);
                }
                break;
            case CONNECTING:
                face(null, true, false, false);
                say(R.string.connecting, at.getString(R.string.connecting_text, session.adapter));
                break;
            case CANT_CONNECT:
                face(null, true, false, false);
                say(R.string.cant_connect, at.getString(R.string.cant_connect_text));
                steps(R.string.cant_connect_1, R.string.cant_connect_2, R.string.cant_connect_3);
                button(R.string.search_again, true, session::searchAgain);
                last();
                button(R.string.choose_other, false, () -> at.open(new ChoosePage(at)));
                break;
            case NO_ADAPTER:
                face(null, false, false, true);
                say(R.string.no_adapter, at.getString(R.string.no_adapter_text, session.adapter));
                button(R.string.choose_other, true, () -> {
                    session.forgetAdapter();
                    at.open(new ChoosePage(at));
                });
                button(R.string.again, false, session::again);
                break;
            case CHECKING:
                face(null, false, true, false);
                switch (session.step) {
                    case BATTERY: say(R.string.checking_battery, at.getString(R.string.checking_text)); break;
                    case CAR: say(R.string.checking_car, at.getString(R.string.checking_text)); break;
                    case CODES: say(R.string.checking_codes, at.getString(R.string.checking_text)); break;
                    default: say(R.string.checking_values, at.getString(R.string.checking_text));
                }
                break;
            case NO_IGNITION: noIgnition(); break;
            case DONE:
                if (check != null) answer(check);
        }
    }

    private void face(Level level, boolean searching, boolean thinking, boolean asleep) {
        car.show(level, searching, thinking, asleep);
    }

    private void say(int title, CharSequence text) {
        headline.setText(title);
        words.setText(text);
    }

    private void button(int text, boolean important, Runnable what) {
        Look.add(rest, Look.button(at, text, important, what), rest.getChildCount() == 0 ? 22 : 12);
    }

    /** What to try, one after the other. */
    private void steps(int... texts) {
        LinearLayout card = Look.add(rest, Look.card(at), 20);
        for (int i = 0; i < texts.length; i++) {
            LinearLayout row = Look.row(at);
            row.setGravity(Gravity.TOP);
            TextView number = Look.bold(at, String.valueOf(i + 1), 18);
            number.setTextColor(at.getColor(R.color.accent));
            row.addView(number, new LinearLayout.LayoutParams(Look.dp(at, 28), LinearLayout.LayoutParams.WRAP_CONTENT));
            row.addView(Look.body(at, at.getString(texts[i])), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            Look.add(card, row, i == 0 ? 0 : 14);
        }
    }

    private void permission() {
        face(null, false, false, false);
        say(R.string.welcome, at.getString(R.string.welcome_text));
        steps(R.string.welcome_1, R.string.welcome_2, android.os.Build.VERSION.SDK_INT >= 31 ? R.string.welcome_3 : R.string.welcome_3_old);
        button(at.asked() ? R.string.allow_again : R.string.allow, true, at::allow);
        button(R.string.need, false, () -> at.open(new NeedPage(at)));
        button(R.string.socket, false, () -> at.open(new SocketAskPage(at)));
        button(R.string.try_without, false, () -> at.open(new PretendPage(at)));
    }

    private void notFound() {
        face(null, true, false, false);
        say(R.string.not_found, at.getString(R.string.not_found_text));
        button(R.string.search_again, true, session::searchAgain);
        last();
        steps(R.string.not_found_0, R.string.not_found_1, R.string.not_found_2, R.string.not_found_3, R.string.not_found_4);
        button(R.string.socket, false, () -> at.open(new SocketAskPage(at)));
        if (session.store().adapter() == null) button(R.string.need, false, () -> at.open(new NeedPage(at)));
        button(R.string.choose_list, false, () -> at.open(new ChoosePage(at)));
        button(R.string.bluetooth_settings, false, () -> at.go(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
        button(R.string.try_without, false, () -> at.open(new PretendPage(at)));
    }

    private void noIgnition() {
        face(null, false, true, false);
        say(R.string.no_ignition, at.getString(R.string.no_ignition_text));
        if (!session.pretending() && session.address != null) which(session.store().visits(session.address));
        steps(R.string.no_ignition_1, R.string.no_ignition_2, R.string.no_ignition_3);
        if (!Double.isNaN(session.volts)) {
            Check battery = new Check();
            battery.volts = session.volts;
            battery.trusted = session.trusted || session.pretending();
            battery.assumed = session.assumed;
            Answer.battery(at, rest, battery, true);
        }
        button(R.string.start_test, false, () -> at.open(new StartPage(at)));
        last();
    }

    private void answer(Check check) {
        List<Finding> findings = session.findings;
        Level level = session.today(check, Judge.level(check, findings));
        face(level, false, false, false);
        say(Words.headline(level, check), at.getString(Answer.text(level, check)));
        if (!session.pretending()) {
            heard = Look.add(rest, Look.quiet(at, ""), 14);
            heard.setGravity(Gravity.CENTER_HORIZONTAL);
            which(check.vin);
        }
        // Nobody should start an engine that has to stay off
        if (level == Level.STOP) button(R.string.road, true, () -> at.open(new RoadPage(at, session.check, session.findings)));
        volts = Answer.show(at, rest, check, findings);
        // That one needs the adapter
        boolean test = level != Level.STOP && session.connected();
        if (test) Look.add(rest, Look.button(at, R.string.start_test, true, () -> at.open(new StartPage(at))), 22);
        Look.add(rest, Look.button(at, R.string.report, !test && level != Level.STOP, () -> at.open(new ReportPage(at, session.check, session.findings))), test ? 12 : 22);
        Look.add(rest, Look.button(at, R.string.again, false, session::again), 12);
        if (!session.pretending()) {
            if (session.connected() && session.store().remembers()) Look.add(rest, Look.entry(at, R.drawable.ic_car, R.color.accent, at.getString(R.string.stay_card), at.getString(R.string.stay_card_text), null), 22);
            finished();
            Look.add(rest, Look.entry(at, R.drawable.ic_car, R.color.accent, Cars.label(at, session, check.vin),
                    at.getString(check.vin.isEmpty() ? R.string.car_unknown_text : R.string.car_text), () -> at.open(new HistoryPage(at, check.vin))), 14);
        }
        Answer.limits(at, rest);
        numbers(check);
    }

    /** The newest ones, and how new they are. An old "Everything looks good" mustn't pass for one of today. */
    private void numbers(Check check) {
        if (volts != null) set(volts, Answer.volts(at, check, session.now(check)));
        if (heard != null) set(heard, at.getString(session.connected() ? R.string.heard : R.string.heard_last, Look.when(at, session.heard)));
    }

    /** TalkBack and the layout shouldn't get busy for nothing. */
    private static void set(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    /** With several cars it has to say which one this is, before anybody has the wrong one repaired. */
    private void which(String vin) {
        if (vin.isEmpty() || !Cars.several(session)) return;
        Look.add(rest, Look.entry(at, R.drawable.ic_car, R.color.accent, Cars.label(at, session, vin), at.getString(R.string.car_other), () -> at.open(new ChoosePage(at))), 22);
    }

    /** The adapter takes a bit from the battery all the time, so it shouldn't stay in the car for nothing. */
    private void finished() {
        boolean there = session.connected();
        LinearLayout card = Look.add(rest, Look.card(at), there ? 12 : 22);
        LinearLayout top = Look.row(at);
        top.addView(Look.icon(at, there ? R.drawable.ic_plug : R.drawable.ic_fine, there ? R.color.accent : R.color.fine, 30));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(Look.dp(at, 16));
        top.addView(Look.bold(at, at.getString(there ? R.string.unplug : R.string.unplugged), 18), wide);
        card.addView(top);
        Look.add(card, Look.quiet(at, at.getString(there ? R.string.unplug_text : R.string.unplugged_text)), 8);
        if (there && Reminder.allowed(at) && session.store().noReminder()) {
            // Somebody has switched it off on the notification, and may want it back
            Look.add(card, Look.button(at, R.string.remind, false, () -> {
                session.store().noReminder(false);
                showing = "";
                changed();
            }), 14);
        }
        if (there && !Reminder.allowed(at) && !session.store().noReminder()) {
            Look.add(card, Look.button(at, R.string.remind, false, at::allowReminder), 14);
            Look.add(card, Look.button(at, R.string.remind_no, false, () -> {
                session.store().noReminder(true);
                showing = "";
                changed();
            }), 10);
        }
    }

    /** Without an adapter there's still what it said the last time. */
    private void last() {
        Store.Entry last = session.store().last();
        if (last == null || session.pretending()) return;
        Level level = session.today(last.check, last.level);
        Look.add(rest, Look.entry(at, Look.sign(level), Look.color(level), at.getString(R.string.last_check),
                (Cars.several(session) ? Cars.label(at, session, last.check.vin) + "\n" : "") + Look.when(at, last.time) + "\n" + at.getString(Words.headline(level, last.check)), () -> at.open(new ResultPage(at, last))), 26);
    }
}
