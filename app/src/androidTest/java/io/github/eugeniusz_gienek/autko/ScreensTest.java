package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;
import io.github.eugeniusz_gienek.autko.car.PretendCar;
import io.github.eugeniusz_gienek.autko.car.Recording;
import io.github.eugeniusz_gienek.autko.car.Sockets;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Trouble;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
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
                assertTrue(name, words.contains(at.getString(Words.headline(Judge.level(session.check, session.findings)))));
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
            Phone.on(() -> at.open(new LivePage(at)));
            SystemClock.sleep(1200);
            Phone.picture(at, tag + "-live");
            assertTrue(session.taken);
            Phone.on(at::back);
            Phone.wait("live values end", 10, () -> !session.taken);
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
}
