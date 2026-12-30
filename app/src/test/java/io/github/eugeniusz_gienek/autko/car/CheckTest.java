package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.util.List;
import org.junit.Test;

/** From the first question to the verdict, with the pretend car. */
public class CheckTest {
    static CodeList codes() throws Exception {
        File file = new File("src/main/assets/codes.tsv");
        return new CodeList(new FileInputStream(file.exists() ? file : new File("app/src/main/assets/codes.tsv")));
    }

    private static Check check(Link link) throws Exception {
        Elm elm = new Elm(link, new Log());
        elm.begin();
        Check check = Check.of(elm, null, step -> { });
        // What the session does with every check
        double learned = Correction.learned(check.offset);
        if (!Double.isNaN(learned)) {
            check.volts += learned;
            check.trusted = true;
        }
        return check;
    }

    private static void verdict(PretendCar.Story story, Level level, Battery battery, Trouble... troubles) throws Exception {
        Check check = check(new PretendCar(story, 0));
        List<Finding> findings = Judge.findings(check, codes());
        StringBuilder found = new StringBuilder(), wanted = new StringBuilder();
        for (Finding finding : findings) found.append(finding.trouble).append(' ');
        for (Trouble trouble : troubles) wanted.append(trouble).append(' ');
        assertEquals(story.name(), wanted.toString(), found.toString());
        assertEquals(story.name(), battery, check.battery());
        assertEquals(story.name(), level, Judge.level(check, findings));
        assertEquals("AUTKOTESTCAR00001", check.vin);
        assertEquals("ELM327 v2.3", check.version);
        assertTrue(check.values.size() > 15);
        assertFalse(Judge.forgetful(check));
    }

    @Test
    public void verdicts() throws Exception {
        verdict(PretendCar.Story.HEALTHY, Level.FINE, Battery.FULL);
        verdict(PretendCar.Story.WEAK_BATTERY, Level.SOON, Battery.LOW);
        verdict(PretendCar.Story.HARD_START, Level.LATER, Battery.FULL, Trouble.ROTATION);
        verdict(PretendCar.Story.MISFIRE, Level.SOON, Battery.CHARGING, Trouble.MISFIRE);
        verdict(PretendCar.Story.SMALL_THING, Level.LATER, Battery.FULL, Trouble.EVAPORATION);
        verdict(PretendCar.Story.OVERHEATING, Level.STOP, Battery.CHARGING, Trouble.OVERHEATING);
        verdict(PretendCar.Story.NOT_CHARGING, Level.SOON, Battery.NOT_CHARGING, Trouble.CHARGING);
        verdict(PretendCar.Story.SEVERAL, Level.SOON, Battery.FULL, Trouble.MISFIRE, Trouble.LEAN, Trouble.NETWORK, Trouble.CATALYST);
    }

    /** A Vgate iCar Pro S said 11.1 V with 12.0 V from a power supply. */
    @Test
    public void adapterThatMeasuresTooLow() throws Exception {
        for (double error : new double[] {-0.9, -0.5, 0, 0.1}) {
            PretendCar car = new PretendCar(PretendCar.Story.HEALTHY, 0);
            car.error = error;
            Check check = check(car);
            assertTrue(check.trusted);
            assertEquals("error " + error, 12.6, check.volts, 0.21);
            assertEquals("error " + error, Battery.FULL, check.battery());
        }
        // The engine runs, and it has to stay "charging"
        PretendCar car = new PretendCar(PretendCar.Story.MISFIRE, 0);
        car.error = -0.9;
        assertEquals(Battery.CHARGING, check(car).battery());
        // And a battery that's really empty is still that
        car = new PretendCar(PretendCar.Story.WEAK_BATTERY, 0);
        car.error = -0.9;
        assertEquals(Battery.LOW, check(car).battery());
    }

    /** An old ELM327 said 13.5 V with 12.5 V. An empty battery mustn't look like a full one because of that. */
    @Test
    public void adapterThatMeasuresTooHigh() throws Exception {
        for (double error : new double[] {0.8, 1.0, 1.5}) {
            PretendCar car = new PretendCar(PretendCar.Story.HEALTHY, 0);
            car.error = error;
            Check check = check(car);
            assertTrue(check.trusted);
            assertEquals("error " + error, 12.5, check.volts, 0.16);
            assertEquals("error " + error, Battery.FULL, check.battery());
            car = new PretendCar(PretendCar.Story.WEAK_BATTERY, 0);
            car.error = error;
            assertEquals("error " + error, Battery.LOW, check(car).battery());
        }
        assertEquals(-1.0, Correction.learned(12.5 - 13.5), 0.001);
        // In every car the computer gets a bit less than the socket, and that's not the adapter's fault
        for (double less : new double[] {-0.1, -0.3, -0.5}) assertEquals(0, Correction.learned(less), 0);
        assertTrue(Double.isNaN(Correction.learned(-2)));
    }

