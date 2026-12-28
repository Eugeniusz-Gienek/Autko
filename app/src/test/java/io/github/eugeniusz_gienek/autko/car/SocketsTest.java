package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class SocketsTest {
    private static FileInputStream asset(String name) throws IOException {
        File file = new File("src/main/assets/" + name);
        return new FileInputStream(file.exists() ? file : new File("app/src/main/assets/" + name));
    }

    private final Sockets sockets;
    private final Brands brands;

    public SocketsTest() throws IOException {
        sockets = new Sockets(asset("sockets.tsv"));
        brands = new Brands(asset("brands.tsv"));
    }

    @Test
    public void everyLineMakesSense() {
        assertTrue(sockets.brands().size() > 30);
        for (String brand : sockets.brands()) {
            assertEquals(6, all(sockets.of(brand, null)));
            for (String model : sockets.models(brand)) {
                assertEquals(6, all(sockets.of(brand, model)));
                int newer = 9999;
                List<Sockets.Model> years = sockets.years(brand, model);
                assertFalse(years.isEmpty());
                for (Sockets.Model each : years) {
                    assertTrue(brand + " " + model, each.from > 1990 && each.from < 2027);
                    assertTrue(brand + " " + model, each.to == 0 ? newer == 9999 : each.to >= each.from && each.to < newer);
                    newer = each.from;
                }
            }
        }
    }

    private static int all(Sockets.Answer answer) {
        assertFalse(answer.likely.isEmpty());
        return answer.likely.size() + answer.others.size();
    }

    /** The one that Autko has been made for. */
    @Test
    public void spaceStar() {
        List<Sockets.Model> years = sockets.years("Mitsubishi", "Space Star");
        assertEquals(2, years.size());
        assertEquals(2012, years.get(0).from);
        Sockets.Answer answer = sockets.of(years.get(0));
        assertTrue(answer.exact);
        assertEquals(Arrays.asList(Sockets.Place.WHEEL), answer.likely);
        assertEquals(Sockets.Front.NOTHING, answer.front);
        // Without the year there are two possibilities, the newer car's first
        assertEquals(Arrays.asList(Sockets.Place.WHEEL, Sockets.Place.CONSOLE), sockets.of("Mitsubishi", "Space Star").likely);
    }

    @Test
    public void whoDoesntKnowGetsAnAnswerToo() {
        Sockets.Answer any = sockets.of(null, null);
        assertEquals(Sockets.Place.DOOR, any.likely.get(0));
        assertFalse(any.exact);
        assertEquals(Sockets.Place.DOOR, sockets.of("Volkswagen", null).likely.get(0));
        assertEquals(1, sockets.of("Volkswagen", null).likely.size());
        assertEquals(Sockets.Place.CONSOLE, sockets.of("Renault", null).likely.get(0));
        assertEquals(Sockets.Place.WHEEL, sockets.of("Suzuki", null).likely.get(0));
        assertTrue(sockets.models("Suzuki").isEmpty());
    }

    @Test
    public void brandFromTheVehicleNumber() {
        assertEquals("Mitsubishi", brands.of("MMCXNA05A00000000"));
        assertEquals("Volkswagen", brands.of("WVWZZZ1KZ00000000"));
        assertEquals("Škoda", brands.of("TMBZZZ00000000000"));
        assertEquals("Dacia", brands.of("UU1LSDA0000000000"));
        assertEquals("Renault", brands.of("VF1BR1A0H00000000"));
        assertEquals("Lexus", brands.of("JTHBA30G000000000"));
        assertEquals("Toyota", brands.of("JTDBR32E000000000"));
        // Better none than a wrong one
        assertEquals("", brands.of("AUTKOTESTCAR00001"));
        assertEquals("", brands.of("1C400000000000000"));
        assertEquals("", brands.of(""));
        assertEquals("", brands.of(null));
        // The names are the same in both lists, or the arrow would point nowhere
        for (String vin : new String[] {"VF7", "TMB", "WDB", "SAL", "VSS", "WMW"}) assertTrue(brands.of(vin), sockets.brands().contains(brands.of(vin)));
    }
}
