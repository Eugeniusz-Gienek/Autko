package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StartTestTest {
    /** Volts, and for how many tenths of a second. */
    private static StartTest run(double... pairs) {
        StartTest test = new StartTest();
        long now = 0;
        for (int i = 0; i < pairs.length; i += 2) {
            for (int n = 0; n < pairs[i + 1]; n++) test.add(now += 100, pairs[i]);
        }
        return test;
    }

    @Test
    public void good() {
        StartTest test = run(12.6, 30, 12.3, 10, 10.6, 8, 12.4, 5, 14.2, 50);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(1, test.attempts.size());
        assertEquals(10.6, test.lowest(), 0.001);
        assertEquals(14.2, test.after(), 0.001);
        assertEquals(StartTest.Grade.STRONG, test.grade(20));
        assertTrue(test.done(20000));
    }

    @Test
    public void fiveTriesWithAGoodBattery() {
        StartTest test = run(12.5, 30, 10.3, 15, 12.3, 20, 10.2, 15, 12.3, 20, 10.2, 15, 12.2, 20, 10.1, 15, 12.2, 20, 10.2, 12, 14.0, 50);
        assertEquals(5, test.attempts.size());
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(StartTest.Grade.STRONG, test.grade(5));
    }

    @Test
    public void weak() {
        assertEquals(StartTest.Grade.WEAK, run(12.2, 30, 8.9, 20, 13.8, 50).grade(20));
        assertEquals(StartTest.Grade.VERY_WEAK, run(11.9, 30, 6.8, 20, 11.7, 50).grade(20));
        // The same in the cold is fine
        assertEquals(StartTest.Grade.FAIR, run(12.4, 30, 9.2, 20, 13.8, 50).grade(0));
        assertEquals(StartTest.Grade.WEAK, run(12.4, 30, 9.2, 20, 13.8, 50).grade(20));
    }

    /** It shows 12.8 V where there are 13.7 V. Nobody shall be told that the engine doesn't run. */
    @Test
    public void noticesTheEngineWithAnAdapterThatMeasuresTooLow() {
        double[][] steps = {{11.7, 30}, {9.6, 10}, {11.5, 5}, {12.8, 60}};
        for (boolean trusted : new boolean[] {false, true}) {
            StartTest test = StartTest.with(trusted, 0, 0);
            long millis = 0;
            for (double[] step : steps) for (int i = 0; i < step[1]; i++) test.add(millis += 100, step[0]);
            assertEquals(trusted ? StartTest.State.READY : StartTest.State.STARTED, test.state());
            StartResult result = StartResult.of(test, 20, trusted, 0, 0);
            assertEquals(!trusted, result.about);
            assertEquals(trusted ? 0 : 1.0, result.doubt, 0.001);
        }
        // The battery alone, recovering after a try, isn't an engine
        StartTest test = StartTest.with(false, 0, 0);
        long millis = 0;
        for (double[] step : new double[][] {{11.7, 30}, {9.6, 10}, {11.9, 60}}) for (int i = 0; i < step[1]; i++) test.add(millis += 100, step[0]);
        assertEquals(StartTest.State.READY, test.state());
    }

    /** The car says 2 V more than what arrives at the adapter. So 8.1 V were 10.1 V, and that's no weak battery. */
    @Test
    public void nobodyBuysABatteryBecauseOfACorrodedSocket() {
        assertEquals(StartTest.Grade.VERY_WEAK, StartResult.of(run(10.6, 30, 7.1, 10, 10.4, 5, 12.2, 50), 20, true, 0, 0).grade);
        for (boolean trusted : new boolean[] {false, true}) {
            StartResult result = StartResult.of(run(10.6, 30, 8.1, 10, 10.4, 5, 12.2, 50), 20, trusted, 0, 2);
            assertEquals(StartTest.Grade.UNSURE, result.grade);
            assertFalse(result.weak());
            assertTrue(result.about);
            assertEquals(trusted ? 2 : 3, result.doubt, 0.001);
        }
        // This one is weak anyway
        assertTrue(StartResult.of(run(10.6, 30, 5.1, 10, 10.4, 5, 12.2, 50), 20, true, 0, 2).weak());
        // It's noticed that the engine runs, too
        StartTest test = StartTest.with(true, 0, 2);
        long millis = 0;
        for (double[] step : new double[][] {{10.6, 30}, {8.1, 10}, {10.4, 5}, {12.2, 60}}) for (int i = 0; i < step[1]; i++) test.add(millis += 100, step[0]);
        assertEquals(StartTest.State.STARTED, test.state());
    }

    @Test
    public void startWithTheUsualAdded() {
        // An older Autko has added 0.9 V, and that's no reason for more doubt
        assertTrue(StartResult.of(run(12.6, 30, 10.2, 10, 12.4, 5, 14.2, 50), 20, false, 0.9, 0).probablyFine());
        // Shown with 1 V more than measured. As good as it looks, or a little weak: nobody knows
        StartResult result = StartResult.of(run(12.6, 30, 10.2, 10, 12.4, 5, 14.2, 50), 20, false, 1.0, 0);
        assertEquals(StartTest.Grade.UNSURE, result.grade);
        assertEquals(0, result.doubt, 0.001);
        assertTrue(result.about);
        assertTrue(result.probablyFine());
        assertEquals(Level.FINE, result.level());
        // Strong even without
        assertEquals(StartTest.Grade.STRONG, StartResult.of(run(12.6, 30, 11.1, 10, 12.4, 5, 14.2, 50), 20, false, 1.0, 0).grade);
        // Weak even with
        assertEquals(StartTest.Grade.WEAK, StartResult.of(run(12.6, 30, 9.0, 10, 12.4, 5, 14.2, 50), 20, false, 1.0, 0).grade);
    }

    @Test
    public void unsureWithAnAdapterThatNobodyHasCompared() {
        StartTest test = run(11.7, 30, 9.3, 20, 11.5, 5, 13.3, 50);
        assertEquals(StartTest.Grade.WEAK, StartResult.of(test, 20, true, 0, 0).grade);
        StartResult result = StartResult.of(test, 20, false, 0, 0);
        assertEquals(StartTest.Grade.UNSURE, result.grade);
        assertEquals(Level.LATER, result.level());
        assertEquals(StartTest.Grade.VERY_WEAK, StartResult.of(run(11.7, 30, 6.5, 20, 13.3, 50), 20, false, 0, 0).grade);
        assertEquals(1, result.tries);
        assertEquals(1.9, result.longest, 0.11);
        assertTrue(result.started);
    }

    @Test
    public void nothingHappens() {
        StartTest test = run(12.6, 30, 12.1, 50, 12.0, 50);
        assertEquals(StartTest.State.READY, test.state());
        assertEquals(0, test.attempts.size());
    }

    @Test
    public void tooQuickToSee() {
        StartTest test = run(12.6, 30, 14.1, 50);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(StartTest.Grade.TOO_QUICK, test.grade(20));
    }

    @Test
    public void engineWasOnAlready() {
        assertTrue(run(14.1, 30).alreadyRunning());
    }

    /** Volts, and for how many milliseconds. With a sample every 30 ms, like a Vgate iCar Pro S does it. */
    private static StartTest fast(double... pairs) {
        StartTest test = new StartTest();
        double now = 0, end = 0;
        for (int i = 0; i < pairs.length; i += 2) {
            for (end += pairs[i + 1]; now < end; now += 30) test.add((long) now, pairs[i]);
        }
        return test;
    }

    /**
     * The first real car, on 30 December 2026: 9.1 V in the first moment, just driven, and an alternator that took its time.
     * Autko 0.3.2 said "weak battery" and "4 seconds".
     */
    @Test
    public void theFirstMomentDoesntMakeABatteryWeak() {
        StartTest test = fast(13.0, 3000, 9.1, 90, 10.2, 120, 10.7, 700, 12.1, 200, 12.3, 2900, 13.2, 300, 14.0, 6000);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(1, test.attempts.size());
        assertEquals(9.1, test.deepest(), 0.001);
        assertEquals(10.7, test.lowest(), 0.1);
        assertEquals(StartTest.Grade.STRONG, test.grade(13));
        StartResult result = StartResult.of(test, 13, true, 0, 0);
        assertEquals(0.9, result.longest, 0.1);
        assertEquals(Level.FINE, result.level());
        assertTrue(result.fresh());
        // The picture shows the dip, and isn't larger than it has to be
        double lowest = 99;
        for (double[] point : result.curve) lowest = Math.min(lowest, point[1]);
        assertEquals(9.1, lowest, 0.001);
        assertTrue(result.curve.size() <= 260);
        assertEquals(0, result.curve.get(0)[0], 0.05);
        // The message can't hold a picture, but it has the same dip
        assertEquals(0.2, result.every(), 0.001);
        double[] even = result.even(0.2);
        assertTrue(even.length > 30 && even.length <= 62);
        assertEquals(13.0, even[0], 0.001);
        assertEquals(9.1, Math.min(even[4], even[5]), 0.001);
        assertEquals(14.0, even[even.length - 1], 0.001);
    }

    @Test
    public void aWeakOneStaysWeak() {
        // It turns slowly and long
        StartTest test = fast(12.3, 3000, 7.0, 90, 8.6, 2500, 11.6, 500, 13.9, 5000);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(StartTest.Grade.WEAK, test.grade(13));
        assertEquals(1, test.attempts.size());
        // Two waves in every turn of a cylinder are normal, and don't make it worse than it is
        StartTest waves = new StartTest();
        for (long now = 0; now < 3000; now += 30) waves.add(now, 12.5);
        for (long now = 3000; now < 4500; now += 30) waves.add(now, 10.0 + 0.7 * Math.sin(now / 20.0));
        for (long now = 4500; now < 9000; now += 30) waves.add(now, 14.0);
        assertEquals(1, waves.attempts.size());
        assertEquals(10.0, waves.lowest(), 0.25);
        assertEquals(StartTest.Grade.FAIR, waves.grade(20));
    }

    @Test
    public void turnsLongBeforeItCatches() {
        StartResult result = StartResult.of(fast(12.6, 3000, 8.5, 90, 10.6, 4000, 12.2, 500, 14.1, 6000), 10, true, 0, 0);
        assertEquals(StartTest.Grade.STRONG, result.grade);
        assertEquals(4.1, result.longest, 0.1);
        assertTrue(result.slow());
        assertEquals(Level.LATER, result.level());
    }

    @Test
    public void triesInAWarmCar() {
        // After driving it rests high, and never gets back there between the tries. Still three, not one long one
        StartTest test = fast(13.1, 3000, 8.8, 90, 10.6, 1200, 12.0, 1500, 8.8, 90, 10.5, 1200, 11.9, 1500, 8.8, 90, 10.5, 900, 12.0, 300, 13.4, 5000);
        assertEquals(3, test.attempts.size());
        assertEquals(StartTest.State.STARTED, test.state());
        for (StartTest.Attempt attempt : test.attempts) assertEquals(1.2, attempt.millis / 1000.0, 0.3);
        assertEquals(Level.SOON, StartResult.of(test, 10, true, 0, 0).level());
    }

    @Test
    public void lightsArentAStarter() {
        assertEquals(0, fast(12.8, 3000, 12.3, 400, 12.0, 400, 11.8, 4000, 11.6, 3000).attempts.size());
    }

    @Test
    public void givesUpInTheMiddleOfATry() {
        StartResult result = StartResult.of(fast(12.4, 3000, 7.5, 90, 8.0, 3000), 10, true, 0, 0);
        assertEquals(StartTest.Grade.VERY_WEAK, result.grade);
        assertEquals(1, result.tries);
        assertEquals(false, result.started);
    }

    @Test
    public void slowAdapters() {
        // Four times a second, and one that only gets a single look at it
        StartTest test = new StartTest();
        double[] volts = {12.6, 12.6, 12.6, 12.6, 12.6, 12.6, 12.6, 12.6, 9.0, 10.5, 10.6, 10.7, 12.3, 12.3, 14.0, 14.0, 14.0};
        for (int i = 0; i < volts.length; i++) test.add(i * 250, volts[i]);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(10.6, test.lowest(), 0.11);
        test = new StartTest();
        volts = new double[] {12.6, 12.6, 12.6, 12.6, 12.6, 12.6, 9.0, 12.3, 12.3, 14.0, 14.0, 14.0};
        for (int i = 0; i < volts.length; i++) test.add(i * 700, volts[i]);
        assertEquals(StartTest.State.STARTED, test.state());
        assertEquals(StartTest.Grade.TOO_QUICK, test.grade(20));
        assertEquals(9.0, test.deepest(), 0.001);
    }

    @Test
    public void limits() {
        assertEquals(9.6, StartTest.limit(Double.NaN), 0.001);
        assertEquals(9.6, StartTest.limit(25), 0.001);
        assertEquals(9.1, StartTest.limit(0), 0.001);
        assertEquals(8.5, StartTest.limit(-18), 0.001);
        assertEquals(8.5, StartTest.limit(-30), 0.001);
    }

    @Test
    public void pretendCarsStart() throws Exception {
        for (PretendCar.Story story : new PretendCar.Story[] {PretendCar.Story.HEALTHY, PretendCar.Story.WEAK_BATTERY, PretendCar.Story.HARD_START}) {
            PretendCar car = new PretendCar(story, 0);
            StartTest test = new StartTest();
            car.startSoon();
            long start = System.currentTimeMillis();
            while (!test.done(System.currentTimeMillis()) && System.currentTimeMillis() - start < 40000) {
                test.add(System.currentTimeMillis(), car.volts());
                Thread.sleep(100);
            }
            assertEquals(story.name(), StartTest.State.STARTED, test.state());
            assertEquals(story.name(), story == PretendCar.Story.HARD_START ? 4 : story == PretendCar.Story.WEAK_BATTERY ? 2 : 1, test.attempts.size());
            assertEquals(story.name(), story == PretendCar.Story.WEAK_BATTERY ? StartTest.Grade.VERY_WEAK : StartTest.Grade.STRONG, test.grade(11));
        }
    }
}