    /** A corroded pin in the socket: the adapter gets much less than there is, and too much less to be only the adapter's fault. */
    @Test
    public void believesTheCarIfTheSocketGetsLess() throws Exception {
        PretendCar car = new PretendCar(PretendCar.Story.MISFIRE, 0);
        car.error = -2.5;
        Check check = check(car);
        assertFalse(check.trusted);
        assertEquals(11.7, check.volts, 0.21);
        assertEquals(Battery.CHARGING, check.battery());
        assertEquals(14.1, check.best(), 0.21);
        assertEquals(2.4, check.lost(), 0.21);
        car = new PretendCar(PretendCar.Story.HEALTHY, 0);
        car.error = -2.5;
        assertEquals(Battery.FULL, check(car).battery());
        assertEquals(Level.FINE, Judge.level(check(car), Judge.findings(check(car), codes())));
        // What's really wrong is still wrong
        car = new PretendCar(PretendCar.Story.WEAK_BATTERY, 0);
        car.error = -2.5;
        assertEquals(Battery.LOW, check(car).battery());
        car = new PretendCar(PretendCar.Story.NOT_CHARGING, 0);
        car.error = -2.5;
        assertEquals(Battery.NOT_CHARGING, check(car).battery());
        // Somebody has set the adapter with a multimeter, and it's the wire to the socket
        check = with(12.0, 14.0, true, true);
        assertEquals(Battery.CHARGING, check.battery());
        assertEquals(14.0, check.best(), 0);
    }

    @Test
    public void believesTheAdapterOtherwise() {
        // Everyday differences, and a car that says less, because its computer is further away from the battery
        for (double says : new double[] {13.6, 14.0, 14.5}) assertEquals(0, with(14.1, says, true, true).lost(), 0);
        assertEquals(Battery.NOT_CHARGING, with(12.0, 12.1, true, true).battery());
        assertEquals(Battery.EMPTY, with(11.2, 0, false, true).battery());
        // Nonsense: nothing charges a battery that high, and none has that at rest
        assertEquals(Battery.NOT_CHARGING, with(12.0, 65.5, true, true).battery());
        assertEquals(Battery.NOT_CHARGING, with(12.0, 17.0, true, true).battery());
        assertEquals(Battery.EMPTY, with(11.2, 14.0, false, true).battery());
        assertEquals(Battery.TOO_MUCH, with(15.9, 14.0, true, true).battery());
        // The car doesn't say
        Check check = with(12.0, 0, true, true);
        check.values.clear();
        assertEquals(Battery.NOT_CHARGING, check.battery());
        assertEquals(0, check.lost(), 0);
        // And an adapter that can't measure at all is still one
        assertEquals(Battery.UNKNOWN, with(Double.NaN, 14.0, true, true).battery());
        assertEquals(0, with(Double.NaN, 14.0, true, true).lost(), 0);
    }

    private static Check with(double volts, double says, boolean running, boolean trusted) {
        Check check = new Check();
        check.volts = volts;
        check.running = running;
        check.trusted = trusted;
        check.values.put(Value.VOLTAGE, says);
        return check;
    }

    @Test
    public void noFalseAlarmBeforeItHasBeenCompared() {
        assertEquals(Battery.UNSURE, Battery.of(11.7, false, false, 0));
        assertEquals(Battery.UNSURE, Battery.of(11.5, false, false, 0));
        // At best that's 12.0 V, and a battery with that is low
        assertEquals(Battery.LOW, Battery.of(11.0, false, false, 0));
        assertEquals(Battery.FULL, Battery.of(12.6, false, false, 0));
        assertEquals(Battery.EMPTY, Battery.of(9.8, false, false, 0));
        assertEquals(Battery.UNSURE, Battery.of(12.2, true, false, 0));
        assertEquals(Battery.NOT_CHARGING, Battery.of(11.0, true, false, 0));
        assertEquals(Battery.TOO_MUCH, Battery.of(15.8, true, false, 0));
        assertEquals(Battery.EMPTY, Battery.of(11.1, false, true, 0));
    }

