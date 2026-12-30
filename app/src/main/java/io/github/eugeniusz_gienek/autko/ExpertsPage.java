package io.github.eugeniusz_gienek.autko;

import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Recording;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** For those who want to see everything. */
final class ExpertsPage extends Page {
    ExpertsPage(MainActivity at) {
        super(at);
    }

    @Override
    String title() {
        return at.getString(R.string.experts);
    }

    @Override
    void build() {
        boolean car = session.phase == Session.Phase.DONE && session.connected();
        if (!car) Look.add(body, Look.quiet(at, at.getString(R.string.experts_no_car)), 4);
        // The one that's connected, or the last one
        Store.Entry last = session.store().last();
        Check which = session.check != null ? session.check : session.pretending() || last == null ? null : last.check;
        Look.add(body, Look.entry(at, R.drawable.ic_graph, R.color.accent, at.getString(R.string.over), at.getString(R.string.over_text), () -> at.open(new OverPage(at, which))), car ? 4 : 14);
        if (car) {
            Look.add(body, Look.entry(at, R.drawable.ic_expert, R.color.accent, at.getString(R.string.live), at.getString(R.string.live_text), () -> at.open(new LivePage(at))), 10);
            Look.add(body, Look.entry(at, R.drawable.ic_report, R.color.accent, at.getString(R.string.report_title), at.getString(R.string.report_expert), () -> at.open(new ReportPage(at, session.check, session.findings))), 10);
            Look.add(body, Look.entry(at, R.drawable.ic_record, R.color.accent, at.getString(R.string.record), at.getString(R.string.record_text), () -> at.open(new RecordPage(at))), 10);
        }
        if (session.connected() && !session.pretending() && (car || session.phase == Session.Phase.NO_IGNITION)) {
            Look.add(body, Look.entry(at, R.drawable.ic_battery, R.color.accent, at.getString(R.string.adjust), at.getString(R.string.adjust_short), () -> at.open(new VoltagePage(at))), 10);
        }
        Look.add(body, Look.entry(at, R.drawable.ic_open, R.color.accent, at.getString(R.string.replay), at.getString(R.string.replay_text), () -> at.openFile(this::replay)), 10);
        Look.add(body, Look.entry(at, R.drawable.ic_history, R.color.accent, at.getString(R.string.log), at.getString(R.string.log_text), this::shareLog), 10);
    }

    private void shareLog() {
        String text = "Autko " + BuildConfig.VERSION_NAME + ", Android " + android.os.Build.VERSION.RELEASE + ", " + android.os.Build.MANUFACTURER + " "
                + android.os.Build.MODEL + "\n\n" + session.logs.text();
        Uri file = Shared.put(at, "autko-log.txt", text);
        if (file != null) at.go(Shared.send(at, file));
    }

    private void replay(Uri uri) {
        try (InputStream in = at.getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            // A recording is far below that, so whatever is bigger isn't one
            for (int n; in != null && all.size() < 4_000_000 && (n = in.read(buffer)) > 0; ) all.write(buffer, 0, n);
            session.pretend(new Recording(new String(all.toByteArray(), StandardCharsets.UTF_8)));
            at.home();
        } catch (IOException | RuntimeException e) {
            Toast.makeText(at, R.string.replay_wrong, Toast.LENGTH_LONG).show();
        }
    }
}
