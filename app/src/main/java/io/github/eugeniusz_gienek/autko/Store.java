package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Value;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What Autko remembers, on this phone only: which adapter it was, a few settings, and the earlier checks. */
final class Store {
    private static final int MOST = 150;

    /** An earlier check or an earlier starting test: one of the two is null. */
    static final class Entry {
        final long time;
        final Level level;
        final Check check;
        final StartResult start;

        Entry(Check check, Level level) {
            this.check = check;
            this.level = level;
            time = check.time;
            start = null;
        }

        Entry(StartResult start) {
            this.start = start;
            level = start.level();
            time = start.time;
            check = null;
        }
    }

    private final SharedPreferences settings;
    private final AtomicFile file;
    private List<Entry> entries;

    Store(Context context) {
        settings = context.getSharedPreferences("autko", Context.MODE_PRIVATE);
        file = new AtomicFile(new File(context.getFilesDir(), "checks.json"));
        if (!settings.contains("usual")) older();
    }

    /** Up to 0.3.2 it was 0.9 V. Whoever has compared their adapter with that already doesn't get other numbers by an update. */
    private void older() {
        SharedPreferences.Editor edit = settings.edit().putInt("usual", 1);
        if (adapter() != null) edit.putFloat("assumed " + adapter(), 0.9f);
        for (String key : settings.getAll().keySet()) if (key.startsWith("about ")) edit.putFloat("assumed " + key.substring(6), 0.9f);
        edit.apply();
    }

    // ---- Settings

    String adapter() {
        return settings.getString("adapter", null);
    }

    String adapterName() {
        return settings.getString("adapterName", null);
    }

    /** Whether it's an older one that has to be paired. */
    boolean adapterClassic() {
        return settings.getBoolean("adapterClassic", false);
    }

    void adapter(String address, String name, boolean classic) {
        settings.edit().putString("adapter", address).putString("adapterName", name).putBoolean("adapterClassic", classic).apply();
    }

    /** What the adapter says about itself, like its model. Null if it hasn't been asked yet, empty if it doesn't say anything. */
    String about(String address) {
        return settings.getString("about " + address, null);
    }

    void about(String address, String about) {
        settings.edit().putString("about " + address, about).apply();
    }

    /** All adapters that have ever been connected. */
    Set<String> adapters() {
        Set<String> all = new HashSet<>();
        if (adapter() != null) all.add(adapter());
        for (String key : settings.getAll().keySet()) if (key.startsWith("about ") || key.startsWith("visits ")) all.add(key.substring(key.indexOf(' ') + 1));
        return all;
    }

    /** In which car it was the last time, empty if nobody knows. */
    String visits(String address) {
        return settings.getString("visits " + address, "");
    }

    void visits(String address, String vin) {
        if (address == null || vin.equals(visits(address))) return;
        if (vin.isEmpty()) settings.edit().remove("visits " + address).apply();
        else settings.edit().putString("visits " + address, vin).apply();
    }

    /** What has to be added to this adapter's volts, NaN if nobody has compared it yet. */
    double correction(String address) {
        return address == null ? Double.NaN : settings.getFloat("correction " + address, Float.NaN);
    }

    /** What to add as long as nobody has compared it. It stays as it was the first time, whatever is usual in a later version. */
    double assumed(String address, double usual) {
        if (address == null || usual == 0) return usual;
        float known = settings.getFloat("assumed " + address, Float.NaN);
        if (!Float.isNaN(known)) return Math.round(known * 20) / 20.0;
        settings.edit().putFloat("assumed " + address, (float) usual).apply();
        return usual;
    }

    /** Whether somebody has set it by hand. Then Autko doesn't know better. */
    boolean byHand(String address) {
        return address != null && settings.getBoolean("by hand " + address, false);
    }

    void correction(String address, double volts, boolean byHand) {
        if (address == null) return;
        SharedPreferences.Editor edit = settings.edit().putBoolean("by hand " + address, byHand);
        if (Double.isNaN(volts)) edit.remove("correction " + address);
        else edit.putFloat("correction " + address, (float) volts);
        edit.apply();
    }

    /** Like "pl", or empty for the phone's own. Android 13 and newer keep that themselves. */
    static String language(Context context) {
        return context.getSharedPreferences("autko", Context.MODE_PRIVATE).getString("language", "");
    }

    static void language(Context context, String tag) {
        context.getSharedPreferences("autko", Context.MODE_PRIVATE).edit().putString("language", tag).commit();
    }

    /** The mechanic's language, empty for the same as everything else. */
    String reportLanguage() {
        return settings.getString("reportLanguage", "");
    }

    void reportLanguage(String tag) {
        settings.edit().putString("reportLanguage", tag).apply();
    }

    /** The number of the roadside assistance, often from the insurance. */
    String assistance() {
        return settings.getString("assistance", "");
    }

    void assistance(String number) {
        settings.edit().putString("assistance", number).apply();
    }

    /** Somebody has said that no reminder is needed. */
    boolean noReminder() {
        return settings.getBoolean("noReminder", false);
    }

