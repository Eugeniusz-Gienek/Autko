package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ElmTest {
    private static Elm greeted(Script script) throws Exception {
        Elm elm = new Elm(script, new Log());
        elm.begin();
        elm.greetCar();
        return elm;
    }

    @Test
    public void readsTheVoltageInAllSpellings() throws Exception {
        String[][] cases = {{"12.6V", "12.6"}, {"ATRV\r12.4V", "12.4"}, {"9.8", "9.8"}, {"14.25 V", "14.25"}, {"0.0V", "NaN"}, {"?", "NaN"}};
        for (String[] each : cases) {
            assertEquals(each[0], Double.parseDouble(each[1]), new Elm(new Script("ATRV", each[0]), new Log()).volts(), 0.001);
        }
    }

    @Test
    public void ignitionOff() throws Exception {
        for (String answer : new String[] {"SEARCHING...\rUNABLE TO CONNECT", "NO DATA", "BUS INIT: ...ERROR", "CAN ERROR"}) {
            Elm elm = new Elm(new Script("0100", answer, "ATRV", "12.5V"), new Log());
            elm.begin();
            assertThrows(answer, Elm.Silent.class, elm::greetCar);
            assertEquals(12.5, elm.volts(), 0.001);
        }
    }

    @Test
    public void adapterThatWasAsleep() throws Exception {
        Elm elm = new Elm(new Script("ATI", "!", "ATZ", "\r\rELM327 v2.3"), new Log());
        elm.begin();
        assertEquals("ELM327 v2.3", elm.version());
    }

    @Test
    public void onlyReads() throws Exception {
        Script script = new Script();
        Elm elm = new Elm(script, new Log());
        // Deleting codes, switching things in the car, programming
        for (String bad : new String[] {"04", "0800", "2F0101", "3101FF00", "14FFFFFF", "1003", "2E0101", "3B01"}) {
            assertThrows(bad, IllegalArgumentException.class, () -> elm.car(bad));
            assertThrows(bad, IllegalArgumentException.class, () -> elm.raw(bad));
        }
        assertEquals("", script.asked.toString());
    }

    @Test
    public void codesOnCan() throws Exception {
        List<Code> codes = new ArrayList<>();
        Check.codes(greeted(new Script("0100", "7E8064100BE3FA813", "ATDPN", "A6", "03", "7E80643020133C100\r7E90443011700")), "03", Code.Kind.STORED, codes);
        assertEquals("[P0133, U0100, P1700]", codes.toString());
        assertEquals("7E9", codes.get(2).from);
    }

    @Test
    public void manyCodesOnCan() throws Exception {
        List<Code> codes = new ArrayList<>();
        Check.codes(greeted(new Script("0100", "7E8064100BE3FA813", "ATDPN", "A6", "03", "7E8100A430403000301\r7E82104204512340000\r")), "03", Code.Kind.STORED, codes);
        assertEquals("[P0300, P0301, P0420, C0512]", codes.toString());
    }

    @Test
    public void codesOnOlderBuses() throws Exception {
        List<Code> codes = new ArrayList<>();
        Elm elm = greeted(new Script("0100", "486B104100BE3EB811FA", "ATDPN", "A3", "03", "486B1043013300000000DA"));
        assertFalse(elm.can());
        Check.codes(elm, "03", Code.Kind.STORED, codes);
        assertEquals("[P0133]", codes.toString());
    }

    @Test
    public void vinOnCanAndOnOlderBuses() throws Exception {
        assertEquals("1D4GP00R55B123456", Check.vin(greeted(new Script("0100", "7E8064100BE3FA813", "ATDPN", "A6",
                "0902", "7E81014490201314434\r7E82147503030523535\r7E82242313233343536"))));
        assertEquals("1D4GP00R55B123456", Check.vin(greeted(new Script("0100", "486B104100BE3EB811FA", "ATDPN", "3",
                "0902", "486B1049020100000031AA\r486B1049020244344750AA\r486B1049020330305235AA\r486B1049020435423132AA\r486B1049020533343536AA"))));
    }

    @Test
    public void asksAgainAfterADisturbance() throws Exception {
        Script script = new Script("0100", "7E8064100BE3FA813", "ATDPN", "A6", "010C", "7E8<RX ERROR");
        assertTrue(greeted(script).car("010C").isEmpty());
        assertTrue(script.asked.toString().contains("010C 010C"));
    }

    @Test
    public void namesOfCodes() {
        assertEquals("P0301", Code.name(0x03, 0x01));
        assertEquals("P2BAD", Code.name(0x2B, 0xAD));
        assertEquals("C0035", Code.name(0x40, 0x35));
        assertEquals("B1234", Code.name(0x92, 0x34));
        assertEquals("U0100", Code.name(0xC1, 0x00));
        for (String maker : new String[] {"P1234", "P3010", "C1201", "B2001", "U1000"}) assertTrue(maker, Code.fromMaker(maker));
        for (String generic : new String[] {"P0301", "P2101", "P3400", "C0035", "U3001", "B0001"}) assertFalse(generic, Code.fromMaker(generic));
    }

    @Test
    public void values() {
        assertEquals(1726, Value.RPM.read(0x1A, 0xF8), 0.001);
        assertEquals(83, Value.COOLANT.read(0x7B), 0.001);
        assertEquals(-40, Value.COOLANT.read(0), 0.001);
        assertEquals(0, Value.TRIM_LONG_1.read(128), 0.001);
        assertEquals(-100, Value.TRIM_LONG_1.read(0), 0.001);
        assertEquals(13.98, Value.VOLTAGE.read(0x36, 0x9C), 0.001);
        assertEquals(1.0, Value.LAMBDA_WANTED.read(0x80, 0), 0.001);
        assertEquals(123456.7, Value.ODOMETER.read(0x00, 0x12, 0xD6, 0x87), 0.001);
        assertTrue(Double.isNaN(Value.RPM.read(0x1A)));
        for (Value value : Value.values()) assertEquals(value, Value.of(value.pid));
    }

    /** The starter takes all the power, and the adapter starts from the beginning in the middle of everything. */
    @Test
    public void theAdapterForgetsEverything() throws Exception {
        PretendCar car = new PretendCar(PretendCar.Story.MISFIRE, 0);
        Elm elm = new Elm(car, new Log());
        elm.begin();
        elm.greetCar();
        double before = Check.one(elm, Value.COOLANT, java.util.EnumSet.allOf(Value.class));
        for (int i = 0; i < 3; i++) {
            car.ask("ATZ", 100);
            if (i == 1) assertEquals(14.2, elm.volts(), 0.001);
            assertEquals(before, Check.one(elm, Value.COOLANT, java.util.EnumSet.allOf(Value.class)), 0.001);
        }
        car.ask("ATZ", 100);
        assertEquals("AUTKOTESTCAR00001", Check.vin(elm));
    }
}
