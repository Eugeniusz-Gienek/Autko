package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.PretendCar;
import io.github.eugeniusz_gienek.autko.car.Recording;
import io.github.eugeniusz_gienek.autko.car.Sockets;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Trouble;
import io.github.eugeniusz_gienek.autko.car.Value;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Every page with every pretend car, in all languages, with large letters and in the dark. */
@RunWith(AndroidJUnit4.class)
public class ScreensTest {
    private final Session session = Session.get(Phone.CONTEXT);
    private MainActivity at;

    @Before
    public void open() {
        at = Phone.open();
        language("en");
    }

    @After
    public void close() {
        Phone.on(() -> session.pretend(null));
        Phone.shell("settings put system font_scale 1.0");
        if (Build.VERSION.SDK_INT >= 29) Phone.shell("cmd uimode night no");
        Phone.close(at);
    }

    private void language(String tag) {
        MainActivity before = at;
        if (before.language().equals(tag)) return;
        Phone.on(() -> before.language(tag));
        // It gets made anew with the other words, and that takes a moment
        SystemClock.sleep(1000);
        at = Phone.open();
        assertEquals(tag, at.getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    private void drive(PretendCar.Story story) {
        drive(story, 3);
    }

    /** @param delay milliseconds until the adapter answers */
    private void drive(PretendCar.Story story, int delay) {
        Phone.on(() -> {
            at.home();
            session.pretend(new PretendCar(story, delay));
        });
        Phone.wait(story.name(), 30, () -> session.phase == Session.Phase.DONE);
        SystemClock.sleep(100);
    }

    @Test
    public void everyStoryInEveryLanguage() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            for (PretendCar.Story story : PretendCar.Story.values()) {
                drive(story);
                String name = tag + "-" + story.name().toLowerCase(Locale.ROOT);
                Phone.picture(at, name);
                String words = Phone.all(at);
                assertTrue(name, words.contains(at.getString(Words.headline(Judge.level(session.check, session.findings), session.check))));
                for (Finding finding : session.findings) {
                    assertTrue(name, words.contains(Words.title(at, finding)));
                    Phone.on(() -> at.open(new FindingPage(at, session.check, finding, session.findings)));
                    Phone.readable(at, name + " " + finding.trouble);
                    if (story == PretendCar.Story.MISFIRE) Phone.picture(at, name + "-more");
                    Phone.on(at::back);
                }
                if (story == PretendCar.Story.SEVERAL) {
                    Phone.scroll(at, true);
                    Phone.picture(at, name + "-below");
                }
                Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
                if (story == PretendCar.Story.MISFIRE) Phone.picture(at, name + "-report");
                else Phone.readable(at, name + " report");
            }
        }
    }