    void noReminder(boolean no) {
        settings.edit().putBoolean("noReminder", no).apply();
    }

    /** Whether Autko writes down how the car is doing while it drives. */
    boolean remembers() {
        return !settings.getBoolean("noDrives", false);
    }

    void remembers(boolean yes) {
        settings.edit().putBoolean("noDrives", !yes).apply();
    }

    /** Whether the steering wheel is on the right, null if nobody has said so. */
    Boolean wheelRight() {
        return settings.contains("wheelRight") ? settings.getBoolean("wheelRight", false) : null;
    }

    void wheelRight(boolean right) {
        settings.edit().putBoolean("wheelRight", right).apply();
    }

    // ---- Cars

    /** What somebody calls the car with this vehicle number, or empty. */
    String carName(String vin) {
        return settings.getString("car " + vin, "");
    }

    void carName(String vin, String name) {
        if (name.isEmpty()) settings.edit().remove("car " + vin).apply();
        else settings.edit().putString("car " + vin, name).apply();
    }

    /** The vehicle numbers of all that have been checked, the last one first. Empty for those that don't tell. */
    List<String> cars() {
        Set<String> cars = new LinkedHashSet<>();
        for (Entry entry : entries()) cars.add(vin(entry));
        return new ArrayList<>(cars);
    }

    /** One car's checks and starting tests, the newest first. */
    List<Entry> entries(String vin) {
        List<Entry> some = new ArrayList<>();
        for (Entry entry : entries()) if (vin(entry).equals(vin)) some.add(entry);
        return some;
    }

    /** A starting test may have been before the car has said anything. Then the closest check knows which one it was. */
    private String vin(Entry entry) {
        if (entry.check != null) return entry.check.vin;
        if (!entry.start.vin.isEmpty()) return entry.start.vin;
        Entry closest = null;
        for (Entry each : entries()) {
            if (each.check == null || Math.abs(each.time - entry.time) > 12 * 3600 * 1000L) continue;
            if (closest == null || Math.abs(each.time - entry.time) < Math.abs(closest.time - entry.time)) closest = each;
        }
        return closest == null ? "" : closest.check.vin;
    }

    // ---- Earlier checks

    void add(Check check, List<Finding> findings, boolean pretending) {
        // A car that doesn't exist has no history
        if (!pretending) add(new Entry(check, Judge.level(check, findings)));
    }

    void add(StartResult start, boolean pretending) {
        if (!pretending) add(new Entry(start));
    }

    private synchronized void add(Entry entry) {
        List<Entry> all = new ArrayList<>(entries());
        all.add(0, entry);
        while (all.size() > MOST) all.remove(all.size() - 1);
        save(all);
    }

