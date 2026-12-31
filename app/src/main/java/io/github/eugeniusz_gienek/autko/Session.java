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

import io.github.eugeniusz_gienek.autko.car.Battery;
import io.github.eugeniusz_gienek.autko.car.Brands;
import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.CodeList;
import io.github.eugeniusz_gienek.autko.car.Correction;
import io.github.eugeniusz_gienek.autko.car.Drive;
import io.github.eugeniusz_gienek.autko.car.Drives;
import io.github.eugeniusz_gienek.autko.car.Elm;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.Link;
import io.github.eugeniusz_gienek.autko.car.Log;
import io.github.eugeniusz_gienek.autko.car.Lookout;
import io.github.eugeniusz_gienek.autko.car.Pick;
import io.github.eugeniusz_gienek.autko.car.PretendCar;
import io.github.eugeniusz_gienek.autko.car.PretendPast;
import io.github.eugeniusz_gienek.autko.car.Sockets;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Trend;
import io.github.eugeniusz_gienek.autko.car.Value;
import io.github.eugeniusz_gienek.autko.car.Watch;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything between opening Autko and the answer: it finds the adapter, connects, waits for the ignition and looks at
 * the car, all by itself. Whatever goes wrong becomes a phase that the screen can explain, and it goes on trying.
 *
 * After that it stays with the car, see Watch, also when nobody looks at Autko: StayService keeps Android from ending it.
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
    final Drives drives;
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
    /** The list of adapters is on the screen. */
    private volatile boolean choosing;
    private volatile Link link;
    /** One that isn't ready yet. Closing it ends the waiting. */
    private volatile Link opening;
    private Elm elm;
    /** Goes up when everything that's going on has to end. */
    private volatile int round;
    private volatile boolean stopTask;
    private volatile Listener listener;
    /** The one that it's connected to, for finding back to it. */
    private volatile Finder.Near mate;
    /** With the engine off and nobody looking, the adapter gets its rest after so long. */
    static long patience = 15 * 60000;
    /** How long it tries to find back to an adapter. Longer than any traffic light, and than starting an engine. */
    static long comingBack = 150000;
    /** When somebody has looked at Autko, and when the engine ran. */
    private volatile long seen, ran;
    /** When the car has said something the last time, for people. */
    volatile long heard;
    /** Goes up with every answer that isn't the same as before. The numbers in it change all the time, and that doesn't count. */
    volatile int answer;
    private String answered = "";
    private final Lookout lookout = new Lookout();
    /** The drive is over and the car's computers are asleep. */
    private boolean asleep;
    /** The engine runs right now, as far as anybody knows. */
    volatile boolean driving;
    /** What the last seconds were like, for the notification. */
    volatile double coolant = Double.NaN;
    private volatile double carVolts = Double.NaN;
    private int hot, rows;
    /** "The adapter is still in the car" is on the screen already. */
    private volatile boolean reminded;
    private final Runnable leave = this::rest;
    private Link pretend;

    private Session(Context context) {
        this.context = context;
        store = new Store(context);
        logs = new Logs(context, log);
        drives = new Drives(new File(context.getFilesDir(), "drives"));
        HandlerThread thread = new HandlerThread("car");
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    void listen(Listener listener) {
        this.listener = listener;
        reminded = false;
        main.removeCallbacks(leave);
        // It may have been about to let go
        int mine = round;
        if (phase == Phase.DONE && connected()) worker.post(() -> stay(mine));
    }

    /**
     * Nobody looks at Autko any more. As long as the engine runs, it stays with the car anyway. Otherwise the adapter gets its rest after
     * a while, and other apps can have it.
     *
     * When Android makes the activity anew, the old one may leave after the new one has come. That doesn't count.
     */
    void leave(Listener listener, boolean comesBack) {
        if (this.listener != listener) return;
        this.listener = null;
        // Nobody knows if there's a later
        logs.keep();
        seen = SystemClock.elapsedRealtime();
        // Searching goes on for a moment, somebody may only be reading a message
        if (!comesBack && !StayService.there()) main.postDelayed(leave, connected() ? 20000 : 60000);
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
            case NO_IGNITION:
                // It was looking for the way back to the adapter, but somebody who waits wants to see that
                if (!connected()) go();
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
        Link half = opening;
        if (half != null) half.close();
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

    /** As long as somebody looks at the list, Autko doesn't take one by itself. */
    void choosing(boolean yes) {
        choosing = yes;
        // To see something it has to search
        if (yes && (connected() || pretending() || phase == Phase.DONE || phase == Phase.NO_IGNITION)) pretend(null);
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
        boolean stillThere = connected();
        StayService.stop(context);
        worker.post(drives::end);
        if (phase != Phase.DONE) {
            end();
            if (stillThere) remind();
            return;
        }
        round++;
        stopTask = true;
        Link old = link;
        link = null;
        if (old != null) old.close();
        if (stillThere) remind();
        tell();
    }

    /** Once is enough, and only if nobody looks at Autko anyway. */
    private void remind() {
        if (reminded || listener != null) return;
        reminded = true;
        Reminder.show(context);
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

    /** "Stop" on the notification. */
    void letGo() {
        main.removeCallbacks(leave);
        rest();
    }

    /** Lets go of everything. */
    void end() {
        StayService.stop(context);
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
                // Back to watching
                if (mine == round) worker.post(() -> stay(mine));
            }
        });
    }

    /** The car tells more than at the last look, so the answer and the report should know that, too. Only for the thread that talks to the car. */
    void more() {
        log.note("the car has more values now");
        lookout.soon();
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
        drop(e);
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
                begin(found);
            }
            look(mine);
            stay(mine);
        } catch (IOException e) {
            if (mine == round && listener == null && !pretending()) {
                // In somebody's pocket: no new search, but maybe it was only the starter that took all the power
                drop(e);
                if (comeBack(mine)) worker.post(() -> run(mine));
                else if (mine == round) main.post(leave);
            } else if (mine == round) {
                nap(mine, 700);
                if (mine == round) lost(e);
            }
        }
    }

    private void drop(IOException why) {
        log.note("lost: " + why.getMessage());
        Link old = link;
        link = null;
        if (old != null) old.close();
        driving = false;
    }

    private void begin(Link found) throws IOException {
        link = found;
        adapter = found.name();
        elm = new Elm(found, log);
        double correction = store.correction(address);
        trusted = !Double.isNaN(correction);
        elm.correct(trusted ? correction : 0);
        if (phase != Phase.DONE) set(Phase.CHECKING);
        elm.begin();
        assumed = pretending() ? 0 : store.assumed(address, Correction.assumed(adapter, elm.version()));
        if (!trusted) elm.correct(assumed);
        // From here on Android has to let it live, whatever else somebody does with the phone
        if (!pretending() && listener != null) main.post(() -> {
            if (link == found) StayService.start(context);
        });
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
        Check begun = begun(progress);
        volts = begun.volts;
        tell();
        while (mine == round) {
            try {
                Check done = Check.of(elm, begun, progress);
                if (mine != round) return;
                compare(done);
                sensible(done);
                volts = done.volts;
                carVolts = done.value(Value.VOLTAGE);
                show(done, Judge.findings(done, codes()));
                store.add(done, findings, pretending());
                store.visits(address, done.vin);
                asleep = false;
                driving = done.running;
                set(Phase.DONE);
                return;
            } catch (Elm.Silent e) {
                if (mine != round) return;
                sensible(begun);
                volts = begun.volts;
                driving = false;
                set(Phase.NO_IGNITION);
                // Somebody who's waiting gets the news soon. In a pocket there's more time for the battery
                new Watch(elm, Collections.emptySet(), where(mine)).quiet(listener != null ? 2500 : 60000);
                if (mine != round) return;
                begun.volts = volts;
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

    private Check begun(Check.Progress progress) throws IOException {
        Check begun = Check.before(elm, progress);
        String about = address == null ? null : store.about(address);
        begun.adapter = adapter + (about == null || about.isEmpty() ? "" : ", " + about);
        begun.example = pretending();
        begun.trusted = trusted;
        begun.assumed = trusted ? 0 : assumed;
        return begun;
    }

    // ---- Staying with the car

    /** After the check, until somebody wants something else. A lost connection may come back. */
    private void stay(int mine) {
        while (mine == round && !taken && !pretending()) {
            Check now = check;
            if (phase != Phase.DONE || now == null) return;
            try {
                if (link == null && !comeBack(mine)) {
                    if (mine == round) gone();
                    return;
                }
                Set<Value> has = now.values.keySet();
                new Watch(elm, has, where(mine)).run(driving);
                return;
            } catch (Elm.Silent e) {
                nap(mine, 1000);
            } catch (IOException e) {
                if (mine != round) return;
                drop(e);
                tell();
            }
        }
    }

    /** The adapter may only have been without power for a moment, while the starter took it all. */
    private boolean comeBack(int mine) {
        Finder.Near near = mate;
        BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (near == null || manager == null) return false;
        for (long end = SystemClock.elapsedRealtime() + comingBack; mine == round && SystemClock.elapsedRealtime() < end; ) {
            nap(mine, 1500);
            if (mine != round || obstacle(manager.getAdapter()) != null) return false;
            Link found = null;
            try {
                found = open(near);
                if (mine == round) {
                    begin(found);
                    tell();
                    return true;
                }
            } catch (IOException | SecurityException e) {
                log.note("not back yet: " + e.getMessage());
                link = null;
            }
            if (found != null) found.close();
        }
        return false;
    }

    /** It's out, or somebody has gone home. */
    private void gone() {
        log.note("it doesn't come back");
        drives.end();
        logs.keep();
        main.post(() -> {
            if (link == null) StayService.stop(context);
            tell();
        });
    }

    private Watch.Where where(int mine) {
        return new Watch.Where() {
            private long told;

            @Override
            public boolean over() {
                if (mine != round || taken) return true;
                if (listener != null || pretending() || SystemClock.elapsedRealtime() - Math.max(seen, ran) < patience) return false;
                main.removeCallbacks(leave);
                main.post(leave);
                return true;
            }

            @Override
            public long now() {
                return SystemClock.elapsedRealtime();
            }

            @Override
            public void sleep(long millis) {
                SystemClock.sleep(millis);
            }

            @Override
            public StartTest test() {
                return startTest(trusted || pretending());
            }

            @Override
            public void volts(double now) {
                // It jumps between two numbers all the time, and nobody wants to see that
                if (!(Math.abs(now - volts) < 0.15)) volts = now;
                if (SystemClock.elapsedRealtime() - told < 1000) return;
                told = SystemClock.elapsedRealtime();
                drives.endIfOver(System.currentTimeMillis());
                if (asleep && phase == Phase.DONE) sleeps();
                tell();
                StayService.news(context, Session.this);
            }

            @Override
            public void started(StartTest test) throws IOException {
                startedItself(test);
            }

            @Override
            public void drives(List<Value> columns, double[] row) throws IOException {
                driven(columns, row);
            }

            @Override
            public void stopped() {
                driving = false;
                StayService.news(context, Session.this);
                logs.keep();
            }

            @Override
            public void stands() throws IOException {
                Check known = check;
                if (pretending() || known == null) return;
                asleep = false;
                heard = System.currentTimeMillis();
                if (due(known, Double.NaN, false)) lookAgain();
                tell();
            }

            @Override
            public void asleep() {
                if (!pretending() && check != null) {
                    asleep = true;
                    lookout.soon();
                    sleeps();
                }
                // Now, because in a minute the phone may be too far away to know anything
                remind();
            }
        };
    }

    /** Nobody has asked for a starting test, but there it is. */
    private void startedItself(StartTest test) throws IOException {
        long now = System.currentTimeMillis();
        ran = SystemClock.elapsedRealtime();
        lookout.soon();
        // At every red light a newer car does that by itself
        if (drives.goingOn(now)) return;
        Check known = check;
        Set<Value> has = known == null ? new HashSet<>() : known.values.keySet();
        double celsius = Double.NaN;
        try {
            if (has.isEmpty()) {
                elm.greetCar();
                has = Check.supported(elm);
            }
            celsius = Check.one(elm, Value.OUTSIDE, has);
            if (Double.isNaN(celsius)) celsius = Check.one(elm, Value.INTAKE_AIR, has);
        } catch (Elm.Silent e) {
            // Then as if it was warm
        }
        StartResult result = startResult(test, celsius);
        // If it was asleep until now, it's most likely the car from the last time
        result.vin = known != null ? known.vin : address == null ? "" : store.visits(address);
        log.note("started by itself: " + result.grade + ", tries " + result.tries + ", lowest " + Math.round(result.lowest * 100) / 100.0);
        start = result;
        if (pretending()) return;
        if (store.remembers()) drives.started(result);
        // The good ones would only fill the list. Once a week one of them is enough
        StartResult last = store.lastStart(result.vin);
        if (result.level() != Level.FINE || last == null || result.time - last.time > 7 * 24 * 3600 * 1000L) store.add(result, false);
        // It belongs to the answer
        answer++;
        tell();
    }

    /** The engine runs, and that's what the car said about it. */
    private void driven(List<Value> columns, double[] row) throws IOException {
        long now = SystemClock.elapsedRealtime();
        if (!driving || now - ran > Drives.BREAK) rows = 0;
        rows++;
        driving = true;
        ran = now;
        if (reminded) {
            // It was only a short stop
            reminded = false;
            Reminder.hide(context);
        }
        volts = row[0];
        int at = columns.indexOf(Value.COOLANT);
        coolant = at < 0 ? Double.NaN : row[at + 1];
        at = columns.indexOf(Value.VOLTAGE);
        carVolts = at < 0 ? Double.NaN : row[at + 1];
        heard = System.currentTimeMillis();
        asleep = false;
        tell();
        Check known = check;
        if (pretending() || known == null) return;
        if (store.remembers()) drives.add(known.vin, !trusted, System.currentTimeMillis(), columns, row);
        StayService.news(context, this);
        // Once could be a disturbance, three times in a row is no chance
        hot = coolant >= Judge.TOO_HOT ? hot + 1 : 0;
        if (hot == 3) lookAgain();
        // The engine has just been started, something is different, or it has been a while
        if (rows >= 4 && due(known, carVolts, true)) lookAgain();
    }

    private boolean due(Check known, double car, boolean running) throws IOException {
        long now = SystemClock.elapsedRealtime();
        if (lookout.due(now, known, volts, car, running)) return true;
        if (!lookout.codes(now)) return false;
        String memory = Check.memory(elm);
        return memory != null && !memory.equals(known.memory);
    }

    /** Only the battery is left to look at, and it isn't being charged any more. */
    private void sleeps() {
        Check known = check;
        if (known == null || Double.isNaN(volts)) return;
        heard = System.currentTimeMillis();
        // What was written down there is about the running engine
        carVolts = Double.NaN;
        if (lookout.due(SystemClock.elapsedRealtime(), known, volts, Double.NaN, false)) news(known.resting(volts));
    }

    /** The same as look(), but the answer stays on the screen and only changes if there's another one. */
    private void lookAgain() throws IOException {
        lookout.looked(SystemClock.elapsedRealtime());
        Check done;
        try {
            done = Check.of(elm, begun(step -> { }), step -> { });
        } catch (Elm.Silent e) {
            return;
        }
        compare(done);
        sensible(done);
        volts = done.volts;
        store.visits(address, done.vin);
        news(done);
    }

    /** Nobody has asked for it, but that's how the car is now. */
    private void news(Check done) {
        List<Finding> found = Judge.findings(done, codes());
        // The list of checks is for people, so only what's new gets into it
        Store.Entry last = store.last(done.vin);
        if (last == null || !same(last.check, done) || last.level != Judge.level(done, found) || done.time - last.time > 7 * 24 * 3600 * 1000L) store.add(done, found, false);
        Check before = check;
        List<Finding> known = findings;
        show(done, found);
        warn(before, known);
        tell();
        StayService.news(context, this);
    }

    private void show(Check done, List<Finding> found) {
        findings = found;
        check = done;
        heard = done.time;
        lookout.looked(SystemClock.elapsedRealtime());
        StringBuilder says = new StringBuilder(done.vin + done.battery() + (done.lost() > 0) + done.trusted + done.lamp + Judge.forgetful(done));
        for (Finding finding : found) says.append(finding.trouble).append(finding.level).append(finding.cylinder).append(finding.codes.size());
        if (says.toString().equals(answered)) return;
        answered = says.toString();
        answer++;
    }

    /** What can't wait until somebody looks at Autko the next time. Each of them once. */
    private void warn(Check before, List<Finding> known) {
        if (listener != null) return;
        Finding worst = null;
        for (Finding finding : findings) {
            boolean old = finding.level.compareTo(Level.SOON) < 0;
            for (Finding each : known) old |= each.trouble == finding.trouble && each.level.compareTo(finding.level) >= 0;
            if (!old && (worst == null || finding.level.compareTo(worst.level) > 0)) worst = finding;
        }
        Battery battery = check.battery();
        Context words = Reminder.words(context);
        if (worst != null) {
            StayService.warn(context, worst.level, Words.title(words, worst), words.getString(Words.meaning(worst.trouble)));
        } else if (battery.level.compareTo(Level.SOON) >= 0 && (before == null || before.battery() != battery)) {
            StayService.warn(context, battery.level, words.getString(Words.title(battery)), words.getString(Words.text(battery)));
        }
    }

    /** How bad it is right now, for the notification. */
    Level level() {
        Check known = check;
        return known == null ? Level.FINE : Judge.level(known, findings);
    }

    /** The battery's volts at this moment, or those of the check if nobody measures any more. */
    double now(Check shown) {
        if (!connected() || pretending() || Double.isNaN(volts)) return shown.best();
        return driving ? Correction.best(volts, carVolts, true) : volts + shown.lost();
    }

    /** Somebody has asked for a starting test. It belongs to the drive that comes. */
    void tested(StartResult result) {
        start = result;
        answer++;
        store.add(result, pretending());
        if (!pretending() && result.started && store.remembers()) drives.started(result);
    }

    private static boolean same(Check one, Check other) {
        Set<String> codes = new HashSet<>(), others = new HashSet<>();
        for (Code code : one.codes) codes.add(code.name + code.kind);
        for (Code code : other.codes) others.add(code.name + code.kind);
        return one.lamp == other.lamp && codes.equals(others);
    }

    /** All drives of this car, or an example's. The oldest first. */
    List<Drive> drives(Check check) {
        if (check.example) return PretendPast.drives(pretendCar(), check.time);
        drives.endIfOver(System.currentTimeMillis());
        return drives.of(check.vin);
    }

    List<Trend> trends(Check check) {
        return Trend.of(drives(check));
    }

    /** Whether nobody knows anything newer about this car. */
    boolean newest(Check check) {
        if (check == this.check) return true;
        Store.Entry last = store.last(check.vin);
        return last != null && last.check == check;
    }

    /** How the car is today: this check, the starting test, and what has been changing over time. */
    Level today(Check check, Level own) {
        Level level = level(check, own);
        if (!newest(check)) return level;
        Level trends = Trend.level(trends(check));
        return trends.compareTo(level) > 0 ? trends : level;
    }

    /** One that knows how far this adapter can be trusted. */
    StartTest startTest(boolean trusted) {
        return StartTest.with(trusted, assumed, lost());
    }

    StartResult startResult(StartTest test, double celsius) {
        return StartResult.of(test, celsius, trusted || pretending(), assumed, lost());
    }

    private double lost() {
        Check last = check;
        return last == null ? 0 : last.lost();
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
            try {
                Link open = open(near);
                address = near.device.getAddress();
                store.adapter(address, near.name, near.classic);
                picked = null;
                mate = near;
                return open;
            } catch (BleLink.NoAdapter e) {
                chosen = null;
                if (mine == round) set(Phase.NO_ADAPTER);
                return null;
            } catch (IOException | SecurityException e) {
                log.note("not connected: " + e.getMessage());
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
            }
        }
        return null;
    }

    private Link open(Finder.Near near) throws IOException {
        Link open = null;
        boolean good = false;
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
            good = true;
            return open;
        } finally {
            opening = null;
            if (!good && open != null) open.close();
        }
    }

    /** Searches until there's something to connect to. Null if something came in between. */
    private Finder.Near find(BluetoothAdapter bluetooth, int mine, boolean quietly, boolean old) {
        if (!quietly) set(Phase.SEARCHING);
        Finder finder = new Finder(bluetooth, log);
        String known = picked != null ? picked : store.adapter();
        Set<String> own = store.adapters();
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
                List<Pick.Near> candidates = new ArrayList<>();
                boolean likely = false;
                for (Finder.Near near : seen) {
                    candidates.add(new Pick.Near(near.device.getAddress(), near.likely, near.strength, near.since, near.heard));
                    if (near.device.getAddress().equals(picked) && now - near.heard < 2500) return near;
                    likely |= (near.likely || own.contains(near.device.getAddress())) && now - near.heard < 2500;
                }
                // Somebody looks at the list, so nothing gets decided behind their back
                int which = choosing ? Pick.WAIT : Pick.of(candidates, known, own, now, waited, phase == Phase.CHOOSE);
                if (which >= 0) return seen.get(which);
                if (which == Pick.ASK) set(Phase.CHOOSE);
                // An old one doesn't show itself, one has to try
                if (!likely && !choosing && waited > 4000) {
                    for (Finder.Near near : paired) {
                        String address = near.device.getAddress();
                        if (known == null ? paired.size() == 1 : address.equals(known) && (store.adapterClassic() || picked != null)) return near;
                    }
                    // The usual one isn't there. Maybe it's the other car
                    for (Finder.Near near : paired) if (waited > 7000 && picked == null && own.contains(near.device.getAddress())) return near;
                }
                // It didn't work, and now it's silent. So it's gone, and "found" would be wrong
                if ((phase == Phase.CONNECTING || phase == Phase.CANT_CONNECT) && waited > 3000 && !likely) {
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
}
