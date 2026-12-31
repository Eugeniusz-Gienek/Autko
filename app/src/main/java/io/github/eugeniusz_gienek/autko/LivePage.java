package io.github.eugeniusz_gienek.autko;

import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Value;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** All values that the car tells, again and again. */
final class LivePage extends Page {
    /** These change slowly or not at all. Once in a while is enough. */
    private static final Set<Value> SLOW = EnumSet.of(Value.KM_WITH_LAMP, Value.KM_SINCE_CLEARED, Value.WARM_UPS, Value.BAROMETER, Value.FUEL_LEVEL, Value.OUTSIDE,
            Value.MINUTES_WITH_LAMP, Value.MINUTES_SINCE_CLEARED, Value.ETHANOL, Value.TORQUE_REFERENCE, Value.ODOMETER, Value.COOLANT, Value.OIL, Value.INTAKE_AIR);

    /** How often it asks what there is, in milliseconds. A car may have more to say later, some do as soon as the engine runs. */
    private static final long LIST = 10000;

    /** Only for the thread with the screen. */
    private final Map<Value, TextView> views = new EnumMap<>(Value.class);
    private LinearLayout card;
    private TextView volts, silent;

    LivePage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.live);
    }

    @Override
    boolean needsCar() {
        return true;
    }

    @Override
    void build() {
        Check check = session.check;
        if (check == null) return;
        card = Look.add(body, Look.card(at), 4);
        volts = row(at.getString(R.string.live_volts), Look.volts(at, check.volts), 0);
        for (Map.Entry<Value, Double> each : check.values.entrySet()) add(each.getKey(), Report.value(at, each.getKey(), each.getValue()));
        silent = Look.add(body, Look.quiet(at, at.getString(R.string.live_silent)), 14);
        silent.setVisibility(View.GONE);
    }

    /** Always in the same order, no matter when it comes. */
    private void add(Value value, String text) {
        int before = 1;
        for (Value other : views.keySet()) if (other.compareTo(value) < 0) before++;
        views.put(value, row(ValueWords.name(at, value), text, before));
    }

    private TextView row(String name, String value, int place) {
        LinearLayout pair = Look.pair(at, name, value);
        card.addView(pair, place);
        return (TextView) pair.getChildAt(1);
    }

    @Override
    void shown() {
        if (volts == null) return;
        Set<Value> known = EnumSet.noneOf(Value.class);
        known.addAll(views.keySet());
        session.take(elm -> {
            Set<Value> quiet = EnumSet.noneOf(Value.class);
            long listed = 0;
            for (int round = 0; !session.stopped(); round++) {
                Set<Value> more = EnumSet.noneOf(Value.class);
                if (listed == 0 || SystemClock.elapsedRealtime() - listed > LIST) {
                    more.addAll(Check.supported(elm));
                    more.removeAll(known);
                    known.addAll(more);
                    listed = SystemClock.elapsedRealtime();
                }
                double measured = elm.volts();
                boolean news = false;
                at.runOnUiThread(() -> volts.setText(Double.isNaN(measured) ? "–" : Look.volts(at, measured)));
                for (Value value : known) {
                    if (session.stopped()) return;
                    if (SLOW.contains(value) && round % 10 != 0 && !more.contains(value)) continue;
                    double read = Check.one(elm, value, known);
                    if (Double.isNaN(read)) quiet.add(value);
                    else quiet.remove(value);
                    news |= more.contains(value) && !Double.isNaN(read);
                    String text = Double.isNaN(read) ? "–" : Report.value(at, value, read);
                    at.runOnUiThread(() -> {
                        TextView view = views.get(value);
                        if (view == null) add(value, text);
                        else view.setText(text);
                    });
                }
                if (news) session.more();
                int hint = quiet.isEmpty() ? View.GONE : View.VISIBLE;
                at.runOnUiThread(() -> silent.setVisibility(hint));
                SystemClock.sleep(20);
            }
        });
    }

    @Override
    void hidden() {
        session.endTask();
    }
}
