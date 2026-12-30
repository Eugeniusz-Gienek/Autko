package io.github.eugeniusz_gienek.autko;

import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Elm;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Is it the battery? Somebody starts the engine, and Autko watches. */
final class StartPage extends Page {
    private enum Part { BEFORE, WATCHING, AFTER }

    private Part part = Part.BEFORE;
    private volatile StartTest test;
    private StartResult result;
    private volatile double now = Double.NaN;
    private TextView headline, words, volts;
    private volatile double celsius = Double.NaN;
    /** The screen has shown the last news. */
    private final AtomicBoolean told = new AtomicBoolean(true);

    StartPage(MainActivity at) {
        super(at);
    }

    /** Only shows an earlier one. */
    StartPage(MainActivity at, StartResult earlier) {
        super(at);
        result = earlier;
        part = Part.AFTER;
    }

    @Override
    String title() {
        return at.getString(R.string.start_test);
    }

    @Override
    void build() {
        switch (part) {
            case BEFORE: before(); break;
            case WATCHING: watching(); break;
            default: after();
        }
    }

    private void before() {
        Look.add(body, Look.body(at, at.getString(R.string.start_intro)), 6);
        LinearLayout card = Look.add(body, Look.card(at), 18);
        int[] steps = {R.string.start_step_1, R.string.start_step_2, R.string.start_step_3};
        for (int i = 0; i < steps.length; i++) Look.add(card, Look.body(at, (i + 1) + ".  " + at.getString(steps[i])), i == 0 ? 0 : 12);
        Look.add(body, Look.button(at, R.string.start_ready, true, this::begin), 22);
        Look.add(body, Look.quiet(at, at.getString(R.string.start_morning)), 18);
    }

    private void begin() {
        if (!session.connected() || session.phase != Session.Phase.DONE && session.phase != Session.Phase.NO_IGNITION) {
            // Pulled out in the meantime: the first page looks for it
            at.home();
            session.again();
            return;
        }
        Check check = session.check;
        // The engine's surroundings are as warm as the battery, if it stood for a while
        if (check != null && !check.running) celsius = check.value(Value.OUTSIDE);
        if (check != null && Double.isNaN(celsius) && !check.running) celsius = check.value(Value.INTAKE_AIR);
        boolean trusted = session.trusted || session.pretending();
        StartTest test = session.startTest(trusted);
        this.test = test;
        now = Double.NaN;
        part = Part.WATCHING;
        told.set(true);
        rebuild();
        // Until then the car gets asked every few seconds if it's awake. Now only the battery matters
        session.pauseForTask();
        session.take(elm -> {
            if (session.pretendCar() != null) session.pretendCar().startSoon();
            long begin = SystemClock.elapsedRealtime();
            while (!session.stopped() && !test.done(SystemClock.elapsedRealtime()) && SystemClock.elapsedRealtime() - begin < 180000) {
                double volts = elm.volts();
                now = volts;
                synchronized (test) {
                    test.add(SystemClock.elapsedRealtime(), volts);
                }
                // The screen doesn't need to know faster than somebody can read
                if (told.compareAndSet(true, false)) at.runOnUiThread(this::news);
                if (test.alreadyRunning() && !stands(elm, test)) break;
            }
            if (Double.isNaN(celsius) && test.state() == StartTest.State.STARTED) {
                // It was asleep before. A cold battery is allowed to be weaker, so that has to be known
                try {
                    elm.greetCar();
                    Set<Value> supported = Check.supported(elm);
                    double outside = Check.one(elm, Value.OUTSIDE, supported);
                    celsius = Double.isNaN(outside) ? Check.one(elm, Value.INTAKE_AIR, supported) : outside;
                } catch (Elm.Silent e) {
                    // Then as if it was warm
                } catch (IOException e) {
                    // Lost only now, and that doesn't take away what has been measured
                    at.runOnUiThread(() -> finish(test));
                    throw e;
                }
            }
            at.runOnUiThread(() -> finish(test));
        });
    }

    /** With so much voltage the engine usually runs, but the car knows better. */
    private static boolean stands(Elm elm, StartTest test) throws IOException {
        double rpm;
        try {
            elm.greetCar();
            rpm = Check.one(elm, Value.RPM, Check.supported(elm));
        } catch (Elm.Silent e) {
            // It's asleep, so nothing runs
            rpm = 0;
        }
        if (!(rpm <= 300)) return false;
        synchronized (test) {
            test.standing();
        }
        return true;
    }

