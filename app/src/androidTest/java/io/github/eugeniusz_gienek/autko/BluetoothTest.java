package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;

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

        // Starting several times, and it's not the battery
        car("hard start");
        Phone.on(session::again);
        Phone.wait("checked again", 40, () -> session.phase == Session.Phase.DONE && !session.check.running);
        Phone.on(() -> at.open(new StartPage(at)));
        StartPage.last = null;
        Phone.tap(at, R.string.start_ready);
        Phone.wait("start now", 20, () -> Phone.all(at).contains(at.getString(R.string.start_now)));
        car("key");
        Phone.wait("result", 60, () -> StartPage.last != null);
        Phone.picture(at, "bluetooth-2");
        Log.i("AutkoTest", "Measured " + StartPage.last.curve.size() + " times in " + StartPage.last.curve.get(StartPage.last.curve.size() - 1)[0] + " s");
        assertEquals(StartTest.State.STARTED, StartPage.last.state());
        assertEquals(4, StartPage.last.attempts.size());
        assertEquals(StartTest.Grade.STRONG, StartPage.lastGrade);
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

        // Bluetooth goes off and on again
        Phone.shell("svc bluetooth disable");
        Phone.wait("noticed", 60, () -> {
            if (session.phase == Session.Phase.DONE) Phone.on(session::again);
            SystemClock.sleep(500);
            return session.phase == Session.Phase.BLUETOOTH_OFF;
        });
        Phone.picture(at, "bluetooth-3");
        Phone.shell("svc bluetooth enable");
        Phone.wait("back again", 90, () -> session.phase == Session.Phase.DONE);
        Phone.close(at);
    }
}
