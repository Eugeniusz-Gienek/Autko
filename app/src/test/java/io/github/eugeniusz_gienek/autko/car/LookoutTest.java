package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Everything looks good" is only true as long as it is. */
public class LookoutTest {
    private static final double NOTHING = Double.NaN;

    private static Check check(double volts, boolean running) {
        Check check = new Check();
        check.volts = volts;
        check.running = running;
        check.trusted = true;
        return check;
    }

    /** Every five seconds, for so many seconds. When it wants another look, or -1. */
    private static int wants(Lookout lookout, Check known, int seconds, double volts, double car, boolean running) {
        for (int s = 5; s <= seconds; s += 5) if (lookout.due(1000000 + s * 1000L, known, volts, car, running)) return s;
        return -1;
    }

    private static Lookout fresh() {
        Lookout lookout = new Lookout();
        lookout.looked(1000000);
        return lookout;
    }

    @Test
    public void theAlternatorGivesUp() {
        // Two minutes, and not five or thirty
        assertEquals(125, wants(fresh(), check(14.1, true), 1000, 11.9, NOTHING, true));
        assertEquals(125, wants(fresh(), check(14.1, true), 1000, 11.9, 11.8, true));
        // And when it works again
        assertEquals(125, wants(fresh(), check(11.9, true), 1000, 14.1, NOTHING, true));
        assertEquals(125, wants(fresh(), check(14.1, true), 1000, 15.9, NOTHING, true));
        // Without a change every five minutes
        assertEquals(300, wants(fresh(), check(14.1, true), 1000, 14.0, NOTHING, true));
    }

    @Test
    public void noAlarmForNothing() {
        // On purpose, to save fuel
        assertEquals(-1, wants(fresh(), check(14.1, true), 295, 12.6, NOTHING, true));
        // Right at the limit it would go to and fro
        assertEquals(-1, wants(fresh(), check(12.6, false), 295, 12.3, NOTHING, false));
        assertEquals(-1, wants(fresh(), check(12.35, false), 295, 12.3, NOTHING, false));
        // Only for a moment, again and again
        Lookout lookout = fresh();
        Check known = check(14.1, true);
        for (int s = 5; s < 300; s += 5) assertFalse(lookout.due(1000000 + s * 1000L, known, s % 100 == 0 ? 14.0 : 11.9, NOTHING, true));
        // The adapter doesn't say anything
        assertEquals(-1, wants(fresh(), known, 295, NOTHING, NOTHING, true));
        // Less arrives at the adapter, but the car is fine. The same when nobody has asked the car
        Check corroded = check(12.0, true);
        corroded.values.put(Value.VOLTAGE, 14.0);
        assertEquals(-1, wants(fresh(), corroded, 295, 12.0, 14.0, true));
        assertEquals(-1, wants(fresh(), corroded, 295, 12.0, NOTHING, true));
        assertEquals(125, wants(fresh(), corroded, 295, 12.0, 11.9, true));
    }

    @Test
    public void theBatteryGetsEmptyWithTheLightsOn() {
        assertEquals(35, wants(fresh(), check(12.6, false), 295, 11.8, NOTHING, false));
    }

    @Test
    public void theEngineStartsOrStops() {
        assertEquals(5, wants(fresh(), check(12.6, false), 295, 14.1, NOTHING, true));
        assertEquals(5, wants(fresh(), check(14.1, true), 295, 12.6, NOTHING, false));
        Lookout lookout = fresh();
        lookout.soon();
        assertEquals(5, wants(lookout, check(12.6, false), 295, 12.6, NOTHING, false));
    }

    @Test
    public void asksForTheCodesNowAndThen() {
        Lookout lookout = fresh();
        int asked = 0;
        for (int s = 5; s <= 300; s += 5) if (lookout.codes(1000000 + s * 1000L)) asked++;
        assertEquals(10, asked);
    }

    @Test
    public void oneQuestionShowsWhetherThereAreOtherCodes() throws Exception {
        String healthy = memory(PretendCar.Story.HEALTHY), misfire = memory(PretendCar.Story.MISFIRE), several = memory(PretendCar.Story.SEVERAL);
        assertEquals(healthy, memory(PretendCar.Story.WEAK_BATTERY));
        assertFalse(healthy.equals(misfire));
        assertFalse(misfire.equals(several));
        Elm elm = new Elm(new PretendCar(PretendCar.Story.MISFIRE, 0), new Log());
        elm.begin();
        elm.greetCar();
        assertEquals(misfire, Check.memory(elm));
        // Two computers, in any order
        assertEquals(Check.memory(two("7E8068107E50000\r7E9060000000000")), Check.memory(two("7E9060000000000\r7E8068107E50000")));
    }

    private static Elm two(String answer) {
        Elm elm = new Elm(new Script("0101", answer, "ATDPN", "A6", "0100", "7E8064100BE3EA813"), new Log());
        try {
            elm.greetCar();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return elm;
    }

    private static String memory(PretendCar.Story story) throws Exception {
        Elm elm = new Elm(new PretendCar(story, 0), new Log());
        elm.begin();
        return Check.of(elm, null, step -> { }).memory;
    }

    /** The alternator was broken, and now the car is parked. "Not being charged" isn't the news any more. */
    @Test
    public void afterTheDrive() throws Exception {
        Elm elm = new Elm(new PretendCar(PretendCar.Story.NOT_CHARGING, 0), new Log());
        elm.begin();
        Check driving = Check.of(elm, null, step -> { });
        driving.trusted = true;
        assertEquals(Battery.NOT_CHARGING, driving.battery());
        Check later = driving.resting(11.8);
        assertFalse(later.running);
        assertEquals(Battery.LOW, later.battery());
        assertEquals(Battery.FULL, driving.resting(12.7).battery());
        assertEquals(driving.codes.toString(), later.codes.toString());
        assertEquals(driving.vin, later.vin);
        assertTrue(Double.isNaN(later.value(Value.RPM)));
        assertTrue(later.values.containsKey(Value.COOLANT));
        // A corroded socket stays one, and the battery is fine
        driving = check(12.0, true);
        driving.values.put(Value.VOLTAGE, 14.0);
        assertEquals(Battery.FULL, driving.resting(10.6).battery());
        assertEquals(12.6, driving.resting(10.6).best(), 0.001);
    }
}
