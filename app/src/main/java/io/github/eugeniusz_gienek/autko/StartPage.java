package io.github.eugeniusz_gienek.autko;

import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.util.concurrent.atomic.AtomicBoolean;

/** Is it the battery? Somebody starts the engine, and Autko watches. */
final class StartPage extends Page {
    private enum Part { BEFORE, WATCHING, AFTER }

    /** The last one, for the report. */
    static volatile StartTest last;
    static volatile StartTest.Grade lastGrade;
    static volatile long lastTime;

    private Part part = Part.BEFORE;
    private volatile StartTest test;
    private volatile double now = Double.NaN;
    private TextView headline, words, volts;
    private double celsius = Double.NaN;
    /** The screen has shown the last news. */
    private final AtomicBoolean told = new AtomicBoolean(true);

    StartPage(MainActivity at) {
        super(at);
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
        if (session.phase != Session.Phase.DONE && session.phase != Session.Phase.NO_IGNITION) {
            at.home();
            return;
        }
        Check check = session.check;
        // The engine's surroundings are as warm as the battery, if it stood for a while
        if (check != null && !check.running) celsius = check.value(Value.OUTSIDE);
        if (check != null && Double.isNaN(celsius) && !check.running) celsius = check.value(Value.INTAKE_AIR);
        StartTest test = new StartTest();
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
                if (test.alreadyRunning()) break;
            }
            at.runOnUiThread(() -> finish(test));
        });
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
        StartTest.Grade grade = grade(finished);
        if (!finished.alreadyRunning()) {
            last = finished;
            lastGrade = grade;
            lastTime = System.currentTimeMillis();
            session.store().add(finished, grade, session.pretending());
        }
        rebuild();
    }

    private StartTest.Grade grade(StartTest test) {
        synchronized (test) {
            return test.grade(celsius);
        }
    }

    private void after() {
        StartTest test = this.test;
        if (test.alreadyRunning()) {
            Look.add(body, Look.bold(at, at.getString(R.string.start_was_on), 25), 6);
            Look.add(body, Look.body(at, at.getString(R.string.start_was_on_text)), 12);
            Look.add(body, Look.button(at, R.string.start_repeat, true, this::repeat), 22);
            return;
        }
        Words.Start result = Words.start(test, grade(test));
        CarView car = Look.add(body, new CarView(at), 4);
        car.show(result.level, false, false, false);
        TextView title = Look.add(body, Look.bold(at, at.getString(result.title), 26), 14);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        for (int text : result.texts) Look.add(body, Look.body(at, at.getString(text)), 12);

        LinearLayout card = Look.add(body, Look.card(at), 20);
        card.addView(Look.heading(at, R.string.start_numbers));
        for (String[] row : Words.numbers(at, test)) card.addView(Look.pair(at, row[0], row[1]));
        Look.add(body, Look.button(at, R.string.done, true, () -> {
            at.home();
            // Now that the engine runs, there may be more to see
            session.again();
        }), 22);
        Look.add(body, Look.button(at, R.string.start_repeat, false, this::repeat), 12);
        if (session.check != null) Look.add(body, Look.button(at, R.string.report, false, () -> at.open(new ReportPage(at))), 12);
    }

    private void repeat() {
        part = Part.BEFORE;
        test = null;
        rebuild();
    }

    @Override
    void hidden() {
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
        // Lost on the way: the first page explains it and looks for the adapter
        switch (session.phase) {
            case SEARCHING: case BLUETOOTH_OFF: case NOT_FOUND: case CONNECTING: case CANT_CONNECT: at.home(); break;
            default:
        }
    }
}
