package io.github.eugeniusz_gienek.autko;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import io.github.eugeniusz_gienek.autko.car.Brands;
import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.CodeList;
import io.github.eugeniusz_gienek.autko.car.Correction;
import io.github.eugeniusz_gienek.autko.car.Elm;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.Link;
import io.github.eugeniusz_gienek.autko.car.Log;
import io.github.eugeniusz_gienek.autko.car.PretendCar;
import io.github.eugeniusz_gienek.autko.car.Sockets;
import io.github.eugeniusz_gienek.autko.car.StartResult;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Everything between opening Autko and the answer: it finds the adapter, connects, waits for the ignition and looks at
 * the car, all by itself. Whatever goes wrong becomes a phase that the screen can explain, and it goes on trying.
 *
 * It lives as long as the app, so turning the phone doesn't interrupt anything.
 */
final class Session {
    enum Phase {
        IDLE,
        // Something has to be done on the phone first
        NO_BLUETOOTH, NEEDS_PERMISSION, BLUETOOTH_OFF, LOCATION_OFF,
        SEARCHING,
        /** Nothing yet, time for some advice. It goes on searching. */
        NOT_FOUND,
        /** Two adapters or more, and nobody knows which one. */
        CHOOSE,
        CONNECTING,
        /** Connecting didn't work. It goes on trying. */
        CANT_CONNECT,
        /** It's connected, but whatever that is, it isn't an adapter. */
        NO_ADAPTER,
        CHECKING,
        /** The adapter is fine and the car says nothing. It goes on asking. */
        NO_IGNITION,
        DONE
    }

    /** Something that needs the car for a while: live values, the starting test, a recording. */
    interface Task {
        void run(Elm elm) throws IOException;
    }

    interface Listener {
        void changed();
    }

    @SuppressLint("StaticFieldLeak") // The application's context, which stays anyway
    private static Session only;

