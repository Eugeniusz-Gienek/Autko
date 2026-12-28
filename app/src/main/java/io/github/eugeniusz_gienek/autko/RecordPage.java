package io.github.eugeniusz_gienek.autko;

import android.net.Uri;
import android.os.Build;
import android.widget.ProgressBar;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Recording;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Writes down how a real car talks, so that Autko can be tried with it later. */
final class RecordPage extends Page {
    private String file = "";
    private boolean running;
    private ProgressBar progress;
    private TextView words;

    RecordPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.record);
    }

    @Override
    boolean needsCar() {
        return true;
    }

    @Override
    void build() {
        Look.add(body, Look.body(at, at.getString(R.string.record_intro)), 6);
        Look.add(body, Look.quiet(at, at.getString(R.string.record_private)), 12);
        if (running) {
            words = Look.add(body, Look.body(at, at.getString(R.string.record_running)), 22);
            progress = Look.add(body, new ProgressBar(at, null, android.R.attr.progressBarStyleHorizontal), 12);
        } else if (file.isEmpty()) {
            Look.add(body, Look.button(at, R.string.record_start, true, this::begin), 22);
        } else {
            Look.add(body, Look.bold(at, at.getString(R.string.record_ready), 20), 22);
            Look.add(body, Look.button(at, R.string.share, true, this::share), 14);
            Look.add(body, Look.button(at, R.string.record_again, false, this::begin), 12);
        }
    }

    private void begin() {
        running = true;
        file = "";
        rebuild();
        Check check = session.check;
        String about = "Autko " + BuildConfig.VERSION_NAME + ", " + session.adapter + ", " + (check == null ? "" : check.protocol + (check.running ? ", engine running" : ", engine off"))
                + ", Android " + Build.VERSION.RELEASE;
        session.take(elm -> {
            try {
                String recorded = Recording.record(elm, about, (done, of) -> {
                    at.runOnUiThread(() -> {
                        if (progress == null) return;
                        progress.setMax(of);
                        progress.setProgress(done);
                    });
                    return !session.stopped();
                });
                file = recorded;
            } finally {
                running = false;
                at.runOnUiThread(() -> {
                    progress = null;
                    if (body.isAttachedToWindow()) rebuild();
                });
            }
        });
    }

    private void share() {
        String name = "autko-car-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".txt";
        Uri uri = Shared.put(at, name, file);
        if (uri != null) at.go(Shared.send(at, uri));
    }

    @Override
    void hidden() {
        session.endTask();
    }
}
