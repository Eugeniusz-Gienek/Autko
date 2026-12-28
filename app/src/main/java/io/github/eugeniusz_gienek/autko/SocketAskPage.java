package io.github.eugeniusz_gienek.autko;

import io.github.eugeniusz_gienek.autko.car.Sockets;

import java.util.List;

/** Which car is it? Brand, model and year, one after the other. "I don't know" is always the first answer, and Back goes one step back. */
final class SocketAskPage extends Page {
    private final String brand, model;

    SocketAskPage(MainActivity at) {
        this(at, null, null);
    }

    private SocketAskPage(MainActivity at, String brand, String model) {
        super(at);
        this.brand = brand;
        this.model = model;
    }

    @Override
    String title() {
        return brand == null ? at.getString(R.string.socket) : model == null ? brand : brand + " " + model;
    }

    @Override
    void build() {
        Sockets sockets = session.sockets();
        Look.add(body, Look.bold(at, at.getString(brand == null ? R.string.socket_brand : model == null ? R.string.socket_model : R.string.socket_year), 24), 6);
        if (brand == null) Look.add(body, Look.body(at, at.getString(R.string.socket_brand_text)), 8);
        Look.add(body, Look.entry(at, R.drawable.ic_about, R.color.accent, at.getString(R.string.dont_know),
                at.getString(brand == null ? R.string.dont_know_brand : R.string.dont_know_model), () -> at.open(new SocketPage(at, brand, model, null))), 18);
        if (brand == null) {
            for (String each : sockets.brands()) {
                answer(each, () -> at.open(sockets.models(each).isEmpty() ? new SocketPage(at, each, null, null) : new SocketAskPage(at, each, null)));
            }
        } else if (model == null) {
            for (String each : sockets.models(brand)) {
                List<Sockets.Model> years = sockets.years(brand, each);
                answer(each, () -> at.open(years.size() == 1 ? new SocketPage(at, brand, each, years.get(0)) : new SocketAskPage(at, brand, each)));
            }
        } else {
            for (Sockets.Model each : sockets.years(brand, model)) answer(years(at, each), () -> at.open(new SocketPage(at, brand, model, each)));
        }
    }

    private void answer(String what, Runnable then) {
        Look.add(body, Look.entry(at, 0, 0, what, null, then), 8);
    }

    static String years(MainActivity at, Sockets.Model model) {
        if (model.to == 0) return at.getString(R.string.years_from, String.valueOf(model.from));
        if (model.to == model.from) return at.getString(R.string.years_about, String.valueOf(model.from));
        return model.from + "–" + model.to;
    }
}
