package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import io.github.eugeniusz_gienek.autko.car.Battery;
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
        Phone.tap(at, mine);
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
        assertTrue(Phone.all(at).contains(at.getString(R.string.adjust_state_assumed, String.format(Look.locale(at), "%+.1f ", 0.9) + Look.unit(at, "V"))));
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

        // Leaving Autko with the adapter still in the car
        Phone.TEST.getUiAutomation().grantRuntimePermission(Phone.CONTEXT.getPackageName(), android.Manifest.permission.POST_NOTIFICATIONS);
        Phone.shell("input keyevent KEYCODE_HOME");
        NotificationManager notifications = Phone.CONTEXT.getSystemService(NotificationManager.class);
        Phone.wait("the reminder", 40, () -> notifications.getActiveNotifications().length > 0);
        assertFalse(session.connected());
        assertEquals(Session.Phase.DONE, session.phase);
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
        Phone.wait("back again", 90, () -> session.phase == Session.Phase.DONE);
        Phone.close(back);
    }
}