    private void watching() {
        CarView car = Look.add(body, new CarView(at), 4);
        car.show(null, false, true, false);
        headline = Look.add(body, Look.bold(at, at.getString(R.string.start_wait), 26), 14);
        headline.setGravity(Gravity.CENTER_HORIZONTAL);
        headline.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        words = Look.add(body, Look.body(at, at.getString(R.string.start_wait_text)), 8);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        volts = Look.add(body, Look.bold(at, "", 40), 18);
        volts.setGravity(Gravity.CENTER_HORIZONTAL);
        Look.add(body, Look.button(at, R.string.start_doesnt, false, () -> {
            if (test != null) finish(test);
        }), 26);
    }

    private void news() {
        told.set(true);
        StartTest test = this.test;
        if (part != Part.WATCHING || test == null) return;
        if (!Double.isNaN(now)) volts.setText(Look.volts(at, now));
        int tries = test.attempts.size();
        switch (test.state()) {
            case READY:
                headline.setText(tries == 0 ? R.string.start_now : R.string.start_again);
                words.setText(tries == 0 ? at.getString(R.string.start_now_text) : at.getResources().getQuantityString(R.plurals.start_again_text, tries, tries));
                break;
            case CRANKING:
                headline.setText(R.string.start_turning);
                words.setText("");
                break;
            case STARTED:
                headline.setText(R.string.start_runs);
                words.setText(R.string.start_runs_text);
                break;
            default:
        }
    }

    private void finish(StartTest finished) {
        if (part != Part.WATCHING || finished != test) return;
        session.endTask();
        part = Part.AFTER;
        if (!finished.alreadyRunning()) {
            synchronized (finished) {
                result = session.startResult(finished, celsius);
                if (session.check != null) result.vin = session.check.vin;
            }
            session.tested(result);
        }
        rebuild();
    }

    private void after() {
        StartTest test = this.test;
        if (test != null && test.alreadyRunning()) {
            Look.add(body, Look.bold(at, at.getString(R.string.start_was_on), 25), 6);
            Look.add(body, Look.body(at, at.getString(R.string.start_was_on_text)), 12);
            Look.add(body, Look.button(at, R.string.start_repeat, true, this::repeat), 22);
            return;
        }
        Words.Start words = Words.start(result);
        CarView car = Look.add(body, new CarView(at), 4);
        // A smile would say that it's fine, and nobody knows that
        car.show(result.grade == StartTest.Grade.OLD && words.level == Level.FINE ? null : words.level, false, false, false);
        TextView title = Look.add(body, Look.bold(at, at.getString(words.title), 26), 14);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int text : words.texts) Look.add(body, Look.body(at, at.getString(text)), 12);

        LinearLayout card = Look.add(body, Look.card(at), 20);
        card.addView(Look.heading(at, R.string.start_numbers));
        if (result.curve.size() > 5) Look.add(card, new CurveView(at, result), 14);
        for (String[] row : Words.numbers(at, result)) card.addView(Look.pair(at, row[0], row[1]));
        if (test == null) return;
        Look.add(body, Look.button(at, R.string.done, true, () -> {
            at.home();
            // Now that the engine runs, there may be more to see
            session.again();
        }), 22);
        Look.add(body, Look.button(at, R.string.start_repeat, false, this::repeat), 12);
        Check check = session.check;
        if (check != null) Look.add(body, Look.button(at, R.string.report, false, () -> at.open(new ReportPage(at, check, session.findings))), 12);
        if (!result.started) Look.add(body, Look.button(at, R.string.road, false, () -> at.open(new RoadPage(at, check, session.findings))), 12);
    }

    private void repeat() {
        part = Part.BEFORE;
        test = null;
        rebuild();
    }

    @Override
    void hidden() {
        if (part == Part.AFTER && test == null) return;
        if (part == Part.WATCHING) {
            test = null;
            session.endTask();
            part = Part.BEFORE;
        }
        // It was waiting for the ignition before
        if (session.phase == Session.Phase.CHECKING || session.phase == Session.Phase.NO_IGNITION) session.again();
    }

    @Override
    void changed() {
        if (part == Part.AFTER && test == null) return;
        // Lost on the way: the first page explains it and looks for the adapter
        if (part == Part.WATCHING && !session.connected()) {
            at.home();
            session.again();
            return;
        }
        switch (session.phase) {
            case SEARCHING: case BLUETOOTH_OFF: case NOT_FOUND: case CONNECTING: case CANT_CONNECT: at.home(); break;
            default:
        }
    }
}
