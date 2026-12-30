package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PickTest {
    private static final Set<String> NONE = Collections.emptySet(), HERS = Collections.singleton("hers"), BOTH = new HashSet<>(Arrays.asList("hers", "his"));

    /** Heard since a second-and-something ago, and just now. */
    private static Pick.Near near(String address, int strength, long since) {
        return new Pick.Near(address, !address.equals("tv"), strength, 10000 - since, 10000);
    }

    private static int of(String last, Set<String> mine, long waited, boolean asked, Pick.Near... all) {
        return Pick.of(Arrays.asList(all), last, mine, 10000, waited, asked);
    }

    @Test
    public void onlyOneAdapterEver() {
        assertEquals(0, of("hers", HERS, 100, false, near("hers", -80, 10)));
        // The neighbour's is stronger, but it isn't hers
        assertEquals(1, of("hers", HERS, 100, false, near("neighbour", -50, 3000), near("hers", -80, 10)));
        // Hers isn't there. A strange one gets its chance a bit later
        assertEquals(Pick.WAIT, of("hers", HERS, 3000, false, near("neighbour", -50, 3000)));
        assertEquals(0, of("hers", HERS, 6000, false, near("neighbour", -50, 3000)));
        // Not every device is an adapter
        assertEquals(Pick.WAIT, of("hers", HERS, 9000, false, near("tv", -40, 5000)));
        assertEquals(Pick.WAIT, Pick.of(Collections.emptyList(), null, NONE, 10000, 9000, false));
    }

    @Test
    public void theFirstTime() {
        assertEquals(Pick.WAIT, of(null, NONE, 1000, false, near("a", -60, 500)));
        assertEquals(0, of(null, NONE, 2000, false, near("a", -60, 1600)));
        assertEquals(Pick.ASK, of(null, NONE, 2000, false, near("a", -60, 1600), near("b", -65, 100)));
        assertEquals(0, of(null, NONE, 2000, false, near("a", -50, 1600), near("b", -75, 100)));
    }

    /** Two cars next to each other, both with an adapter, and Autko knows both. */
    @Test
    public void twoCars() {
        // The one from the last time doesn't simply win
        assertEquals(Pick.WAIT, of("hers", BOTH, 500, false, near("hers", -60, 400)));
        assertEquals(Pick.ASK, of("hers", BOTH, 3000, false, near("his", -58, 2600), near("hers", -60, 2600)));
        assertEquals(0, of("hers", BOTH, 3000, false, near("his", -45, 2600), near("hers", -70, 2600)));
        // Only one of them is here, or the other one is asleep
        assertEquals(0, of("hers", BOTH, 3000, false, near("his", -58, 2600)));
        // Somebody is choosing. A gust of radio waves shouldn't do it for them
        assertEquals(Pick.ASK, of("hers", BOTH, 9000, true, near("his", -45, 9000), near("hers", -70, 9000)));
        // The neighbour's isn't worth a question
        assertEquals(1, of("hers", BOTH, 3000, false, near("neighbour", -40, 2600), near("his", -58, 2600)));
    }

    @Test
    public void pulledOut() {
        List<Pick.Near> all = Arrays.asList(new Pick.Near("his", true, -40, 1000, 6000), near("hers", -70, 5000));
        assertEquals(1, Pick.of(all, "his", BOTH, 10000, 9000, false));
        assertEquals(Pick.WAIT, Pick.of(all.subList(0, 1), "his", BOTH, 10000, 9000, false));
    }
}
