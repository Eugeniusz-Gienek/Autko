package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class WatchTest {
    private static final class Somebody implements Watch.Where {
        final long end;
        final List<String> happened = new ArrayList<>();
        final List<double[]> rows = new ArrayList<>();
        StartTest start;
        List<Value> columns;
        int looks;

        Somebody(int seconds) {
            end = now() + seconds * 1000L;
        }

        @Override
        public boolean over() {
            return now() > end || rows.size() >= 2;
        }

        @Override
        public long now() {
            return System.nanoTime() / 1_000_000;
        }

        @Override
        public void sleep(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public StartTest test() {
            return StartTest.with(true, 0, 0);
        }

        @Override
        public void volts(double volts) {
            looks++;
        }

        @Override
        public void started(StartTest test) {
            start = test;
            happened.add("started");
        }

        @Override
        public void drives(List<Value> columns, double[] row) {
            this.columns = columns;
            rows.add(row);
            happened.add("drives");
        }

        @Override
        public void stands() {
            happened.add("stands");
        }

        @Override
        public void stopped() {
            happened.add("stopped");
        }

        @Override
        public void asleep() {
            happened.add("asleep");
        }
    }

    /** Nobody has told Autko that the engine is about to be started. It notices by itself, and measures it. */
    @Test
    public void noticesTheStart() throws IOException {
        for (PretendCar.Story story : new PretendCar.Story[] {PretendCar.Story.HEALTHY, PretendCar.Story.HARD_START}) {
            PretendCar car = new PretendCar(story, 3);
            Elm elm = new Elm(car, new Log());
            elm.begin();
            elm.greetCar();
            Set<Value> has = Check.supported(elm);
            Somebody somebody = new Somebody(45);
            car.startSoon();
            new Watch(elm, has, somebody).run(false);
            assertEquals(somebody.happened.toString(), "started", somebody.happened.get(0));
            assertEquals("drives", somebody.happened.get(1));
            StartResult result = StartResult.of(somebody.start, 5, true, 0, 0);
            assertEquals(story == PretendCar.Story.HEALTHY ? 1 : 4, result.tries);
            assertTrue(result.started);
            assertEquals(StartTest.Grade.STRONG, result.grade);
            assertEquals(12.6, result.rest, 0.11);
            assertEquals(Value.RPM, somebody.columns.get(0));
            assertTrue(somebody.columns.contains(Value.COOLANT));
            assertEquals(14.3, somebody.rows.get(1)[0], 0.11);
            assertEquals(820, somebody.rows.get(1)[1], 20);
        }
    }

    /** An old ELM327 said 13.5 V with 12.5 V, and Autko asked the car ten times a second if its engine really doesn't run. */
    @Test
    public void highVoltageIsNoReasonToAskAgainAndAgain() throws IOException {
        PretendCar car = new PretendCar(PretendCar.Story.HEALTHY, 3);
        car.error = 1.5;
        Log log = new Log();
        Elm elm = new Elm(car, log);
        elm.begin();
        elm.greetCar();
        Set<Value> has = Check.supported(elm);
        int before = log.text().split("010C", -1).length;
        Somebody somebody = new Somebody(6);
        new Watch(elm, has, somebody).run(false);
        assertTrue(somebody.happened.toString(), somebody.happened.isEmpty());
        assertTrue("" + somebody.looks, somebody.looks > 30);
        assertEquals(1, log.text().split("010C", -1).length - before);
        // It still notices the start
        car.startSoon();
        somebody = new Somebody(20);
        new Watch(elm, has, somebody).run(false);
        assertEquals("[started, drives, drives]", somebody.happened.toString());
    }

    /** That's when the session may ask for the codes, because nobody is about to start the engine. */
    @Test
    public void tellsWhenNothingHappens() throws IOException {
        Elm elm = new Elm(new PretendCar(PretendCar.Story.HEALTHY, 3), new Log());
        elm.begin();
        elm.greetCar();
        Somebody somebody = new Somebody(12);
        new Watch(elm, Check.supported(elm), somebody).run(false);
        assertEquals("[stands]", somebody.happened.toString());
    }

    @Test
    public void aCarThatDoesNothingGetsLeftAlone() throws IOException {
        Elm elm = new Elm(new PretendCar(PretendCar.Story.HEALTHY, 3), new Log());
        elm.begin();
        elm.greetCar();
        Somebody somebody = new Somebody(4);
        new Watch(elm, Check.supported(elm), somebody).run(false);
        assertTrue(somebody.happened.toString(), somebody.happened.isEmpty());
        assertTrue("" + somebody.looks, somebody.looks > 30);
    }
}
