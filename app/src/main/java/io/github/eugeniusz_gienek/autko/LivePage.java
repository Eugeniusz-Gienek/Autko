package io.github.eugeniusz_gienek.autko;

import android.os.SystemClock;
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

    private final Map<Value, TextView> views = new EnumMap<>(Value.class);
    private TextView volts;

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
        LinearLayout card = Look.add(body, Look.card(at), 4);
        volts = row(card, at.getString(R.string.live_volts), Look.volts(at, check.volts));
        for (Map.Entry<Value, Double> each : check.values.entrySet()) {
            String[] row = Report.row(at, each.getKey(), each.getValue());
            views.put(each.getKey(), row(card, row[0], row[1]));
        }
    }

    private TextView row(LinearLayout card, String name, String value) {
        LinearLayout pair = Look.pair(at, name, value);
        card.addView(pair);
        return (TextView) pair.getChildAt(1);
    }

    @Override
    void shown() {
        if (views.isEmpty()) return;
        session.take(elm -> {
            for (int round = 0; !session.stopped(); round++) {
                double measured = elm.volts();
                at.runOnUiThread(() -> volts.setText(Double.isNaN(measured) ? "–" : Look.volts(at, measured)));
                for (Value value : views.keySet()) {
                    if (session.stopped()) return;
                    if (SLOW.contains(value) && round % 10 != 0) continue;
                    double read = Check.one(elm, value, views.keySet());
                    TextView view = views.get(value);
                    at.runOnUiThread(() -> view.setText(Double.isNaN(read) ? "–" : Report.value(at, value, read)));
                }
                SystemClock.sleep(20);
            }
        });
    }

    @Override
    void hidden() {
        session.endTask();
    }
}