    /** What's usual for this adapter gets added, but nobody gets promised anything because of that. */
    @Test
    public void assumesWhatsUsualForThisAdapter() {
        assertEquals(1.0, Correction.assumed("IOS-Vlink", "ELM327 v2.3"), 0.001);
        assertEquals(1.0, Correction.assumed("Android-Vlink", "ELM327 v2.3"), 0.001);
        assertEquals(0, Correction.assumed("IOS-Vlink", "ELM327 v2.2"), 0.001);
        assertEquals(0, Correction.assumed("OBDII", "ELM327 v1.5"), 0.001);
        // Shown, engine runs, and what to say. The adapter itself says 1 V less
        assertEquals(Battery.UNSURE, Battery.of(12.6, false, false, 1.0));
        assertEquals(Battery.LOW, Battery.of(12.0, false, false, 1.0));
        assertEquals(Battery.PARTLY, Battery.of(12.2, false, false, 1.0));
        assertEquals(Battery.EMPTY, Battery.of(11.1, false, false, 1.0));
        assertEquals(Battery.CHARGING, Battery.of(14.2, true, false, 1.0));
        assertEquals(Battery.UNSURE, Battery.of(13.1, true, false, 1.0));
        assertEquals(Battery.NOT_CHARGING, Battery.of(12.0, true, false, 1.0));
        // An older Autko has added 0.9 V to this one, and that stays
        assertEquals(Battery.UNSURE, Battery.of(12.5, false, false, 0.9));
        assertEquals(Battery.LOW, Battery.of(12.0, false, false, 0.9));
        // Confirmed by the car or by hand, it's simply true
        assertEquals(Battery.FULL, Battery.of(12.6, false, true, 1.0));
    }

    @Test
    public void takesTheAssumptionBackIfItMakesNoSense() {
        // One that measures right: 12.6 V, and no resting battery has 13.6 V
        for (boolean running : new boolean[] {false, true}) {
            Check check = new Check();
            check.running = running;
            check.volts = (running ? 14.4 : 12.6) + 1.0;
            check.assumed = 1.0;
            check.sensible();
            assertEquals(running ? 14.4 : 12.6, check.volts, 0.001);
            assertEquals(0, check.assumed, 0);
            assertEquals(running ? Battery.CHARGING : Battery.FULL, check.battery());
        }
        Check check = new Check();
        check.volts = 12.6;
        check.assumed = 1.0;
        check.sensible();
        assertEquals(1.0, check.assumed, 0);
    }

    /** Measured with a Vgate iCar Pro S at a power supply: it's always the same, so adding is right and not multiplying. */
    @Test
    public void realAdapter() {
        double[][] measured = {{9, 8.1}, {10, 9.1}, {11, 10.1}, {12, 11.1}, {13, 12.1}, {14, 13.1}};
        double learned = Correction.learned(measured[4][0] - 0.05 - measured[4][1]);
        for (double[] each : measured) assertEquals(each[0], each[1] + learned, 0.101);
    }

    @Test
    public void learnsOnlyWhatMakesSense() {
        assertEquals(0.8, Correction.learned(0.81), 0.001);
        assertEquals(0, Correction.learned(-0.2), 0.001);
        assertEquals(0, Correction.learned(0.1), 0.001);
        assertTrue(Double.isNaN(Correction.learned(Double.NaN)));
        assertTrue(Double.isNaN(Correction.learned(5)));
        assertTrue(Double.isNaN(Correction.learned(-3)));
    }

    @Test
    public void tellsWhichCylinder() throws Exception {
        Finding misfire = Judge.findings(check(new PretendCar(PretendCar.Story.MISFIRE, 0)), codes()).get(0);
        assertEquals(2, misfire.cylinder);
        assertFalse(misfire.once);
        Check check = new Check();
        for (String name : new String[] {"P0300", "P0301", "P0303"}) check.codes.add(new Code(name, Code.Kind.PENDING, "7E8"));
        misfire = Judge.findings(check, codes()).get(0);
        assertEquals(0, misfire.cylinder);
        assertTrue(misfire.once);
        assertEquals(Level.LATER, misfire.level);
        assertEquals(3, misfire.codes.size());
    }

    @Test
    public void freezeFrame() throws Exception {
        Check check = check(new PretendCar(PretendCar.Story.MISFIRE, 0));
        assertEquals("P0302", check.frozenCode);
        assertTrue(check.frozen.containsKey(Value.RPM));
    }

    @Test
    public void ignitionOffAndOnLater() throws Exception {
        PretendCar car = new PretendCar(PretendCar.Story.IGNITION_OFF, 0);
        Elm elm = new Elm(car, new Log());
        elm.begin();
        Check before = Check.before(elm, step -> { });
        assertEquals(12.6, before.volts, 0.01);
        for (int i = 0; i < 3; i++) assertThrows(Elm.Silent.class, () -> Check.of(elm, before, step -> { }));
        assertEquals("AUTKOTESTCAR00001", Check.of(elm, before, step -> { }).vin);
    }

