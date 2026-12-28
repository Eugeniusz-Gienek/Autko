package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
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

    @Test
    public void unsureWithAnAdapterThatNobodyHasCompared() {
        StartTest test = run(11.7, 30, 9.3, 20, 11.5, 5, 13.3, 50);
        assertEquals(StartTest.Grade.WEAK, StartResult.of(test, 20, true).grade);
        StartResult result = StartResult.of(test, 20, false);
        assertEquals(StartTest.Grade.UNSURE, result.grade);
        assertEquals(Level.LATER, result.level());
        assertEquals(StartTest.Grade.VERY_WEAK, StartResult.of(run(11.7, 30, 6.5, 20, 13.3, 50), 20, false).grade);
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
