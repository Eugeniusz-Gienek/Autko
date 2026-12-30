package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class DrivesTest {
    private static final List<Value> COLUMNS = Arrays.asList(Value.RPM, Value.SPEED, Value.TRIM_SHORT_1, Value.TRIM_LONG_1, Value.COOLANT, Value.OUTSIDE);
    private static final long BEGIN = 1_800_000_000_000L;
    private File folder;

    @Before
    public void folder() throws IOException {
        folder = Files.createTempDirectory("drives").toFile();
    }

    @After
    public void clean() {
        for (File file : folder.listFiles()) file.delete();
        folder.delete();
    }

    /** From cold to warm, 36 km/h, every five seconds. */
    private static void drive(Drives drives, String vin, long from, int minutes) {
        for (int s = 0; s <= minutes * 60; s += 5) {
            drives.add(vin, false, from + s * 1000L, COLUMNS, new double[] {s < 60 ? 13.5 : 14.2, 800 + s, s % 60 == 0 ? 0 : 36, 1, -11, Math.min(90, 10 + s / 5.0), 4});
        }
    }

    /** From one day to the next less arrives at the adapter, and the alternator does its job all the same. */
    @Test
    public void chargingIsWhatTheCarSays() {
        Drives drives = new Drives(folder);
        List<Value> columns = Arrays.asList(Value.RPM, Value.VOLTAGE);
        for (int s = 0; s <= 600; s += 5) drives.add("A", false, BEGIN + s * 1000L, columns, new double[] {12.1, 800, 14.1});
        drives.end();
        Drive drive = drives.of("A").get(0);
        assertEquals(14.1, drive.charging, 0.001);
        assertEquals(14.1, drive.least, 0.001);
        // The table says what was measured
        assertEquals(12.1, new Drives(folder).sheet(drive).volts()[50], 0.001);
    }

    @Test
    public void sumsUpADrive() {
        Drives drives = new Drives(folder);
        drive(drives, "A", BEGIN, 20);
        assertTrue(drives.goingOn(BEGIN + 21 * 60000));
        assertTrue(drives.of("A").isEmpty());
        drives.endIfOver(BEGIN + 22 * 60000);
        assertTrue(drives.of("A").isEmpty());
        drives.endIfOver(BEGIN + 24 * 60000);
        Drive drive = drives.of("A").get(0);
        assertEquals(1200, drive.seconds, 0);
        assertEquals(11, drive.km, 1);
        assertEquals(14.2, drive.charging, 0.001);
        assertEquals(10, drive.cold, 0.001);
        assertEquals(90, drive.hottest, 0.001);
        assertEquals(300, drive.warmAfter, 1);
        assertEquals(-10, drive.trim, 0.001);
        assertEquals(4, drive.outside, 0.001);
        assertTrue(Double.isNaN(drive.lowest));
        assertTrue(drive.idle > 1000 && drive.idle < 2100);
        // The same after a restart
        Drive again = new Drives(folder).of("A").get(0);
        assertEquals(drive.line(), again.line());
        Sheet sheet = new Drives(folder).sheet(again);
        assertEquals(241, sheet.rows.size());
        assertEquals(COLUMNS, sheet.columns);
        assertEquals(1995, sheet.column(Value.RPM)[239], 0);
        assertTrue(Double.isNaN(sheet.column(Value.OIL)[0]));
        // Anybody may see the table, so it doesn't say whose car it is
        assertTrue(sheet.table(), sheet.table().startsWith("time,seconds,volts,rpm /min,speed km/h,trim_short_1 %"));
        assertFalse(sheet.table().contains("autko"));
        assertEquals(242, sheet.table().split("\n").length);
    }

    @Test
    public void aLongBreakMakesTwo() {
        Drives drives = new Drives(folder);
        drive(drives, "A", BEGIN, 5);
        // The lights are red for two minutes
        drive(drives, "A", BEGIN + 7 * 60000, 5);
        drive(drives, "A", BEGIN + 60 * 60000, 5);
        // Another car, and only for a moment
        drive(drives, "B", BEGIN + 70 * 60000, 0);
        drive(drives, "C", BEGIN + 80 * 60000, 5);
        drives.end();
        assertEquals(2, drives.of("A").size());
        assertEquals(720, drives.of("A").get(0).seconds, 0);
        assertTrue(drives.of("B").isEmpty());
        assertEquals(1, drives.of("C").size());
        // Only this one gets forgotten
        drives.forget("A");
        assertTrue(drives.of("A").isEmpty());
        assertEquals(1, new Drives(folder).of("C").size());
        assertEquals(2, folder.list().length);
        drives.forget();
        assertEquals(0, folder.list().length);
        assertTrue(new Drives(folder).of("C").isEmpty());
    }

    @Test
    public void belongsToItsStart() {
        Drives drives = new Drives(folder);
        StartResult start = new StartResult();
        start.time = BEGIN - 3000;
        start.rest = 12.5;
        start.lowest = 10.4;
        start.tries = 1;
        drives.started(start);
        drive(drives, "A", BEGIN, 10);
        drives.end();
        assertEquals(10.4, drives.of("A").get(0).lowest, 0);
        assertEquals(1, new Drives(folder).of("A").get(0).tries);
        // That was yesterday's
        drives.started(start);
        drive(drives, "A", BEGIN + 24 * 3600000, 10);
        drives.end();
        assertTrue(Double.isNaN(drives.of("A").get(1).lowest));
    }

    /** Android ends it, or the phone's battery is empty: half a line at the end, and no summary. */
    @Test
    public void survivesASuddenEnd() throws IOException {
        drive(new Drives(folder), "A", BEGIN, 10);
        try (FileOutputStream out = new FileOutputStream(new File(folder, BEGIN + ".csv"), true)) {
            out.write("605,14.2,9".getBytes(StandardCharsets.UTF_8));
        }
        Files.write(new File(folder, "1700000000000.csv").toPath(), "nonsense".getBytes(StandardCharsets.UTF_8));
        Drives drives = new Drives(folder);
        assertEquals(1, drives.of("A").size());
        assertEquals(600, drives.of("A").get(0).seconds, 0);
        assertEquals(121, drives.sheet(drives.of("A").get(0)).rows.size());
        assertEquals(1, new Drives(folder).of("A").size());
        assertNull(Drive.parse("nonsense"));
        assertNull(Drive.parse("began=x"));
        // From a later version
        assertEquals("A", Drive.parse("began=5\tvin=A\tcolour=red").vin);
    }
}