    @Test
    public void codesNobodyKnows() throws Exception {
        Check check = new Check();
        check.codes.add(new Code("P1234", Code.Kind.STORED, "7E8"));
        check.codes.add(new Code("P0ABC", Code.Kind.PERMANENT, "7E8"));
        List<Finding> findings = Judge.findings(check, codes());
        assertEquals(1, findings.size());
        assertEquals(Trouble.MAKER, findings.get(0).trouble);
    }

    @Test
    public void lightWithoutACode() throws Exception {
        Check check = new Check();
        check.lamp = true;
        assertEquals(Trouble.LAMP_ONLY, Judge.findings(check, codes()).get(0).trouble);
    }

    @Test
    public void memoryEmptiedNotLongAgo() {
        Check check = new Check();
        check.monitors.putAll(Check.monitors(new Reply("7E8", new int[] {0x41, 1, 0, 0x07, 0xE5, 0xE1})));
        check.values.put(Value.KM_SINCE_CLEARED, 12.0);
        assertTrue(Judge.forgetful(check));
        check.values.put(Value.KM_SINCE_CLEARED, 2000.0);
        assertFalse(Judge.forgetful(check));
    }

    @Test
    public void importantCodesAreInTheRightPlace() throws Exception {
        CodeList codes = codes();
        assertTrue(codes.size() > 9000);
        String[][] known = {{"P0301", "MISFIRE"}, {"P0351", "IGNITION"}, {"P0171", "LEAN"}, {"P0172", "RICH"}, {"P0135", "OXYGEN"}, {"P0420", "CATALYST"},
                {"P0442", "EVAPORATION"}, {"P0401", "EGR"}, {"P0101", "AIR"}, {"P0122", "THROTTLE"}, {"P2135", "THROTTLE"}, {"P0128", "COOLANT"}, {"P0117", "COOLANT"},
                {"P0217", "OVERHEATING"}, {"P0480", "FAN"}, {"P0524", "OIL_PRESSURE"}, {"P0520", "OIL"}, {"P0335", "ROTATION"}, {"P0340", "ROTATION"}, {"P0011", "TIMING"},
                {"P0016", "TIMING"}, {"P0325", "KNOCK"}, {"P0201", "INJECTOR"}, {"P0087", "FUEL"}, {"P0230", "FUEL"}, {"P0299", "TURBO"}, {"P0670", "GLOW"},
                {"P2002", "SOOT"}, {"P204F", "NITROGEN"}, {"P0505", "IDLE"}, {"P0562", "CHARGING"}, {"P0560", "CHARGING"}, {"P0620", "CHARGING"}, {"P0615", "STARTER"}, {"P0500", "SPEED"},
                {"P0571", "BRAKE_SWITCH"}, {"C0035", "BRAKES"}, {"C0051", "STEERING"}, {"B0001", "AIRBAG"}, {"P0532", "CLIMATE"}, {"P0700", "GEARBOX"}, {"P0741", "GEARBOX"},
                {"P0218", "GEARBOX_HOT"}, {"U0100", "NETWORK"}, {"U0121", "BRAKES"}, {"P0606", "COMPUTER"}, {"P0601", "COMPUTER"}, {"P0513", "KEY"}, {"P0A80", "HIGH_VOLTAGE"}, {"P0461", "FUEL_LEVEL"}};
        for (String[] each : known) assertEquals(each[0] + " " + codes.title(each[0]), each[1], String.valueOf(codes.trouble(each[0])));
    }

    @Test
    public void recordingKeepsTheCarAndNotItsNumber() throws Exception {
        Elm elm = new Elm(new PretendCar(PretendCar.Story.MISFIRE, 0), new Log());
        elm.begin();
        elm.greetCar();
        String file = Recording.record(elm, "test", (done, of) -> { assertTrue(done <= of); return true; });
        assertFalse("the VIN is in there", file.contains("4155544B4F") || file.contains("4B4F544553"));
        Check check = check(new Recording(file));
        assertEquals("00000000000000000", check.vin);
        assertEquals("P0302", check.frozenCode);
        assertEquals(Trouble.MISFIRE, Judge.findings(check, codes()).get(0).trouble);
        assertTrue(check.running);
    }

    @Test
    public void hidesTheNumberOnOlderBuses() {
        assertEquals("486B104902010000003000\r486B104902023030303000\r", Recording.hidden("486B1049020100000031AA\r486B1049020244344750AA\r\r>", false));
    }

    @Test
    public void logDoesntSayWhichCar() throws Exception {
        Log log = new Log();
        Elm elm = new Elm(new PretendCar(PretendCar.Story.HEALTHY, 0), log);
        elm.begin();
        Check.of(elm, null, step -> { });
        assertTrue(log.text().contains("ATRV → 12.6V"));
        assertFalse(log.text().contains("4155544B"));
    }
}
