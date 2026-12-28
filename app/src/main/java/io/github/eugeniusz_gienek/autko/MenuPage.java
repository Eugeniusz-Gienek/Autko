package io.github.eugeniusz_gienek.autko;

import io.github.eugeniusz_gienek.autko.car.Judge;

/** Everything that one doesn't need every day. */
final class MenuPage extends Page {
    MenuPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.menu);
    }

    @Override
    void build() {
        entry(R.drawable.ic_history, R.string.history, at.getString(R.string.history_text), () -> at.open(new HistoryPage(at)));
        entry(R.drawable.ic_plug, R.string.socket, at.getString(R.string.socket_short), () -> at.open(new SocketAskPage(at)));
        entry(R.drawable.ic_road, R.string.road, at.getString(R.string.road_short), () -> {
            // Without a check from today the last one may still help somebody
            Store.Entry last = session.check == null ? session.store().last() : null;
            if (last == null) at.open(new RoadPage(at, session.check, session.findings));
            else at.open(new RoadPage(at, last.check, Judge.findings(last.check, session.codes())));
        });
        entry(R.drawable.ic_expert, R.string.experts, at.getString(R.string.experts_text), () -> at.open(new ExpertsPage(at)));
        String adapter = session.store().adapterName();
        entry(R.drawable.ic_bluetooth, R.string.adapter, adapter == null ? at.getString(R.string.adapter_none) : at.getString(R.string.adapter_text, adapter), () -> {
            session.forgetAdapter();
            at.open(new ChoosePage(at));
        });
        entry(R.drawable.ic_language, R.string.language, at.getString(LanguagePage.name(at.language())), () -> at.open(new LanguagePage(at)));
        entry(R.drawable.ic_car, R.string.try_without, at.getString(R.string.try_short), () -> at.open(new PretendPage(at)));
        entry(R.drawable.ic_about, R.string.about, at.getString(R.string.version, BuildConfig.VERSION_NAME), () -> at.open(new AboutPage(at)));
    }

    private void entry(int icon, int title, String below, Runnable what) {
        Look.add(body, Look.entry(at, icon, R.color.accent, at.getString(title), below, what), body.getChildCount() == 0 ? 4 : 10);
    }
}
