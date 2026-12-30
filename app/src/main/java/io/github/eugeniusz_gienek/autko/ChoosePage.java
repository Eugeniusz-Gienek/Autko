package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.widget.LinearLayout;

/** Everything with Bluetooth nearby, for adapters with a name that Autko doesn't know. */
final class ChoosePage extends Page {
    private LinearLayout list;
    private String showing = "";

    ChoosePage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.choose_list);
    }

    @Override
    void build() {
        Look.add(body, Look.body(at, at.getString(R.string.choose_list_text)), 6);
        list = Look.add(body, Look.column(at), 6);
        showing = "";
        changed();
    }

    @Override
    void shown() {
        session.choosing(true);
        changed();
    }

    @Override
    void hidden() {
        session.choosing(false);
    }

    @Override
    void changed() {
        if (list == null) return;
        StringBuilder now = new StringBuilder();
        for (Finder.Near near : session.nearby) now.append(near.name).append('\n');
        if (session.nearby.isEmpty()) now.append('-');
        if (now.toString().equals(showing)) return;
        showing = now.toString();
        list.removeAllViews();
        for (Finder.Near near : session.nearby) {
            Look.add(list, Look.entry(at, near.likely ? R.drawable.ic_plug : R.drawable.ic_bluetooth, near.likely ? R.color.accent : R.color.quiet,
                    name(at, session, near), below(at, session, near), () -> {
                        session.choose(near);
                        at.home();
                    }), 12);
        }
        if (session.nearby.isEmpty()) Look.add(list, Look.quiet(at, at.getString(R.string.choose_nothing)), 16);
    }

    /** The car says more than the adapter: two of them may have the same name. */
    static String name(Context c, Session session, Finder.Near near) {
        String vin = session.store().visits(near.device.getAddress());
        return vin.isEmpty() ? near.name : Cars.label(c, session, vin);
    }

    static String below(Context c, Session session, Finder.Near near) {
        String address = near.device.getAddress();
        boolean twice = false;
        for (Finder.Near other : session.nearby) twice |= other.name.equals(near.name) && !other.device.getAddress().equals(address);
        String name = session.store().visits(address).isEmpty() ? "" : near.name;
        // The end of the address is on some of them, and at least it's always the same
        if (twice) name = (name.isEmpty() ? "" : name + " ") + "…" + address.substring(Math.max(0, address.length() - 5));
        return (name.isEmpty() ? "" : name + "\n") + strength(c, near);
    }

    private static String strength(Context c, Finder.Near near) {
        if (near.classic) return c.getString(R.string.near_paired);
        return c.getString(near.strength > -65 ? R.string.near_close : near.strength > -82 ? R.string.near_some : R.string.near_far);
    }
}
