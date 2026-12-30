package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class TrendTest {
    private static final long DAY = 24 * 3600 * 1000L;

    /** Half an hour, twice a week, a healthy car. */
    private static List<Drive> drives(int count, BiConsumer<Integer, Drive> change) {
        List<Drive> all = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Drive drive = new Drive();
            drive.began = 1_800_000_000_000L + i * 3 * DAY;
            drive.seconds = 1800;
            // Real numbers are never the same twice
            double noise = Math.sin(i * 12.9898) * 0.5;
            drive.charging = 14.2 + 0.2 * noise;
            drive.trim = 3 + 3 * noise;
            drive.hottest = 92 + 3 * noise;
            drive.rest = 12.5 + 0.15 * noise;
            drive.lowest = 10.5 + 0.3 * noise;
            drive.outside = 5 + 8 * noise;
            change.accept(i, drive);
            all.add(drive);
        }
        return all;
    }

    private static Trend of(Trend.Kind kind, List<Drive> drives) {
        for (Trend trend : Trend.of(drives)) if (trend.kind == kind) return trend;
        throw new AssertionError();
    }

    @Test
    public void aHealthyCarIsSteady() {
        for (int count = 8; count < 60; count++) {
            for (Trend trend : Trend.of(drives(count, (i, d) -> { }))) {
                assertEquals(count + " " + trend.kind, Trend.Says.STEADY, trend.says);
                assertEquals(Level.FINE, trend.level);
                assertEquals(count, trend.points.size());
            }
        }
    }

    @Test
    public void saysNothingTooEarly() {
        for (Trend trend : Trend.of(new ArrayList<>())) assertEquals(Trend.Says.EARLY, trend.says);
        // As bad as it may look
        for (Trend trend : Trend.of(drives(2, (i, d) -> { d.trim = -30; d.hottest = 40; d.lowest = 7; d.charging = 12; d.rest = 11.5; }))) assertEquals(Trend.Says.EARLY, trend.says);
        assertEquals(Trend.Says.EARLY, of(Trend.Kind.CHARGING, drives(7, (i, d) -> d.charging = 14.4 - 0.3 * i)).says);
        // One odd drive, or two
        for (Trend trend : Trend.of(drives(12, (i, d) -> { if (i > 9) { d.trim = -30; d.hottest = 40; d.lowest = 7; d.charging = 12; d.rest = 11.5; } }))) assertEquals(trend.kind.name(), Trend.Says.STEADY, trend.says);
    }

    /** The first real car: -11.7 %, drive after drive. */
    @Test
    public void theMixture() {
        Trend trend = of(Trend.Kind.TRIM, drives(3, (i, d) -> d.trim = -11.7 + 0.4 * i));
        assertEquals(Trend.Says.TOO_RICH, trend.says);
        assertEquals(Level.LATER, trend.level);
        assertEquals(-11.3, trend.recent, 0.001);
        assertEquals(Trend.Says.TOO_LEAN, of(Trend.Kind.TRIM, drives(10, (i, d) -> { if (i > 5) d.trim = 14; })).says);
        assertEquals(Level.SOON, of(Trend.Kind.TRIM, drives(10, (i, d) -> { if (i > 5) d.trim = 22; })).level);
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.TRIM, drives(10, (i, d) -> d.trim = 9)).says);
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.TRIM, drives(10, (i, d) -> d.trim = i % 2 == 0 ? 12 : -12)).says);
    }

    @Test
    public void theBattery() {
        // Weaker from week to week
        Trend trend = of(Trend.Kind.STARTING, drives(16, (i, d) -> d.lowest = 10.8 - 0.1 * i));
        assertEquals(Trend.Says.FADING, trend.says);
        assertEquals(Level.LATER, trend.level);
        // It's only the winter
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.STARTING, drives(16, (i, d) -> { d.outside = 20 - 2 * i; d.lowest = 10.6 - 0.05 * i; })).says);
        // A very strong one that's a bit less strong
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.STARTING, drives(16, (i, d) -> { d.outside = 10; d.lowest = i > 11 ? 10.7 : 11.3; })).says);
        assertEquals(Trend.Says.LESS_CHARGED, of(Trend.Kind.REST, drives(12, (i, d) -> d.rest = 12.6 - 0.05 * i)).says);
        // Just after another drive it doesn't count
        assertEquals(6, of(Trend.Kind.REST, drives(12, (i, d) -> { if (i % 2 == 0) d.rest = 13; })).points.size());
        // Autko has never been there before the start. That can still come
        assertEquals(Trend.Says.EARLY, of(Trend.Kind.REST, drives(30, (i, d) -> d.rest = Double.NaN)).says);
    }

    @Test
    public void theAlternator() {
        assertEquals(Trend.Says.CHARGES_LESS, of(Trend.Kind.CHARGING, drives(12, (i, d) -> d.charging = i > 8 ? 13.2 : 14.2)).says);
        assertEquals(Trend.Says.CHARGES_TOO_MUCH, of(Trend.Kind.CHARGING, drives(12, (i, d) -> d.charging = i > 8 ? 15.5 : 14.2)).says);
        // A newer car that charges when it likes to
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.CHARGING, drives(30, (i, d) -> d.charging = new double[] {12.8, 14.6, 13.4, 14.8, 12.6}[i % 5])).says);
        // The adapter got its correction in between, and that isn't the car's fault
        Trend trend = of(Trend.Kind.CHARGING, drives(12, (i, d) -> { d.about = i < 8; if (i < 8) d.charging = 15; }));
        assertEquals(Trend.Says.EARLY, trend.says);
        assertEquals(4, trend.points.size());
        assertEquals(12, of(Trend.Kind.CHARGING, drives(12, (i, d) -> d.about = true)).points.size());
    }

    @Test
    public void theTemperature() {
        Trend trend = of(Trend.Kind.HEAT, drives(4, (i, d) -> d.hottest = 62 + i));
        assertEquals(Trend.Says.STAYS_COLD, trend.says);
        assertEquals(Trend.Says.GETS_HOTTER, of(Trend.Kind.HEAT, drives(12, (i, d) -> { if (i > 8) d.hottest = 109; })).says);
        // Some engines are always that hot
        assertEquals(Trend.Says.STEADY, of(Trend.Kind.HEAT, drives(12, (i, d) -> d.hottest = 108)).says);
        assertEquals(Trend.Says.NOTHING, of(Trend.Kind.HEAT, drives(12, (i, d) -> d.hottest = Double.NaN)).says);
        assertEquals(0, of(Trend.Kind.HEAT, drives(4, (i, d) -> d.seconds = 300)).points.size());
    }

    @Test
    public void shortTrips() {
        assertFalse(Trend.shortTrips(drives(20, (i, d) -> { })));
        assertTrue(Trend.shortTrips(drives(20, (i, d) -> d.seconds = 400)));
        assertFalse(Trend.shortTrips(drives(5, (i, d) -> d.seconds = 400)));
    }

    /** The example cars have a past that fits to their story. */
    @Test
    public void theExamples() {
        for (PretendCar.Story story : PretendCar.Story.values()) {
            List<Trend.Says> says = new ArrayList<>();
            List<Drive> drives = PretendPast.drives(new PretendCar(story, 0), 1_800_000_000_000L);
            for (Trend trend : Trend.of(drives)) if (trend.level != Level.FINE) says.add(trend.says);
            String expected = story == PretendCar.Story.WEAK_BATTERY ? "[LESS_CHARGED, FADING]" : story == PretendCar.Story.NOT_CHARGING ? "[CHARGES_LESS]"
                    : story == PretendCar.Story.SEVERAL ? "[TOO_LEAN]" : story == PretendCar.Story.OVERHEATING ? "[GETS_HOTTER]" : "[]";
            assertEquals(story.name(), expected, says.toString());
            assertFalse(Trend.shortTrips(drives));
            Sheet sheet = PretendPast.sheet(drives.get(19));
            Drive sum = Drive.of(sheet);
            assertEquals(drives.get(19).seconds, sum.seconds, 10);
            assertEquals(drives.get(19).hottest, sum.hottest, 3);
            assertEquals(drives.get(19).km, sum.km, drives.get(19).km / 2);
        }
        assertTrue(PretendPast.drives(null, 5).isEmpty());
    }
}
