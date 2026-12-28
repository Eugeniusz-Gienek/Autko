package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartTest;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** What Autko remembers, on this phone only: which adapter it was, a few settings, and the earlier checks. */
final class Store {
    private static final int MOST = 200;

    /** An earlier check or starting test. */
    static final class Entry {
        long time;
        Level level = Level.FINE;
        double volts = Double.NaN;
        boolean running;
        final List<String> codes = new ArrayList<>();
        /** Set if it was a starting test. */
        StartTest.Grade grade;
        double lowest = Double.NaN;
        int tries;
        boolean started;
    }

    private final SharedPreferences settings;
    private final AtomicFile file;

    Store(Context context) {
        settings = context.getSharedPreferences("autko", Context.MODE_PRIVATE);
        file = new AtomicFile(new File(context.getFilesDir(), "checks.json"));
    }

    String adapter() {
        return settings.getString("adapter", null);
    }

    String adapterName() {
        return settings.getString("adapterName", null);
    }

    void adapter(String address, String name) {
        settings.edit().putString("adapter", address).putString("adapterName", name).apply();
    }

    /** Like "pl", or empty for the phone's own. Android 13 and newer keep that themselves. */
    static String language(Context context) {
        return context.getSharedPreferences("autko", Context.MODE_PRIVATE).getString("language", "");
    }

    static void language(Context context, String tag) {
        context.getSharedPreferences("autko", Context.MODE_PRIVATE).edit().putString("language", tag).commit();
    }

    /** Whether somebody has seen where the adapter belongs. */
    boolean welcomed() {
        return settings.getBoolean("welcomed", false);
    }

    void welcome() {
        settings.edit().putBoolean("welcomed", true).apply();
    }

    void add(Check check, List<Finding> findings, boolean pretending) {
        // A car that doesn't exist has no history
        if (pretending) return;
        Entry entry = new Entry();
        entry.time = check.time;
        entry.level = Judge.level(check, findings);
        entry.volts = check.volts;
        entry.running = check.running;
        for (Code code : check.codes) if (!entry.codes.contains(code.name)) entry.codes.add(code.name);
        add(entry);
    }

    void add(StartTest test, StartTest.Grade grade, boolean pretending) {
        if (pretending) return;
        Entry entry = new Entry();
        entry.time = System.currentTimeMillis();
        entry.grade = grade;
        entry.volts = test.rest();
        entry.lowest = test.lowest();
        entry.tries = test.attempts.size();
        entry.started = test.state() == StartTest.State.STARTED;
        entry.level = grade == StartTest.Grade.WEAK || grade == StartTest.Grade.VERY_WEAK || !entry.started ? Level.SOON
                : grade == StartTest.Grade.FAIR || entry.tries > 1 ? Level.LATER : Level.FINE;
        add(entry);
    }

    private synchronized void add(Entry entry) {
        List<Entry> all = entries();
        all.add(0, entry);
        while (all.size() > MOST) all.remove(all.size() - 1);
        try {
            JSONArray list = new JSONArray();
            for (Entry each : all) {
                JSONObject one = new JSONObject();
                one.put("time", each.time).put("level", each.level.name()).put("running", each.running);
                if (!Double.isNaN(each.volts)) one.put("volts", each.volts);
                if (!each.codes.isEmpty()) one.put("codes", new JSONArray(each.codes));
                if (each.grade != null) {
                    one.put("grade", each.grade.name()).put("tries", each.tries).put("started", each.started);
                    if (!Double.isNaN(each.lowest)) one.put("lowest", each.lowest);
                }
                list.put(one);
            }
            FileOutputStream out = file.startWrite();
            try {
                out.write(list.toString().getBytes(StandardCharsets.UTF_8));
                file.finishWrite(out);
            } catch (IOException e) {
                file.failWrite(out);
            }
        } catch (JSONException | IOException e) {
            // A full phone. The check itself doesn't need it
        }
    }

    /** The newest first. */
    synchronized List<Entry> entries() {
        List<Entry> all = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.getJSONObject(i);
                Entry entry = new Entry();
                entry.time = one.getLong("time");
                entry.level = Level.valueOf(one.getString("level"));
                entry.running = one.optBoolean("running");
                entry.volts = one.optDouble("volts");
                JSONArray codes = one.optJSONArray("codes");
                for (int n = 0; codes != null && n < codes.length(); n++) entry.codes.add(codes.getString(n));
                if (one.has("grade")) {
                    entry.grade = StartTest.Grade.valueOf(one.getString("grade"));
                    entry.lowest = one.optDouble("lowest");
                    entry.tries = one.optInt("tries");
                    entry.started = one.optBoolean("started");
                }
                all.add(entry);
            }
        } catch (IOException | JSONException | IllegalArgumentException e) {
            // None yet
        }
        return all;
    }

    synchronized void forgetEntries() {
        file.delete();
    }
}
