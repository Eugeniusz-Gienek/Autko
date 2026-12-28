package io.github.eugeniusz_gienek.autko;

import android.widget.LinearLayout;

/** One of the things that Autko can show. MainActivity puts a bar with a title and a way back above it. */
abstract class Page {
    final MainActivity at;
    final Session session;
    LinearLayout body;

    Page(MainActivity at) {
        this.at = at;
        session = Session.get(at);
    }

    abstract String title();

    abstract void build();

    /** There's news from the car. */
    void changed() {
    }

    /** On the screen, and nobody can see it any more. */
    void shown() {
    }

    void hidden() {
    }

    /** It makes no sense without a connected car. */
    boolean needsCar() {
        return false;
    }

    final void rebuild() {
        body.removeAllViews();
        build();
    }
}
