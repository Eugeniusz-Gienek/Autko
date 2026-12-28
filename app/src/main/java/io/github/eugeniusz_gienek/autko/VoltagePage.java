package io.github.eugeniusz_gienek.autko;

import android.os.SystemClock;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** For somebody with a multimeter: makes the adapter's volts right. */
final class VoltagePage extends Page {
    private volatile double raw = Double.NaN;
    private double correction;
    private TextView big, small, state;

    VoltagePage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.adjust);
    }

    @Override
    void build() {
        double known = session.store().correction(session.address);
        correction = Double.isNaN(known) ? session.assumed : known;
        Look.add(body, Look.body(at, at.getString(R.string.adjust_intro)), 6);
        LinearLayout card = Look.add(body, Look.card(at), 18);
        big = Look.add(card, Look.bold(at, "–", 44), 0);
        big.setGravity(Gravity.CENTER_HORIZONTAL);
        small = Look.add(card, Look.quiet(at, ""), 2);
        small.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout buttons = Look.add(card, Look.row(at), 14);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        half.setMarginEnd(Look.dp(at, 10));
        buttons.addView(Look.button(at, R.string.adjust_less, false, () -> change(-0.1)), half);
        buttons.addView(Look.button(at, R.string.adjust_more, false, () -> change(0.1)), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        state = Look.add(body, Look.quiet(at, ""), 14);
        Look.add(body, Look.button(at, R.string.adjust_auto, false, () -> {
            session.correct(Double.NaN);
            correction = session.assumed;
            show();
        }), 14);
        show();
    }

    private void change(double by) {
        correction = Math.round((correction + by) * 20) / 20.0;
        correction = Math.max(-3, Math.min(3, correction));
        session.correct(correction);
        show();
    }

    private void show() {
        if (!Double.isNaN(raw)) {
            big.setText(Look.volts(at, raw + correction));
            small.setText(at.getString(R.string.adjust_raw, Look.volts(at, raw)));
        }
        double known = session.store().correction(session.address);
        boolean compared = !Double.isNaN(known);
        String added = String.format(Look.locale(at), "%+.1f ", compared ? known : session.assumed) + Look.unit(at, "V");
        state.setText(!compared && session.assumed == 0 ? at.getString(R.string.adjust_state_none)
                : at.getString(!compared ? R.string.adjust_state_assumed : session.store().byHand(session.address) ? R.string.adjust_state_hand : R.string.adjust_state_car, added));
    }

    @Override
    void shown() {
        session.pauseForTask();
        session.take(elm -> {
            while (!session.stopped()) {
                raw = elm.uncorrected();
                at.runOnUiThread(this::show);
                SystemClock.sleep(250);
            }
        });
    }

    @Override
    void hidden() {
        session.endTask();
        if (session.phase == Session.Phase.NO_IGNITION) session.again();
    }

    @Override
    void changed() {
        if (!session.connected()) at.home();
    }
}
