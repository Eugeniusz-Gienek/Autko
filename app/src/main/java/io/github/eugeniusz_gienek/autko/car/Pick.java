package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Which adapter is the own one if there are several in reach: two cars in one yard, or a neighbour who has one, too. */
public final class Pick {
    /** Instead of a place in the list: too early to say, or somebody has to be asked. */
    public static final int WAIT = -1, ASK = -2;
    /** One that has been pulled out goes silent. */
    private static final int SILENT = 2500;
    /** So much stronger it is in the own car than in the one next to it. */
    private static final int CLOSER = 15;

    /** An adapter that shows itself. */
    public static final class Near {
        final String address;
        final boolean likely;
        final int strength;
        final long since, heard;

        /** @param likely has a name that adapters have @param since when it was heard for the first time, and for the last time */
        public Near(String address, boolean likely, int strength, long since, long heard) {
            this.address = address;
            this.likely = likely;
            this.strength = strength;
            this.since = since;
            this.heard = heard;
        }
    }

    private Pick() {
    }

    /**
     * @param all the strongest first
     * @param last the one that was used the last time, or null
     * @param mine all that have ever been used
     * @param waited how long it has been searching
     * @param asked somebody is choosing right now, so nothing should jump
     * @return its place in the list, or WAIT or ASK
     */
    public static int of(List<Near> all, String last, Set<String> mine, long now, long waited, boolean asked) {
        List<Integer> own = new ArrayList<>(), others = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Near near = all.get(i);
            if (now - near.heard > SILENT) continue;
            if (near.address.equals(last) || mine.contains(near.address)) own.add(i);
            else if (near.likely) others.add(i);
        }
        // With only one adapter ever there's nothing to think about
        if (own.size() == 1 && mine.size() <= 1) return own.get(0);
        // The own ones have a head start before strange ones
        List<Integer> from = !own.isEmpty() ? own : others;
        if (from.isEmpty() || own.isEmpty() && last != null && waited <= 5000) return WAIT;
        long first = Long.MAX_VALUE;
        for (int i : from) first = Math.min(first, all.get(i).since);
        // The other car's adapter may only show itself a moment later
        if (now - first <= (own.isEmpty() ? 1500 : 2500)) return WAIT;
        if (from.size() == 1) return from.get(0);
        if (!asked && all.get(from.get(0)).strength - all.get(from.get(1)).strength > CLOSER) return from.get(0);
        return ASK;
    }
}