    static synchronized Session get(Context context) {
        if (only == null) only = new Session(context.getApplicationContext());
        return only;
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler worker;
    private final Store store;
    final Log log = new Log();
    final Logs logs;
    private CodeList codes;
    private Sockets sockets;
    private Brands brands;

    volatile Phase phase = Phase.IDLE;
    volatile Check.Step step = Check.Step.BATTERY;
    volatile Check check;
    volatile List<Finding> findings = Collections.emptyList();
    /** The battery, as soon as it's known. */
    volatile double volts = Double.NaN;
    volatile String adapter = "";
    /** The one that it's connected to. */
    volatile String address;
    /** The adapter's volts have been compared with something better. */
    volatile boolean trusted;
    /** What has been added to the volts only because such adapters are usually wrong. Doesn't matter if it's trusted. */
    volatile double assumed;
    /** The newest starting test since Autko has been opened, a pretended one included. */
    volatile StartResult start;
    volatile List<Finder.Near> nearby = Collections.emptyList();
    /** Someone is running a Task. */
    volatile boolean taken;
    private volatile Finder.Near chosen;
    /** What somebody has picked from the list, until it has worked once. */
    private volatile String picked;
    /** After so long the search begins anew. Android quietly stops listening after some minutes. */
    static long searchAnew = 240000;
    private volatile boolean anew;
    private volatile Link link;
    /** One that isn't ready yet. Closing it ends the waiting. */
    private volatile Link opening;
    private Elm elm;
    /** Goes up when everything that's going on has to end. */
    private volatile int round;
    private volatile boolean stopTask;
    private Listener listener;
    private final Runnable leave = this::rest;
    private Link pretend;

    private Session(Context context) {
        this.context = context;
        store = new Store(context);
        logs = new Logs(context, log);
        HandlerThread thread = new HandlerThread("car");
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    void listen(Listener listener) {
        this.listener = listener;
        main.removeCallbacks(leave);
    }

    /**
     * Nobody looks at Autko any more. After a while the adapter gets its rest, and other apps can have it.
     *
     * When Android makes the activity anew, the old one may leave after the new one has come. That doesn't count.
     */
    void leave(Listener listener, boolean comesBack) {
        if (this.listener != listener) return;
        this.listener = null;
        // Nobody knows if there's a later
        logs.keep();
        if (!comesBack) main.postDelayed(leave, 20000);
    }

    private void set(Phase phase) {
        if (this.phase != phase) {
            log.note("– " + phase);
            logs.keep();
        }
        this.phase = phase;
        tell();
    }

    private void tell() {
        main.post(() -> {
            if (listener != null) listener.changed();
        });
    }

    boolean pretending() {
        return pretend != null;
    }

    PretendCar pretendCar() {
        return pretend instanceof PretendCar ? (PretendCar) pretend : null;
    }

    /** Uses a car that isn't there, or the real one again with null. */
    void pretend(Link car) {
        end();
        log.note(car == null ? "– the real car again" : "– an example");
        pretend = car;
        start();
    }

    /** The list of codes takes a moment to read, so it stays. */
    synchronized CodeList codes() {
        if (codes == null) {
            try {
                codes = new CodeList(context.getAssets().open("codes.tsv"));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return codes;
    }

    synchronized Sockets sockets() {
        try {
            if (sockets == null) sockets = new Sockets(context.getAssets().open("sockets.tsv"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return sockets;
    }

    synchronized Brands brands() {
        try {
            if (brands == null) brands = new Brands(context.getAssets().open("brands.tsv"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return brands;
    }

    Store store() {
        return store;
    }

    /** The starting test that belongs to a check, null if there's none. */
    StartResult start(Check check) {
        StartResult newest = start;
        // The newest one, if it belongs to this check. There may be other cars in between
        if (newest != null && Math.abs(newest.time - check.time) <= 12 * 3600 * 1000L && (newest.vin.isEmpty() || newest.vin.equals(check.vin))) return newest;
        return check.example ? null : store.start(check);
    }

    /** How bad it is altogether. A car that hardly starts isn't fine, even if it has no fault codes. */
    Level level(Check check, Level own) {
        StartResult test = start(check);
        return test != null && test.level().compareTo(own) > 0 ? test.level() : own;
    }

    // ---- From the outside

    /** Opened, or something has changed that it was waiting for. Doesn't disturb if it's busy already. */
    void start() {
        switch (phase) {
            case IDLE: case NO_BLUETOOTH: case NEEDS_PERMISSION: case BLUETOOTH_OFF: case LOCATION_OFF: case NO_ADAPTER:
                go();
                break;
            case DONE:
                // The answer stays for a while, for the mechanic or for a second look. Later on a new one is wanted
                Check known = check;
                if (!connected() && known != null && System.currentTimeMillis() - known.time > 30 * 60000) go();
                break;
            default:
        }
    }

    /** Somebody doesn't want to wait any longer. It's searching anyway, but now it says so again. */
    void searchAgain() {
        if (phase != Phase.NOT_FOUND && phase != Phase.CANT_CONNECT) {
            go();
            return;
        }
        anew = true;
        set(Phase.SEARCHING);
    }

    /** One more look at the car. */
    void again() {
        go();
    }

    private void go() {
        int mine = ++round;
        // Before anything else happens the screen shall say what's going on
        set(link != null ? Phase.CHECKING : Phase.SEARCHING);
        worker.post(() -> run(mine));
    }

    void choose(Finder.Near near) {
        chosen = near;
        picked = near.device.getAddress();
        if (phase != Phase.SEARCHING && phase != Phase.NOT_FOUND && phase != Phase.CHOOSE) {
            end();
            chosen = near;
            picked = near.device.getAddress();
            go();
        }
    }

    void forgetAdapter() {
        store.adapter(null, null, false);
        end();
        start();
    }

    boolean connected() {
        return link != null;
    }

    /** Lets go of the adapter, but the answer stays. */
    private void rest() {
        // Whoever opens Autko the next time wants to know about the real car
        if (pretending()) {
            pretend = null;
            end();
            return;
        }
        if (phase != Phase.DONE) {
            end();
            return;
        }
        boolean stillThere = connected();
        round++;
        stopTask = true;
        Link old = link;
        link = null;
        if (old != null) old.close();
        if (stillThere) Reminder.show(context);
        tell();
    }

    /** Somebody has pulled the adapter out, or the phone is too far away. */
    private void dropped(Link which) {
        main.post(() -> {
            // While it's asking something, it notices that anyway
            if (link != which || taken || phase != Phase.DONE) return;
            link = null;
            which.close();
            tell();
        });
    }

    /** Lets go of everything. */
    void end() {
        round++;
        stopTask = true;
        chosen = null;
        picked = null;
        Link old = link, half = opening;
        link = null;
        if (old != null) old.close();
        if (half != null) half.close();
        check = null;
        findings = Collections.emptyList();
        volts = Double.NaN;
        start = null;
        set(Phase.IDLE);
    }

    /** Does something with the car on the session's thread. Ends with endTask(), or when the connection is lost. */
    void take(Task task) {
        int mine = round;
        stopTask = false;
        taken = true;
        worker.post(() -> {
            try {
                if (mine == round && elm != null && link != null) task.run(elm);
            } catch (Elm.Silent e) {
                // The ignition went off. The next check notices it, too
                log.note("task: the car is silent");
            } catch (IOException e) {
                if (mine == round) lost(e);
            } finally {
                taken = false;
                logs.keep();
                tell();
            }
        });
    }

    /** If it's still asking the car for a sign of life, a task shouldn't have to wait for that. */
    void pauseForTask() {
        if (phase == Phase.NO_IGNITION) round++;
    }

    void endTask() {
        stopTask = true;
    }

    boolean stopped() {
        return stopTask;
    }

    // ---- On the session's thread

    /** Waits, but not if it has to end. */
    private void nap(int mine, long millis) {
        long end = SystemClock.elapsedRealtime() + millis;
        while (mine == round && SystemClock.elapsedRealtime() < end) SystemClock.sleep(50);
    }

    private void lost(IOException e) {
        log.note("lost: " + e.getMessage());
        Link old = link;
        link = null;
        if (old != null) old.close();
        int mine = round;
        main.post(() -> {
            if (mine != round) return;
            // There was an answer already: that doesn't get worse by a missing adapter
            if (phase == Phase.DONE) tell();
            else go();
        });
    }

    private void run(int mine) {
        if (mine != round) return;
        try {
            if (link == null) {
                Link found = pretend != null ? pretendLink(mine) : connect(mine);
                if (found == null || mine != round) {
                    if (found != null) found.close();
                    return;
                }
                link = found;
                adapter = found.name();
                elm = new Elm(found, log);
                double correction = store.correction(address);
                trusted = !Double.isNaN(correction);
                elm.correct(trusted ? correction : 0);
                set(Phase.CHECKING);
                elm.begin();
                assumed = pretending() ? 0 : store.assumed(address, Correction.assumed(adapter, elm.version()));
                if (!trusted) elm.correct(assumed);
            }
            look(mine);
        } catch (IOException e) {
            if (mine == round) {
                nap(mine, 700);
                if (mine == round) lost(e);
            }
        }
    }

    private Link pretendLink(int mine) {
        set(Phase.SEARCHING);
        SystemClock.sleep(900);
        address = null;
        return mine == round ? pretend : null;
    }

    private void look(int mine) throws IOException {
        set(Phase.CHECKING);
        Check.Progress progress = now -> {
            step = now;
            tell();
        };
        Check begun = Check.before(elm, progress);
        String about = address == null ? null : store.about(address);
        begun.adapter = adapter + (about == null || about.isEmpty() ? "" : ", " + about);
        begun.example = pretending();
        begun.trusted = trusted;
        begun.assumed = trusted ? 0 : assumed;
        volts = begun.volts;
        tell();
        while (mine == round) {
            try {
                Check done = Check.of(elm, begun, progress);
                if (mine != round) return;
                compare(done);
                sensible(done);
                findings = Judge.findings(done, codes());
                volts = done.volts;
                check = done;
                store.add(done, findings, pretending());
                set(Phase.DONE);
                return;
            } catch (Elm.Silent e) {
                if (mine != round) return;
                sensible(begun);
                volts = begun.volts;
                set(Phase.NO_IGNITION);
                nap(mine, 2500);
                if (mine != round) return;
                double fresh = elm.volts();
                if (!Double.isNaN(fresh)) begun.volts = volts = fresh;
                // No engine runs in a car that's asleep
                sensible(begun);
                volts = begun.volts;
                tell();
                // A check that got halfway starts from the beginning
                begun.codes.clear();
                begun.values.clear();
            }
        }
    }

    /** The car's computer measures the voltage, too. If the adapter is always too low, that comes out here. */
    private void compare(Check done) {
        if (store.byHand(address)) return;
        double learned = Correction.learned(done.offset);
        if (Double.isNaN(learned)) return;
        log.note("the car measures " + Math.round(done.offset * 100) / 100.0 + " V more, correction " + learned);
        done.volts += learned - elm.correction();
        elm.correct(learned);
        store.correction(address, learned, false);
        done.trusted = trusted = true;
        done.assumed = 0;
    }

    /** This adapter seems to measure better than others of its kind. */
    private void sensible(Check now) {
        double before = now.assumed;
        now.sensible();
        if (now.assumed == before) return;
        log.note("nothing to add for this one");
        assumed = now.assumed;
        elm.correct(assumed);
    }

    /** Somebody with a multimeter knows better. NaN: Autko finds out by itself again. */
    void correct(double volts) {
        store.correction(address, volts, !Double.isNaN(volts));
        trusted = !Double.isNaN(volts);
        Elm now = elm;
        if (now != null) now.correct(trusted ? volts : assumed);
    }

    static String[] permissions() {
        return Build.VERSION.SDK_INT >= 31
                ? new String[] {Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[] {Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean allowed() {
        for (String permission : permissions()) {
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    /** What's in the way on the phone, or null. */
    private Phase obstacle(BluetoothAdapter bluetooth) {
        if (bluetooth == null) return Phase.NO_BLUETOOTH;
        if (!allowed()) return Phase.NEEDS_PERMISSION;
        if (!bluetooth.isEnabled()) return Phase.BLUETOOTH_OFF;
        if (Build.VERSION.SDK_INT < 31) {
            // Until Android 11, searching with Bluetooth only works with the location switched on
            LocationManager location = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            boolean on = Build.VERSION.SDK_INT >= 28 ? location.isLocationEnabled()
                    : location.isProviderEnabled(LocationManager.GPS_PROVIDER) || location.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
            if (!on) return Phase.LOCATION_OFF;
        }
        return null;
    }

    private Link connect(int mine) {
        BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter bluetooth = manager == null ? null : manager.getAdapter();
        int failures = 0;
        boolean old = true;
        while (mine == round) {
            Phase obstacle = obstacle(bluetooth);
            if (obstacle != null) {
                set(obstacle);
                return null;
            }
            Finder.Near near = find(bluetooth, mine, failures > 0, old);
            if (near == null) {
                if (mine != round) return null;
                continue;
            }
            adapter = near.name;
            // An old one that's paired hasn't been found by that, it may be anywhere. So nothing gets promised
            if (failures == 0 && (!near.classic || chosen != null)) set(Phase.CONNECTING);
            log.note("connecting to \"" + near.name + "\"");
            Link open = null;
            try {
                if (near.classic) {
                    SppLink spp = new SppLink(near.device, near.name);
                    open = spp;
                    opening = spp;
                    spp.open(log);
                } else {
                    BleLink ble = new BleLink(context, near.device, near.name, log);
                    open = ble;
                    // So that end() can interrupt it
                    opening = ble;
                    // Only once, and marked before: if an adapter takes that badly, it won't happen again
                    String known = store.about(near.device.getAddress());
                    if (known == null) store.about(near.device.getAddress(), "");
                    ble.open(known == null);
                    if (known == null) store.about(near.device.getAddress(), ble.about());
                    else if (!known.isEmpty()) log.note("it's a " + known);
                    ble.whenLost(() -> dropped(ble));
                }
                address = near.device.getAddress();
                store.adapter(address, near.name, near.classic);
                picked = null;
                return open;
            } catch (BleLink.NoAdapter e) {
                open.close();
                chosen = null;
                if (mine == round) set(Phase.NO_ADAPTER);
                return null;
            } catch (IOException | SecurityException e) {
                log.note("not connected: " + e.getMessage());
                if (open != null) open.close();
                if (mine != round) return null;
                if (near.classic && chosen == null) {
                    // It's paired, but in another car maybe. Trying takes long, so not again and again
                    old = false;
                    continue;
                }
                // From now on it has to show itself again before anybody says that it's there
                chosen = null;
                failures++;
                if (failures >= 2) set(Phase.CANT_CONNECT);
                nap(mine, 1500);
            } finally {
                opening = null;
            }
        }
        return null;
    }

    /** Searches until there's something to connect to. Null if something came in between. */
    private Finder.Near find(BluetoothAdapter bluetooth, int mine, boolean quietly, boolean old) {
        if (!quietly) set(Phase.SEARCHING);
        Finder finder = new Finder(bluetooth, log);
        String known = picked != null ? picked : store.adapter();
        long start = SystemClock.elapsedRealtime(), searching = start;
        List<Finder.Near> paired;
        try {
            paired = old ? finder.paired() : new ArrayList<>();
            nap(mine, Finder.rest());
            if (mine != round) return null;
            finder.start();
            start = searching = SystemClock.elapsedRealtime();
        } catch (SecurityException e) {
            return null;
        }
        try {
            while (mine == round) {
                SystemClock.sleep(150);
                long now = SystemClock.elapsedRealtime();
                boolean again = anew;
                if (again) start = now;
                anew = false;
                long waited = now - start;
                List<Finder.Near> seen = finder.seen();
                List<Finder.Near> all = new ArrayList<>(seen);
                all.addAll(paired);
                if (all.size() != nearby.size()) {
                    nearby = all;
                    tell();
                } else {
                    nearby = all;
                }
                Finder.Near wanted = chosen;
                if (wanted != null) return wanted;
                List<Finder.Near> likely = new ArrayList<>();
                for (Finder.Near near : seen) {
                    if (now - near.heard > 2500) continue;
                    if (near.device.getAddress().equals(known)) return near;
                    if (near.likely) likely.add(near);
                }
                // The usual one has a head start
                if (!likely.isEmpty() && waited > (known == null ? 0 : 5000) && now - oldest(likely) > 1500) {
                    // Two cars next to each other: the own one is much closer
                    if (likely.size() == 1 || likely.get(0).strength - likely.get(1).strength > 15) return likely.get(0);
                    set(Phase.CHOOSE);
                }
                // An old one doesn't show itself, one has to try
                if (likely.isEmpty() && waited > 4000) {
                    for (Finder.Near near : paired) {
                        if (known == null ? paired.size() == 1 : (store.adapterClassic() || picked != null) && near.device.getAddress().equals(known)) return near;
                    }
                }
                // It didn't work, and now it's silent. So it's gone, and "found" would be wrong
                if ((phase == Phase.CONNECTING || phase == Phase.CANT_CONNECT) && waited > 3000 && likely.isEmpty()) {
                    set(Phase.SEARCHING);
                    start = now;
                }
                if (phase == Phase.SEARCHING && waited > 14000) set(Phase.NOT_FOUND);
                // Somebody may be looking for the adapter for long
                if ((again || now - searching > searchAnew) && Finder.rest() == 0) {
                    searching = now;
                    finder.stop();
                    finder.start();
                }
                if (waited % 3000 < 150 && obstacle(bluetooth) != null) return null;
                if (finder.error() != 0 && waited > 8000) return null;
            }
        } catch (SecurityException e) {
            log.note("no permission: " + e.getMessage());
        } finally {
            finder.stop();
        }
        return null;
    }

    private static long oldest(List<Finder.Near> all) {
        long oldest = Long.MAX_VALUE;
        for (Finder.Near near : all) oldest = Math.min(oldest, near.since);
        return oldest;
    }
}
