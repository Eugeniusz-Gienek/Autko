package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import io.github.eugeniusz_gienek.autko.car.Battery;
import io.github.eugeniusz_gienek.autko.car.Drive;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.Lookout;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Trouble;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The real way: searching, connecting and talking over Bluetooth LE, with an adapter that runs outside of the phone
 * (tools/pretend-adapter/on_computer.py). .github/test-on-phone.sh starts it and passes on what the car should do.
 */
@RunWith(AndroidJUnit4.class)
public class BluetoothTest {
    private final Session session = Session.get(Phone.CONTEXT);

    private static void car(String what) {
        Log.i("AutkoCar", what);
        SystemClock.sleep(1500);
    }

    @Test
    public void findsTheAdapterByItself() {
        for (String permission : Session.permissions()) Phone.TEST.getUiAutomation().grantRuntimePermission(Phone.CONTEXT.getPackageName(), permission);
        car("misfire");
        long begin = SystemClock.elapsedRealtime();
        MainActivity at = Phone.open();
        Phone.wait("the answer", 90, () -> session.phase == Session.Phase.DONE);
        Log.i("AutkoTest", "From opening to the answer: " + (SystemClock.elapsedRealtime() - begin) + " ms");
        Phone.picture(at, "bluetooth-1");
        assertFalse(session.pretending());
        assertEquals("OBD Autko", session.adapter);
        assertEquals(Trouble.MISFIRE, session.findings.get(0).trouble);
        assertEquals("AUTKOTESTCAR00001", session.check.vin);
        // It has been asked what it is, and that's in the report
        assertEquals("OBD Autko, Pretend adapter V1.0", session.check.adapter);
        assertEquals("Pretend adapter V1.0", session.store().about(session.address));

        // Starting several times, and it's not the battery
        car("hard start");
        Phone.on(session::again);
        Phone.wait("checked again", 40, () -> session.phase == Session.Phase.DONE && !session.check.running);
        Phone.on(() -> at.open(new StartPage(at)));
        session.start = null;
        Phone.tap(at, R.string.start_ready);
        Phone.wait("start now", 20, () -> Phone.all(at).contains(at.getString(R.string.start_now)));
        car("key");
        Phone.wait("result", 60, () -> session.start != null);
        Phone.picture(at, "bluetooth-2");
        assertTrue(session.start.started);
        assertEquals(4, session.start.tries);
        assertEquals(StartTest.Grade.STRONG, session.start.grade);
        Phone.on(at::home);

        // Asleep, and somebody turns the key later
        car("ignition off");
        Phone.on(session::again);
        Phone.wait("asleep", 40, () -> session.phase == Session.Phase.NO_IGNITION);
        car("key");
        Phone.wait("awake", 40, () -> session.phase == Session.Phase.DONE);

        // Out of the app and back: it lets go of the adapter, and finds it again
        Phone.on(session::end);
        SystemClock.sleep(2000);
        Phone.on(session::start);
        Phone.wait("found again", 60, () -> session.phase == Session.Phase.DONE);
        assertTrue(session.findings.isEmpty());

        // An adapter that measures too low, as many do. The car knows better
        car("error -0.9");
        Phone.on(session::again);
        Phone.wait("compared", 40, () -> session.phase == Session.Phase.DONE && session.check.trusted);
        assertEquals(12.5, session.check.volts, 0.16);
        assertEquals(Battery.FULL, session.check.battery());
        Phone.on(() -> at.open(new VoltagePage(at)));
        SystemClock.sleep(1500);
        Phone.picture(at, "bluetooth-adjust");
        Phone.tap(at, R.string.adjust_more);
        assertTrue(session.store().byHand(session.address));
        Phone.tap(at, R.string.adjust_auto);
        assertFalse(session.store().byHand(session.address));
        Phone.on(at::back);
        car("error 0");
        Phone.wait("back from there", 20, () -> !session.taken);

        // Somebody pulls it out: the answer stays, and Autko knows
        assertTrue(session.connected());
        car("unplug");
        Phone.wait("noticed", 20, () -> !session.connected());
        assertEquals(Session.Phase.DONE, session.phase);
        SystemClock.sleep(300);
        assertTrue(Phone.all(at).contains(at.getString(R.string.unplugged)));
        Phone.picture(at, "bluetooth-unplugged");
        Phone.on(session::again);
        Phone.wait("searching", 20, () -> session.phase == Session.Phase.SEARCHING);
        Phone.picture(at, "bluetooth-last");
        assertTrue(Phone.all(at).contains(at.getString(R.string.last_check)));
        // As long as it's out, nothing may say that it has been found
        Phone.wait("some advice", 30, () -> {
            assertTrue(String.valueOf(session.phase), session.phase == Session.Phase.SEARCHING || session.phase == Session.Phase.NOT_FOUND);
            return session.phase == Session.Phase.NOT_FOUND;
        });
        // Android stops listening after some minutes. Autko begins anew before that, here every few seconds
        Session.searchAnew = 9000;
        // Somebody impatient, more often than Android likes
        for (int i = 0; i < 7; i++) {
            Phone.on(session::searchAgain);
            SystemClock.sleep(300);
        }
        Phone.wait("searching again", 5, () -> session.phase == Session.Phase.SEARCHING);
        Phone.wait("still not there", 70, () -> session.phase == Session.Phase.NOT_FOUND);
        car("plug");
        Phone.wait("and back", 60, () -> session.phase == Session.Phase.DONE);
        Session.searchAnew = 240000;
        // It has told its number, so it has a history of its own
        String mine = Cars.label(at, session, session.check.vin);
        assertTrue(mine, mine.endsWith("…0001"));
        Phone.on(() -> at.open(new HistoryPage(at, session.check.vin)));
        assertTrue(Phone.all(at).contains("AUTKOTESTCAR00001"));
        Phone.on(at::home);

        // Pulled out in the very moment when it has been found
        Phone.on(session::end);
        Phone.on(session::start);
        Phone.wait("found", 30, () -> session.phase == Session.Phase.CONNECTING);
        car("unplug");
        Phone.wait("not found any more", 60, () -> session.phase == Session.Phase.SEARCHING || session.phase == Session.Phase.NOT_FOUND);
        SystemClock.sleep(5000);
        assertTrue(String.valueOf(session.phase), session.phase == Session.Phase.SEARCHING || session.phase == Session.Phase.NOT_FOUND);
        car("plug");
        Phone.wait("and back once more", 90, () -> session.phase == Session.Phase.DONE);

        // One that's known for measuring too low, in a car that's asleep: no false alarm, and no promise either
        Phone.on(() -> session.correct(Double.NaN));
        car("ignition off");
        car("error -0.9");
        car("name IOS-Vlink");
        Phone.on(session::end);
        SystemClock.sleep(1500);
        Phone.on(session::start);
        Phone.wait("asleep", 90, () -> session.phase == Session.Phase.NO_IGNITION);
        SystemClock.sleep(500);
        assertEquals("IOS-Vlink", session.adapter);
        assertFalse(session.trusted);
        assertEquals(12.6, session.volts, 0.16);
        assertTrue(Phone.all(at).contains(at.getString(R.string.battery_probably)));
        assertTrue(Phone.all(at).contains("≈ " + Look.volts(at, session.volts)));
        Phone.picture(at, "bluetooth-probably");
        Phone.tap(at, R.string.have_multimeter);
        SystemClock.sleep(1500);
        assertTrue(Phone.all(at).contains(at.getString(R.string.adjust_state_assumed, String.format(Look.locale(at), "%+.1f ", 1.0) + Look.unit(at, "V"))));
        Phone.picture(at, "bluetooth-assumed");
        Phone.on(at::home);
        // And the car confirms it
        car("key");
        Phone.wait("confirmed", 60, () -> session.phase == Session.Phase.DONE && session.trusted);
        assertEquals(12.5, session.check.volts, 0.2);
        assertEquals(0, session.check.assumed, 0);
        assertFalse(Phone.all(at).contains("≈"));
        // The same kind, but this one measures right: 13.5 V in a sleeping car would make no sense
        Phone.on(() -> session.correct(Double.NaN));
        car("error 0");
        car("ignition off");
        Phone.on(session::end);
        SystemClock.sleep(1500);
        Phone.on(session::start);
        Phone.wait("asleep again", 90, () -> session.phase == Session.Phase.NO_IGNITION);
        SystemClock.sleep(500);
        assertEquals(12.6, session.volts, 0.16);
        assertTrue(Phone.all(at).contains(at.getString(R.string.battery_full)));
        car("name OBD Autko");
        car("key");
        Phone.wait("awake once more", 60, () -> session.phase == Session.Phase.DONE);

        // Nobody asks for a starting test. Somebody just starts the engine, and Autko notices
        Phone.TEST.getUiAutomation().grantRuntimePermission(Phone.CONTEXT.getPackageName(), android.Manifest.permission.POST_NOTIFICATIONS);
        NotificationManager notifications = Phone.CONTEXT.getSystemService(NotificationManager.class);
        car("healthy");
        Phone.on(session::again);
        Phone.wait("checked, engine off", 60, () -> session.phase == Session.Phase.DONE && !session.check.running && session.trusted);
        session.start = null;
        session.drives.forget();
        assertTrue(StayService.there());
        SystemClock.sleep(4000);
        car("key");
        Phone.wait("noticed the start", 40, () -> session.start != null);
        assertEquals(1, session.start.tries);
        assertEquals(StartTest.Grade.STRONG, session.start.grade);
        assertEquals(12.6, session.start.rest, 0.16);
        Phone.wait("writes it down", 30, () -> session.driving && session.drives.running() != null);
        Phone.wait("looked again by itself", 60, () -> session.check.running);
        Phone.picture(at, "bluetooth-driving");
        Phone.on(() -> at.open(new OverPage(at, session.check)));
        assertTrue(Phone.all(at).contains(at.getString(R.string.drive_now)));
        Phone.on(at::home);

        // Another app. Autko goes on
        Phone.shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(3000);
        Phone.shell("cmd statusbar expand-notifications");
        SystemClock.sleep(2500);
        Phone.screen("bluetooth-notification");
        Phone.shell("cmd statusbar collapse");
        double before = session.drives.running().seconds;
        SystemClock.sleep(25000);
        assertTrue(session.connected());
        assertTrue(StayService.there());
        assertTrue(session.drives.running().seconds > before + 15);
        assertEquals(1, notifications.getActiveNotifications().length);

        // The alternator gives up on the way, and nobody looks at Autko. It has to say so by itself
        Lookout.driving = 10000;
        assertEquals(Level.FINE, session.level());
        car("alternator off");
        Phone.wait("warned", 60, () -> session.check.battery() == Battery.NOT_CHARGING && notifications.getActiveNotifications().length == 2);
        Phone.shell("cmd statusbar expand-notifications");
        SystemClock.sleep(2500);
        Phone.screen("bluetooth-warning");
        Phone.shell("cmd statusbar collapse");
        // Whoever opens Autko now reads that, and not the good news from before
        MainActivity warned = Phone.open();
        assertTrue(Phone.all(warned).contains(warned.getString(R.string.battery_not)));
        assertTrue(Phone.all(warned).contains(warned.getString(R.string.level_today)));
        Phone.picture(warned, "bluetooth-not-charging");
        Phone.wait("the warning goes", 10, () -> notifications.getActiveNotifications().length == 1);
        // It changes while somebody looks at it, and nobody has to tap anything
        car("alternator on");
        Phone.wait("charging again", 60, () -> Phone.all(warned).contains(warned.getString(R.string.battery_charging)));
        assertTrue(Phone.all(warned).contains(warned.getString(R.string.level_fine)));
        car("code 0455");
        Phone.wait("one more code", 60, () -> Phone.all(warned).contains(warned.getString(Words.title(Trouble.EVAPORATION))));
        Phone.picture(warned, "bluetooth-by-itself");
        car("code");
        Phone.wait("and none", 60, () -> Phone.all(warned).contains(warned.getString(R.string.level_fine)));
        assertEquals("nobody has tapped anything", Session.Phase.DONE, session.phase);
        Lookout.driving = 120000;
        Phone.shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(3000);

        // The starter of another car would have done that: the adapter is gone for a moment, and the drive goes on
        car("unplug");
        Phone.wait("lost", 30, () -> !session.connected());
        car("plug");
        Phone.wait("came back by itself", 60, () -> session.connected() && session.driving);
        assertTrue(session.drives.running().seconds > before + 20);

        // The engine stops. For a while it waits for the next start, and then it lets go
        car("key");
        Phone.wait("the engine is off", 40, () -> !session.driving);
        SystemClock.sleep(3000);
        assertTrue(session.connected());
        // The key is out, too. In a minute the phone will be too far away, so the reminder comes now
        car("ignition off");
        Phone.wait("reminded in time", 60, () -> notifications.getActiveNotifications().length == 2);
        assertTrue(session.connected());
        Session.patience = 4000;
        Phone.wait("the reminder", 60, () -> !session.connected() && !StayService.there() && notifications.getActiveNotifications().length == 1);
        Session.patience = 15 * 60000;
        assertEquals(Session.Phase.DONE, session.phase);
        Phone.wait("summed up", 10, () -> session.drives(session.check).size() == 1);
        Drive drive = session.drives(session.check).get(0);
        assertEquals(10.5, drive.lowest, 0.3);
        assertEquals(1, drive.tries);
        assertTrue("" + drive.seconds, drive.seconds > 45);
        MainActivity back = Phone.open();
        Phone.wait("the reminder goes", 10, () -> notifications.getActiveNotifications().length == 0);
        assertEquals("the answer is still there", Session.Phase.DONE, session.phase);

        // Bluetooth goes off and on again
        Phone.shell("svc bluetooth disable");
        Phone.wait("noticed", 60, () -> {
            if (session.phase == Session.Phase.DONE) Phone.on(session::again);
            SystemClock.sleep(500);
            return session.phase == Session.Phase.BLUETOOTH_OFF;
        });
        Phone.picture(back, "bluetooth-3");
        Phone.shell("svc bluetooth enable");
        car("healthy");
        Phone.wait("back again", 90, () -> session.phase == Session.Phase.DONE);
        Phone.close(back);
    }
}