    private synchronized void save(List<Entry> all) {
        entries = all;
        try {
            JSONArray list = new JSONArray();
            for (Entry each : all) list.put(each.check != null ? write(each.check, each.level) : write(each.start));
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
        if (entries == null) entries = read();
        return entries;
    }

    /** The newest check, null if there's none. */
    Entry last() {
        for (Entry entry : entries()) if (entry.check != null) return entry;
        return null;
    }

    /** This car's newest check, null if there's none. */
    Entry last(String vin) {
        for (Entry entry : entries()) if (entry.check != null && entry.check.vin.equals(vin)) return entry;
        return null;
    }

    /** This car's newest starting test, null if there's none. */
    StartResult lastStart(String vin) {
        for (Entry entry : entries()) if (entry.start != null && vin(entry).equals(vin)) return entry.start;
        return null;
    }

    /** The starting test that belongs to a check: this car's closest one within half a day. */
    StartResult start(Check check) {
        StartResult closest = null;
        for (Entry entry : entries()) {
            if (entry.start == null || Math.abs(entry.time - check.time) > 12 * 3600 * 1000L || !vin(entry).equals(check.vin)) continue;
            if (closest == null || Math.abs(entry.time - check.time) < Math.abs(closest.time - check.time)) closest = entry.start;
        }
        return closest;
    }

    synchronized void forgetEntries() {
        SharedPreferences.Editor edit = settings.edit();
        for (String vin : cars()) edit.remove("car " + vin);
        for (String address : adapters()) edit.remove("visits " + address);
        edit.apply();
        entries = new ArrayList<>();
        file.delete();
    }

    /** Only one car's. */
    synchronized void forgetEntries(String vin) {
        List<Entry> gone = entries(vin), all = new ArrayList<>(entries());
        for (String address : adapters()) if (visits(address).equals(vin)) visits(address, "");
        all.removeAll(gone);
        carName(vin, "");
        save(all);
    }

    private List<Entry> read() {
        List<Entry> all = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < list.length(); i++) {
                try {
                    all.add(read(list.getJSONObject(i)));
                } catch (JSONException | IllegalArgumentException e) {
                    // From another version. The rest may be fine
                }
            }
        } catch (IOException | JSONException e) {
            // None yet
        }
        return all;
    }

    private static void put(JSONObject one, String name, double value) throws JSONException {
        if (!Double.isNaN(value) && !Double.isInfinite(value)) one.put(name, value);
    }

    private static JSONObject write(StartResult start) throws JSONException {
        JSONObject one = new JSONObject().put("time", start.time).put("grade", start.grade.name()).put("tries", start.tries).put("started", start.started).put("vin", start.vin);
        if (start.about) one.put("about", true).put("doubt", start.doubt);
        put(one, "volts", start.rest);
        put(one, "lowest", start.lowest);
        put(one, "deepest", start.deepest);
        JSONArray curve = new JSONArray();
        for (double[] point : start.curve) curve.put(Math.round(point[0] * 100)).put(Math.round(point[1] * 100));
        if (curve.length() > 0) one.put("curve", curve);
        put(one, "after", start.after);
        put(one, "longest", start.longest);
        return one;
    }

    private static JSONObject write(Check check, Level level) throws JSONException {
        JSONObject one = new JSONObject().put("time", check.time).put("level", level.name()).put("running", check.running).put("trusted", check.trusted)
                .put("lamp", check.lamp).put("adapter", check.adapter).put("version", check.version).put("protocol", check.protocol).put("vin", check.vin);
        put(one, "volts", check.volts);
        if (check.assumed != 0) one.put("assumed", check.assumed);
        JSONArray codes = new JSONArray();
        for (Code code : check.codes) codes.put(code.name + " " + code.kind + " " + code.from);
        one.put("codes", codes).put("values", write(check.values));
        if (!check.frozen.isEmpty()) one.put("frozenCode", check.frozenCode).put("frozen", write(check.frozen));
        JSONObject monitors = new JSONObject();
        for (Map.Entry<Check.Monitor, Boolean> each : check.monitors.entrySet()) monitors.put(each.getKey().name(), each.getValue());
        return one.put("monitors", monitors);
    }

    private static JSONObject write(Map<Value, Double> values) throws JSONException {
        JSONObject all = new JSONObject();
        for (Map.Entry<Value, Double> each : values.entrySet()) put(all, each.getKey().name(), each.getValue());
        return all;
    }

    private static void read(JSONObject from, Map<Value, Double> into) throws JSONException {
        if (from == null) return;
        for (Iterator<String> names = from.keys(); names.hasNext(); ) {
            String name = names.next();
            into.put(Value.valueOf(name), from.getDouble(name));
        }
    }

    private static Entry read(JSONObject one) throws JSONException {
        if (one.has("grade")) {
            StartResult start = new StartResult();
            start.time = one.getLong("time");
            start.grade = StartTest.Grade.valueOf(one.getString("grade"));
            start.rest = one.optDouble("volts");
            start.lowest = one.optDouble("lowest");
            start.deepest = one.optDouble("deepest");
            start.after = one.optDouble("after");
            start.longest = one.optDouble("longest", 0);
            start.tries = one.optInt("tries");
            start.started = one.optBoolean("started");
            start.vin = one.optString("vin");
            start.about = one.optBoolean("about");
            start.doubt = one.optDouble("doubt", 0);
            JSONArray curve = one.optJSONArray("curve");
            for (int i = 0; curve != null && i + 1 < curve.length(); i += 2) start.curve.add(new double[] {curve.getInt(i) / 100.0, curve.getInt(i + 1) / 100.0});
            if (!one.has("deepest") && start.tries > 0) {
                // Autko 0.3.2 and older measured the first moment. If even that was high enough, it's fine. Otherwise it says nothing
                start.deepest = start.lowest;
                start.longest = 0;
                if (start.grade != StartTest.Grade.STRONG && start.grade != StartTest.Grade.FAIR) {
                    start.grade = StartTest.Grade.OLD;
                    start.lowest = Double.NaN;
                }
            }
            return new Entry(start);
        }
        Check check = new Check();
        check.time = one.getLong("time");
        check.running = one.optBoolean("running");
        check.trusted = one.optBoolean("trusted");
        check.assumed = one.optDouble("assumed", 0);
        check.lamp = one.optBoolean("lamp");
        check.volts = one.optDouble("volts");
        check.adapter = one.optString("adapter");
        check.version = one.optString("version");
        check.protocol = one.optString("protocol");
        check.vin = one.optString("vin");
        check.frozenCode = one.optString("frozenCode");
        JSONArray codes = one.optJSONArray("codes");
        for (int i = 0; codes != null && i < codes.length(); i++) {
            // 0.1.0 only wrote down the names
            String[] code = codes.getString(i).split(" ");
            check.codes.add(new Code(code[0], code.length > 1 ? Code.Kind.valueOf(code[1]) : Code.Kind.STORED, code.length > 2 ? code[2] : ""));
        }
        read(one.optJSONObject("values"), check.values);
        read(one.optJSONObject("frozen"), check.frozen);
        JSONObject monitors = one.optJSONObject("monitors");
        if (monitors != null) {
            for (Iterator<String> names = monitors.keys(); names.hasNext(); ) {
                String name = names.next();
                check.monitors.put(Check.Monitor.valueOf(name), monitors.getBoolean(name));
            }
        }
        return new Entry(check, Level.valueOf(one.getString("level")));
    }
}