    /** All 47 explanations, not only those that the pretend cars need. */
    @Test
    public void everyTroubleHasWords() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            for (Trouble trouble : Trouble.values()) {
                for (int text : new int[] {Words.title(trouble), Words.meaning(trouble), Words.advice(trouble)}) assertTrue(at.getString(text).length() > 5);
                String entry = at.getResources().getResourceEntryName(Words.title(trouble));
                assertEquals("t_" + trouble.name().toLowerCase(Locale.ROOT), entry);
            }
            if (!tag.equals("en")) assertFalse(at.getString(R.string.level_fine).equals("Everything looks good"));
        }
    }

    @Test
    public void startingTest() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            PretendCar.Story[] stories = tag.equals("en") ? new PretendCar.Story[] {PretendCar.Story.HEALTHY, PretendCar.Story.WEAK_BATTERY, PretendCar.Story.HARD_START, PretendCar.Story.MISFIRE}
                    : new PretendCar.Story[] {PretendCar.Story.HARD_START};
            for (PretendCar.Story story : stories) {
                // About as slow as a real one, or the screen has no time for anything else
                drive(story, 60);
                String name = tag + "-start-" + story.name().toLowerCase(Locale.ROOT);
                session.start = null;
                Phone.tap(at, R.string.start_test);
                Phone.picture(at, name + "-1");
                Phone.tap(at, R.string.start_ready);
                if (story == PretendCar.Story.MISFIRE) {
                    // Its engine runs already, and that's no test
                    Phone.wait("engine was on", 20, () -> Phone.all(at).contains(at.getString(R.string.start_was_on)));
                    Phone.picture(at, name + "-2");
                    continue;
                }
                Phone.wait("start now", 20, () -> Phone.all(at).contains(at.getString(R.string.start_now)));
                Phone.picture(at, name + "-2");
                Phone.wait("result", 60, () -> session.start != null);
                Phone.picture(at, name + "-3");
                assertTrue(session.start.started);
                assertTrue(Phone.all(at).contains(at.getString(story == PretendCar.Story.HEALTHY ? R.string.start_strong
                        : story == PretendCar.Story.WEAK_BATTERY ? R.string.start_very_weak : R.string.start_not_battery)));
                Phone.tap(at, R.string.done);
                Phone.wait("checked again", 20, () -> session.phase == Session.Phase.DONE && session.check.running);
                Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
                assertTrue(Phone.all(at).contains(at.getString(R.string.number_lowest)));
                Phone.readable(at, name + " report");
                assertTrue(session.start.curve.size() > 20);
                assertTrue(session.start.deepest < session.start.lowest - 1);
                String report = ReportPage.report(at, session, at, session.check, session.findings).text(), every = at.getString(R.string.report_curve, "").split(",")[0];
                assertTrue(report, report.contains(every));
            }
        }
    }

    @Test
    public void ignitionOffGoesOnByItself() {
        Phone.on(() -> session.pretend(new PretendCar(PretendCar.Story.IGNITION_OFF, 3)));
        Phone.wait("asleep", 10, () -> session.phase == Session.Phase.NO_IGNITION);
        Phone.picture(at, "en-asleep");
        assertTrue(Phone.all(at).contains(at.getString(R.string.no_ignition)));
        Phone.wait("awake", 30, () -> session.phase == Session.Phase.DONE);
    }

    @Test
    public void otherPages() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            drive(PretendCar.Story.HEALTHY);
            Phone.on(() -> at.open(new MenuPage(at)));
            Phone.picture(at, tag + "-menu");
            Phone.on(() -> at.open(new PretendPage(at)));
            Phone.picture(at, tag + "-pretend");
            Phone.on(() -> at.open(new AboutPage(at)));
            Phone.picture(at, tag + "-about");
            Phone.on(() -> at.open(new LanguagePage(at)));
            Phone.readable(at, "languages");
            Phone.on(() -> at.open(new HistoryPage(at)));
            Phone.readable(at, "history");
            Phone.on(() -> at.open(new ExpertsPage(at)));
            Phone.picture(at, tag + "-experts");
            // The car has got one more since the check. It has to come by itself, and the hint stays away as long as every one says something
            session.check.values.remove(Value.VOLTAGE);
            Phone.on(() -> at.open(new LivePage(at)));
            Phone.wait("one more value", 10, () -> Phone.all(at).contains(ValueWords.name(at, Value.VOLTAGE)));
            SystemClock.sleep(1200);
            assertFalse(Phone.all(at).contains(at.getString(R.string.live_silent)));
            Phone.picture(at, tag + "-live");
            assertTrue(session.taken);
            Phone.on(at::back);
            Phone.wait("live values end", 10, () -> !session.taken);
            // This one doesn't answer any more. A dash alone would only make people wonder
            session.check.values.put(Value.ODOMETER, 86700.0);
            Phone.on(() -> at.open(new LivePage(at)));
            Phone.wait("the hint", 20, () -> Phone.all(at).contains(at.getString(R.string.live_silent)));
            assertTrue(Phone.all(at).contains(ValueWords.name(at, Value.ODOMETER) + "\n–\n"));
            Phone.readable(at, "live values with a dash");
            Phone.scroll(at, true);
            Phone.picture(at, tag + "-live-silent");
            Phone.on(at::back);
            Phone.wait("live values end again", 10, () -> !session.taken);
        }
    }

    @Test
    public void recordsAndPlaysBack() throws Exception {
        drive(PretendCar.Story.MISFIRE);
        Phone.on(() -> at.open(new RecordPage(at)));
        Phone.tap(at, R.string.record_start);
        Phone.wait("recording", 60, () -> Phone.all(at).contains(at.getString(R.string.record_ready)));
        Phone.picture(at, "en-recorded");
        Uri uri = Shared.put(at, "autko-car-test.txt", "Autko recording 1\n>ATRV\n12.1V\n");
        assertNotNull(uri);
        byte[] read = new byte[100];
        try (InputStream in = at.getContentResolver().openInputStream(uri)) {
            assertEquals("Autko recording 1", new String(read, 0, in.read(read)).split("\n")[0]);
        }
        Phone.on(() -> {
            try {
                session.pretend(new Recording("Autko recording 1\n>ATRV\n12.1V\n>0100\n7E8064100BE3FA813\n>ATDPN\nA6\n>03\n7E8044301 0420\n"));
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        });
        Phone.wait("played back", 20, () -> session.phase == Session.Phase.DONE);
        assertEquals(Trouble.CATALYST, session.findings.get(0).trouble);
    }

    @Test
    public void largeLettersAndDark() {
        Phone.shell("settings put system font_scale 1.6");
        if (Build.VERSION.SDK_INT >= 29) Phone.shell("cmd uimode night yes");
        SystemClock.sleep(2000);
        at = Phone.open();
        drive(PretendCar.Story.SEVERAL);
        Phone.picture(at, "en-large");
        Phone.scroll(at, true);
        Phone.picture(at, "en-large-below");
        Phone.on(() -> at.open(new FindingPage(at, session.check, session.findings.get(0), session.findings)));
        Phone.picture(at, "en-large-more");
        Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
        Phone.picture(at, "en-large-report");
        Phone.on(() -> at.open(new SocketPage(at, "Opel", null, null)));
        Phone.picture(at, "en-large-socket");
        Phone.scroll(at, true);
        Phone.picture(at, "en-large-socket-below");
    }

    /** The pictures for the README and for the app stores. */
    @Test
    public void forTheReadme() {
        drive(PretendCar.Story.HEALTHY);
        show("shop-1");
        drive(PretendCar.Story.MISFIRE);
        show("shop-2");
        Phone.on(() -> at.open(new FindingPage(at, session.check, session.findings.get(0), session.findings)));
        show("shop-3");
        Phone.on(at::back);
        Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
        show("shop-5");
        drive(PretendCar.Story.HARD_START, 60);
        Phone.on(() -> at.open(new StartPage(at)));
        session.start = null;
        Phone.tap(at, R.string.start_ready);
        Phone.wait("result", 60, () -> session.start != null);
        show("shop-4");
    }

    private void show(String name) {
        Phone.on(() -> {
            for (TextView text : Phone.texts(at.getWindow().getDecorView())) {
                if (at.getString(R.string.report_example).contentEquals(text.getText()) && text.getParent() instanceof LinearLayout
                        && ((LinearLayout) text.getParent()).getOrientation() == LinearLayout.VERTICAL) ((View) text.getParent()).setVisibility(View.GONE);
                if (!at.getString(R.string.pretending).contentEquals(text.getText())) continue;
                View hint = text.getParent() instanceof LinearLayout && ((LinearLayout) text.getParent()).getOrientation() == LinearLayout.HORIZONTAL ? (View) text.getParent() : text;
                hint.setVisibility(View.GONE);
            }
        });
        Phone.picture(at, name, 0.6f);
    }

    @Test
    public void firstPageWithoutACar() {
        Phone.on(() -> session.pretend(null));
        Phone.wait("something in the way", 20, () -> {
            switch (session.phase) {
                case NO_BLUETOOTH: case NEEDS_PERMISSION: case BLUETOOTH_OFF: case LOCATION_OFF: case SEARCHING: case NOT_FOUND: return true;
                default: return false;
            }
        });
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            SystemClock.sleep(500);
            Phone.picture(at, tag + "-first");
        }
    }

    /** It has happened: somebody took the example with the weak battery for the own car, and sent its report around. */
    @Test
    public void nobodyTakesTheExampleForTheOwnCar() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            drive(PretendCar.Story.WEAK_BATTERY);
            String example = at.getString(R.string.pretending), loud = at.getString(R.string.report_example);
            StartResult start = new StartResult();
            start.time = session.check.time;
            start.vin = session.check.vin;
            start.grade = StartTest.Grade.VERY_WEAK;
            start.started = true;
            start.tries = 2;
            start.rest = 11.9;
            start.lowest = 7.8;
            start.after = 14.3;
            session.start = start;
            Phone.on(() -> {
                at.home();
                at.open(new HomePage(at));
            });
            Phone.picture(at, tag + "-example");
            assertTrue(Phone.all(at).contains(example));
            // No fault codes, but a car that hardly starts isn't fine
            assertFalse(Phone.all(at).contains(at.getString(Words.headline(Level.FINE))));
            assertTrue(Phone.all(at).contains(at.getString(Words.headline(Level.SOON))));
            Phone.tap(at, at.getString(R.string.start_very_weak));
            Phone.picture(at, tag + "-example-start");
            assertTrue(Phone.all(at).contains(example));
            Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
            Phone.picture(at, tag + "-example-report");
            assertTrue(Phone.all(at).contains(example));
            assertTrue(Phone.all(at).contains(loud));
            for (String text : new String[] {ReportPage.report(at, session, at, session.check, session.findings).text(), new RoadPage(at, session.check, session.findings).message()}) {
                assertTrue(text, text.substring(0, 60).contains(loud));
                assertTrue(text, text.trim().endsWith(loud));
                assertTrue(text, text.contains(at.getString(R.string.report_example_text)));
                assertTrue(text, text.contains(at.getString(Words.headline(Level.SOON))));
                assertFalse(text, text.contains(at.getString(Words.headline(Level.FINE))));
                assertFalse(text, text.contains("AUTKOTESTCAR"));
            }
        }
        // One tap leads to the real car, from every page
        Phone.tap(at, R.string.pretending_stop);
        assertFalse(session.pretending());
        assertFalse(Phone.all(at).contains(at.getString(R.string.pretending)));
        assertFalse(Phone.all(at).contains(at.getString(R.string.report_example)));

        // And who only leaves Autko finds the real car the next time, not the example
        drive(PretendCar.Story.MISFIRE);
        Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
        Phone.shell("input keyevent KEYCODE_HOME");
        Phone.wait("the end of the example", 40, () -> !session.pretending());
        at = Phone.open();
        assertFalse(Phone.all(at).contains(at.getString(R.string.pretending)));
        assertFalse(session.phase == Session.Phase.DONE);
        assertNull(session.check);
    }

    /** Somebody has installed Autko and doesn't know that it takes an adapter, or doesn't have it plugged in. */
    @Test
    public void nobodyIsLeftSearching() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> session.end());
            for (boolean first : new boolean[] {true, false}) {
                for (Session.Phase phase : new Session.Phase[] {Session.Phase.SEARCHING, Session.Phase.NOT_FOUND}) {
                    Phone.on(() -> {
                        session.store().adapter(first ? null : "F0:F1:F2:F3:F4:F5", first ? null : "OBD Autko", false);
                        session.phase = phase;
                        at.home();
                        at.open(new HomePage(at));
                    });
                    Phone.picture(at, tag + (first ? "-first-" : "-later-") + phase.name().toLowerCase(Locale.ROOT));
                    assertTrue(Phone.all(at).contains(at.getString(phase == Session.Phase.NOT_FOUND ? R.string.not_found_0
                            : first ? R.string.searching_first : R.string.searching_text)));
                    assertEquals(first, Phone.all(at).contains(at.getString(R.string.need)));
                    if (first && phase == Session.Phase.SEARCHING) {
                        Phone.tap(at, R.string.need);
                        assertTrue(Phone.all(at).contains(at.getString(R.string.need_which)));
                        Phone.picture(at, tag + "-need-1");
                        Phone.scroll(at, true);
                        Phone.picture(at, tag + "-need-2");
                        Phone.on(at::back);
                    }
                    Phone.on(at::back);
                }
            }
            Phone.on(() -> {
                session.store().adapter(null, null, false);
                session.phase = Session.Phase.IDLE;
            });
        }
    }

    /** She speaks one language and the mechanic another. */
    @Test
    public void reportInAnotherLanguage() {
        language("uk");
        drive(PretendCar.Story.MISFIRE);
        Phone.on(() -> {
            session.store().reportLanguage("");
            at.open(new ReportPage(at, session.check, session.findings));
        });
        assertTrue(Phone.all(at).contains("Двигун працює з перебоями"));
        assertTrue(Phone.all(at).contains("14,2 В"));
        Phone.tap(at, R.string.language_pl);
        Phone.picture(at, "uk-report-pl");
        assertTrue(Phone.all(at).contains("Silnik przerywa"));
        assertTrue(Phone.all(at).contains("14,2 V"));
        assertFalse(Phone.all(at).contains("Двигун"));
        // It stays like that for the next time, and the rest of Autko doesn't change
        Phone.on(at::back);
        assertTrue(Phone.all(at).contains("Двигун працює з перебоями"));
        Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
        assertTrue(Phone.all(at).contains("Silnik przerywa"));
        Phone.tap(at, R.string.language_en);
        assertTrue(Phone.all(at).contains("The engine misfires"));
        Phone.on(() -> session.store().reportLanguage(""));
    }

    @Test
    public void roadsideHelp() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            drive(PretendCar.Story.OVERHEATING);
            assertFalse("no starting test with a hot engine", Phone.all(at).contains(at.getString(R.string.start_test)));
            Phone.on(() -> session.store().assistance(""));
            Phone.tap(at, R.string.road);
            Phone.picture(at, tag + "-road");
            Phone.on(() -> session.store().assistance("+48 123 456 789"));
            Phone.on(at::back);
            Phone.tap(at, R.string.road);
            Phone.scroll(at, true);
            Phone.picture(at, tag + "-road-own");
            assertTrue(Phone.all(at).contains(at.getString(R.string.road_call_own)));
            RoadPage page = new RoadPage(at, session.check, session.findings);
            assertTrue(page.message().contains(at.getString(Words.title(Trouble.OVERHEATING))));
        }
        Phone.on(() -> session.store().assistance(""));
        assertEquals("pomoc drogowa laweta", RoadPage.search("PL", "x"));
        assertEquals("x", RoadPage.search("", "x"));
    }

    /** The adapter is out or elsewhere, but what it said is still there. */
    @Test
    public void earlierChecks() {
        Phone.on(() -> session.store().forgetEntries());
        drive(PretendCar.Story.SEVERAL);
        Check check = session.check;
        // As if it had been a real one
        session.store().add(check, session.findings, false);
        Phone.on(() -> session.end());
        for (String tag : new String[] {"en", "uk"}) {
            language(tag);
            Phone.on(() -> session.pretend(null));
            // The emulator has no adapter or no permission. What counts here is the page
            SystemClock.sleep(1000);
            Phone.on(() -> {
                session.phase = Session.Phase.SEARCHING;
                at.home();
                at.open(new HomePage(at));
            });
            Phone.picture(at, tag + "-last-1");
            Phone.tap(at, R.string.last_check);
            Phone.picture(at, tag + "-last-2");
            assertTrue(Phone.all(at).contains(at.getString(Words.title(Trouble.CATALYST))));
            Phone.tap(at, R.string.report);
            assertTrue(Phone.all(at).contains("P0420"));
            Phone.readable(at, "earlier report");
        }
        // Read from the file, as after a restart of the phone
        Store.Entry again = new Store(at).last();
        assertEquals(check.codes.toString(), again.check.codes.toString());
        assertEquals(check.values.toString(), again.check.values.toString());
        assertEquals(check.frozen.toString(), again.check.frozen.toString());
        assertEquals(check.monitors, again.check.monitors);
        assertEquals(check.vin, again.check.vin);
        assertEquals(check.volts, again.check.volts, 0.001);
        Phone.on(() -> {
            session.store().forgetEntries();
            session.phase = Session.Phase.IDLE;
        });
    }

    /** Brand, model and year, one after the other, and all the way back. */
    @Test
    public void whereTheAdapterGoes() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> {
                at.home();
                session.store().wheelRight(false);
                at.open(new SocketAskPage(at));
            });
            Phone.picture(at, tag + "-socket-1");
            Phone.tap(at, "Mitsubishi");
            Phone.picture(at, tag + "-socket-2");
            Phone.tap(at, "Space Star");
            Phone.picture(at, tag + "-socket-3");
            Phone.tap(at, at.getString(R.string.years_from, "2012"));
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_exact)));
            assertTrue(Phone.all(at).contains(at.getString(R.string.place_wheel)));
            Phone.picture(at, tag + "-socket-4");
            Phone.scroll(at, true);
            Phone.picture(at, tag + "-socket-5");
            // One step back is one question back
            Phone.on(at::back);
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_year)));
            Phone.tap(at, R.string.dont_know);
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_model_known)));
            Phone.on(at::back);
            Phone.on(at::back);
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_model)));
            Phone.tap(at, R.string.dont_know);
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_brand_known)));
            Phone.readable(at, "a brand's sockets");
            Phone.on(at::back);
            Phone.on(at::back);
            assertTrue(Phone.all(at).contains(at.getString(R.string.socket_brand)));
            Phone.tap(at, R.string.dont_know);
            Phone.picture(at, tag + "-socket-any");
            // The longest texts and every cover
            for (String[] car : new String[][] {{"Opel", "Astra"}, {"Opel", "Corsa"}, {"Dacia", "Logan"}, {"Honda", "Accord"}, {"Volkswagen", "Golf"}}) {
                for (Sockets.Model model : session.sockets().years(car[0], car[1])) {
                    Phone.on(() -> at.open(new SocketPage(at, car[0], car[1], model)));
                    Phone.readable(at, tag + " " + car[1] + " " + model.from);
                    Phone.on(at::back);
                }
            }
        }
        language("en");
        Phone.on(() -> at.open(new SocketPage(at, "Opel", null, null)));
        Phone.picture(at, "en-socket-opel");
        Phone.scroll(at, true);
        Phone.tap(at, R.string.wheel_right);
        Phone.scroll(at, false);
        Phone.picture(at, "en-socket-right");
        assertEquals(Boolean.TRUE, session.store().wheelRight());
        Phone.on(() -> session.store().wheelRight(false));
        for (String brand : session.sockets().brands()) {
            Phone.on(() -> at.open(new SocketPage(at, brand, null, null)));
            Phone.readable(at, brand);
            Phone.on(at::back);
        }
    }

    /** The engine's computer sees 14 V, and the socket only 12: a worn contact, and no reason to go to a garage without detours. */
    @Test
    public void theSocketGetsLess() {
        drive(PretendCar.Story.HEALTHY);
        Check check = new Check();
        check.time = System.currentTimeMillis();
        check.vin = "AUTKOTESTCAR00002";
        check.running = check.trusted = true;
        check.volts = 12.0;
        check.values.put(Value.RPM, 812.0);
        check.values.put(Value.VOLTAGE, 14.0);
        List<Finding> findings = Judge.findings(check, session.codes());
        assertEquals(Level.FINE, Judge.level(check, findings));
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> at.open(new ResultPage(at, new Store.Entry(check, Judge.level(check, findings)))));
            assertTrue(Phone.all(at).contains(at.getString(R.string.battery_charging)));
            assertTrue(Phone.all(at).contains(at.getString(R.string.battery_lost, Look.volts(at, 12.0))));
            assertTrue(Phone.all(at).contains(Look.volts(at, 14.0)));
            Phone.readable(at, tag + " less at the socket");
            Phone.picture(at, tag + "-lost");
            Phone.tap(at, R.string.report);
            assertTrue(Phone.all(at).contains(Look.volts(at, 12.0) + ", " + at.getString(R.string.report_lost)));
            Phone.picture(at, tag + "-lost-report");
            Phone.on(at::home);
        }
    }

    private void checked(Check check, String vin, long ago) {
        Check other = new Check();
        other.time = System.currentTimeMillis() - ago;
        other.vin = vin;
        other.volts = check.volts;
        other.running = check.running;
        other.trusted = true;
        other.codes.addAll(check.codes);
        session.store().add(other, Judge.findings(other, session.codes()), false);
    }

    /** One adapter, and the whole family's cars. */
    @Test
    public void severalCars() {
        Phone.on(() -> session.store().forgetEntries());
        drive(PretendCar.Story.HEALTHY);
        Check healthy = session.check;
        drive(PretendCar.Story.MISFIRE);
        Check misfire = session.check;
        long day = 24 * 3600 * 1000L;
        checked(healthy, "MMCXNA05AEH000001", 20 * day);
        // With only one there's nothing to choose
        Phone.on(() -> at.open(new HistoryPage(at)));
        assertFalse(Phone.all(at).contains(at.getString(R.string.history_cars)));
        assertTrue(Phone.all(at).contains("MMCXNA05AEH000001"));
        checked(healthy, "", 9 * day);
        checked(healthy, "TMBZZZ1Z000000002", 5 * day);
        checked(misfire, "TMBZZZ1Z000000003", 4 * day);
        checked(misfire, "MMCXNA05AEH000001", day);
        // A starting test before the car has said anything belongs to the check next to it
        StartResult start = new StartResult();
        start.time = System.currentTimeMillis() - day - 60000;
        start.grade = StartTest.Grade.STRONG;
        start.started = true;
        start.tries = 1;
        start.lowest = 10.3;
        session.store().add(start, false);
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> {
                session.store().carName("MMCXNA05AEH000001", "");
                at.home();
                at.open(new HistoryPage(at));
            });
            Phone.picture(at, tag + "-cars-1");
            // The starting test went well, but the car isn't fine
            assertFalse(Phone.all(at).contains(at.getString(R.string.start_strong)));
            // Two of the same brand look different, and one of a kind doesn't need its number
            assertTrue(Phone.all(at).contains("Škoda …0002"));
            assertTrue(Phone.all(at).contains("Škoda …0003"));
            assertFalse(Phone.all(at).contains("Mitsubishi …"));
            assertTrue(Phone.all(at).contains(at.getString(R.string.car_unknown)));
            Phone.on(() -> session.store().carName("MMCXNA05AEH000001", "Space Star"));
            Phone.tap(at, "Mitsubishi");
            Phone.picture(at, tag + "-cars-2");
            assertTrue(Phone.all(at).contains("Space Star"));
            assertTrue(Phone.all(at).contains(at.getString(R.string.start_test)));
            assertFalse(Phone.all(at).contains("Škoda"));
        }
        // Read from the file, as after a restart of the phone
        Store again = new Store(at);
        assertEquals(4, again.cars().size());
        assertEquals(3, again.entries("MMCXNA05AEH000001").size());
        Store.Entry last = again.last();
        assertEquals("MMCXNA05AEH000001", last.check.vin);
        assertEquals(10.3, again.start(last.check).lowest, 0.001);
        Phone.on(() -> session.pretend(null));
        String report = ReportPage.report(at, session, ReportPage.in(at, "en"), last.check, Judge.findings(last.check, session.codes())).text();
        assertTrue(report, report.contains("Space Star (Mitsubishi)"));
        assertTrue(report, report.contains("10.3"));
        // Only one of them goes
        Phone.on(() -> session.store().forgetEntries("TMBZZZ1Z000000002"));
        assertEquals(3, new Store(at).cars().size());
        assertEquals("Škoda", Cars.label(at, session, "TMBZZZ1Z000000003"));
        Phone.on(() -> session.store().forgetEntries());
        assertEquals("", session.store().carName("MMCXNA05AEH000001"));
    }

    /** What the emulator's phase wouldn't show by itself. */
    @Test
    public void everyObstacleIsExplained() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> session.end());
            for (Session.Phase phase : Session.Phase.values()) {
                if (phase == Session.Phase.DONE) continue;
                Phone.on(() -> {
                    session.phase = phase;
                    at.home();
                    at.open(new HomePage(at));
                });
                Phone.picture(at, tag + "-phase-" + phase.name().toLowerCase(Locale.ROOT));
                Phone.on(at::back);
            }
            Phone.on(() -> session.phase = Session.Phase.IDLE);
        }
    }

    /** What Autko 0.3.2 has written into the file: it judged the first moment. "Weak" from there says nothing. */
    @Test
    public void olderStartingTestsAskForANewOne() throws Exception {
        File file = new File(at.getFilesDir(), "checks.json");
        String one = "{\"time\":%d,\"grade\":\"%s\",\"tries\":1,\"started\":true,\"vin\":\"\",\"volts\":13,\"lowest\":%s,\"after\":14,\"longest\":4}";
        Phone.on(() -> session.store().forgetEntries());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(("[" + String.format(Locale.ROOT, one, 1000, "STRONG", "10.4") + "," + String.format(Locale.ROOT, one, 2000, "WEAK", "9.1") + "]").getBytes(StandardCharsets.UTF_8));
        }
        StartResult weak = null, strong = null;
        for (Store.Entry entry : new Store(at).entries("")) {
            if (entry.time == 1000) strong = entry.start;
            else weak = entry.start;
        }
        file.delete();
        assertEquals(StartTest.Grade.STRONG, strong.grade);
        assertEquals(Level.FINE, strong.level());
        assertEquals(StartTest.Grade.OLD, weak.grade);
        assertEquals(Level.FINE, weak.level());
        assertEquals(9.1, weak.deepest, 0.001);
        assertTrue(Double.isNaN(weak.lowest));
        StartResult old = weak;
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> at.open(new StartPage(at, old)));
            assertTrue(Phone.all(at).contains(at.getString(R.string.start_old)));
            Phone.readable(at, tag + " old start");
            Phone.picture(at, tag + "-start-old");
        }
    }

    @Test
    public void theLogIsThereTheNextDay() throws Exception {
        File folder = new File(at.getFilesDir(), "logs");
        folder.mkdirs();
        for (int day = 1; day <= 12; day++) {
            try (FileOutputStream out = new FileOutputStream(new File(folder, day * 86400000L + ".txt"))) {
                out.write(("   1.00  ATRV → " + day + ".5V\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        drive(PretendCar.Story.HEALTHY);
        Phone.on(session.logs::keep);
        Phone.wait("written", 10, () -> new File(folder, session.log.start() + ".txt").isFile() && folder.list().length == 8);
        String text = session.logs.text();
        // The newest ones, and this time once and not twice
        assertTrue(text, text.contains("ATRV → 12.5V") && text.contains("==== 1970-01-13"));
        assertFalse(text, text.contains("ATRV → 5.5V"));
        assertEquals(8, text.split("==== \\d").length - 1);
        for (File each : folder.listFiles()) each.delete();
    }

    /** Somebody has tested an adapter with 0.3.2 already, and the numbers stay the same after an update. */
    @Test
    public void anUpdateDoesntChangeAKnownAdapter() {
        SharedPreferences settings = at.getSharedPreferences("autko", Context.MODE_PRIVATE);
        String known = "00:00:00:00:00:01", fresh = "00:00:00:00:00:02";
        assertTrue(settings.contains("usual"));
        settings.edit().remove("usual").putString("about " + known, "").commit();
        assertEquals(0.9, new Store(at).assumed(known, 1), 0.0001);
        assertEquals(1, new Store(at).assumed(fresh, 1), 0.0001);
        // The next change doesn't touch it, either. And one that measures right gets nothing
        assertEquals(1, new Store(at).assumed(fresh, 1.3), 0.0001);
        assertEquals(0, new Store(at).assumed(known, 0), 0.0001);
        settings.edit().remove("about " + known).remove("assumed " + known).remove("assumed " + fresh).commit();
    }

    /** The graphs, with the past of the examples, in all languages. */
    @Test
    public void overTime() {
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            for (PretendCar.Story story : tag.equals("en") ? new PretendCar.Story[] {PretendCar.Story.HEALTHY, PretendCar.Story.WEAK_BATTERY, PretendCar.Story.SEVERAL} : new PretendCar.Story[] {PretendCar.Story.WEAK_BATTERY}) {
                drive(story);
                String name = tag + "-over-" + story.name().toLowerCase(Locale.ROOT);
                // Worth a word on the first page, but only if something changes
                String fading = at.getString(R.string.tr_fading);
                assertEquals(story == PretendCar.Story.WEAK_BATTERY, Phone.all(at).contains(fading));
                Phone.on(() -> at.open(new OverPage(at, session.check)));
                Phone.picture(at, name + "-1");
                Phone.readable(at, name);
                assertEquals(story == PretendCar.Story.WEAK_BATTERY, Phone.all(at).contains(fading));
                assertTrue(Phone.all(at).contains(at.getString(R.string.drives)));
                Phone.on(() -> at.open(new DrivePage(at, session.drives(session.check).get(19), true)));
                Phone.picture(at, name + "-2");
                Phone.readable(at, name + " drive");
                // A finger on a graph
                Phone.on(() -> {
                    GraphView graph = graph(at.getWindow().getDecorView());
                    long now = SystemClock.uptimeMillis();
                    for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) graph.dispatchTouchEvent(MotionEvent.obtain(now, now, action, graph.getWidth() / 2f, 40, 0));
                });
                Phone.picture(at, name + "-3");
                Phone.on(at::home);
                // The report has them, too, as pictures and as text
                Phone.on(() -> at.open(new ReportPage(at, session.check, session.findings)));
                assertTrue(Phone.all(at).contains(at.getString(R.string.over)));
                String report = ReportPage.report(at, session, at, session.check, session.findings).text();
                assertTrue(report, report.contains(at.getString(R.string.over_charging) + " (" + Look.unit(at, "V") + ")"));
                assertEquals(report, story == PretendCar.Story.WEAK_BATTERY, report.contains(fading));
                Phone.on(at::home);
            }
        }
    }

    private static GraphView graph(View view) {
        if (view instanceof GraphView) return (GraphView) view;
        for (int i = 0; view instanceof ViewGroup && i < ((ViewGroup) view).getChildCount(); i++) {
            GraphView graph = graph(((ViewGroup) view).getChildAt(i));
            if (graph != null) return graph;
        }
        return null;
    }

    /** The first real drives of a real car: too few to say anything, and that's what it says. */
    @Test
    public void theFirstDrives() {
        String vin = "TMBZZZ1Z000000009";
        Check check = new Check();
        check.time = System.currentTimeMillis();
        check.vin = vin;
        check.volts = 14.2;
        check.running = check.trusted = true;
        Phone.on(() -> {
            session.pretend(null);
            session.end();
            session.store().forgetEntries();
            session.drives.forget();
            session.store().add(check, Judge.findings(check, session.codes()), false);
        });
        long begin = System.currentTimeMillis() - 5 * 3600000L;
        List<Value> columns = Arrays.asList(Value.RPM, Value.SPEED, Value.COOLANT, Value.TRIM_LONG_1);
        for (int drive = 0; drive < 3; drive++) {
            for (int s = 0; s <= 1200; s += 5) session.drives.add(vin, false, begin + drive * 3600000L + s * 1000L, columns, new double[] {14.2, 900 + s % 700, s % 90, Math.min(90, 12 + s / 5.0), -11.7});
            session.drives.end();
            int done = drive + 1;
            Phone.on(() -> at.open(new OverPage(at, check)));
            String all = Phone.all(at);
            assertTrue(all, all.contains(at.getString(R.string.over_early, done, 8)));
            assertEquals(all, done == 3, all.contains(at.getString(R.string.tr_rich)));
            assertTrue(all, all.contains(at.getString(R.string.over_early_start, 0, 8)));
            if (done == 1) Phone.picture(at, "over-first-1");
            Phone.on(at::home);
        }
        assertEquals(Level.LATER, session.today(check, Level.FINE));
        Phone.on(() -> at.open(new OverPage(at, check)));
        Phone.picture(at, "over-first-2");
        Phone.on(() -> at.open(new DrivePage(at, session.drives(check).get(0), false)));
        Phone.picture(at, "over-first-3");
        assertTrue(Phone.all(at).contains(at.getString(R.string.drive_table)));
        Phone.on(at::home);
        // Off and on again
        Phone.on(() -> at.open(new OverPage(at, check)));
        Phone.tap(at, R.string.drives_off);
        assertTrue(Phone.all(at).contains(at.getString(R.string.drives_are_off)));
        assertFalse(session.store().remembers());
        Phone.tap(at, R.string.drives_on);
        assertTrue(session.store().remembers());
        // Without the car its drives go, too
        Phone.on(() -> {
            session.store().forgetEntries(vin);
            session.drives.forget(vin);
        });
        assertTrue(session.drives(check).isEmpty());
        Phone.on(at::home);
    }

    /** Two cars in the same yard, and two adapters with the same name: the names of the cars tell them apart. */
    @Test
    public void whichCar() {
        BluetoothManager manager = at.getSystemService(BluetoothManager.class);
        // The older emulator has no Bluetooth
        if (manager == null || manager.getAdapter() == null) return;
        String hers = "00:11:22:33:4F:A1", his = "00:11:22:33:7C:02";
        Phone.on(() -> {
            session.pretend(null);
            session.end();
            session.store().visits(hers, "MMCXNA05AEH000001");
            session.store().carName("MMCXNA05AEH000001", "Space Star");
            session.nearby = Arrays.asList(new Finder.Near(manager.getAdapter().getRemoteDevice(his), "IOS-Vlink", false, -58),
                    new Finder.Near(manager.getAdapter().getRemoteDevice(hers), "IOS-Vlink", false, -61));
            session.phase = Session.Phase.CHOOSE;
        });
        for (String tag : new String[] {"en", "pl", "uk"}) {
            language(tag);
            Phone.on(() -> {
                session.phase = Session.Phase.CHOOSE;
                at.home();
                at.open(new HomePage(at));
            });
            String all = Phone.all(at);
            assertTrue(all, all.contains("Space Star\nIOS-Vlink …4F:A1\n"));
            assertTrue(all, all.contains("IOS-Vlink\n…7C:02\n"));
            Phone.picture(at, tag + "-which-car");
            Phone.on(at::home);
        }
        Phone.on(() -> {
            session.store().visits(hers, "");
            session.store().visits(his, "");
            session.store().carName("MMCXNA05AEH000001", "");
            session.end();
        });
    }
}
