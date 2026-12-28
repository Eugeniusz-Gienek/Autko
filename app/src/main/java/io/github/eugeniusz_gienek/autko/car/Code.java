package io.github.eugeniusz_gienek.autko.car;

import java.util.Locale;

/** A fault code like P0301, and how sure the car is about it. */
public final class Code {
    public enum Kind {
        /** The car is sure and has written it down. */
        STORED,
        /** Seen once, on this drive or the last. It may go away by itself. */
        PENDING,
        /** Only the car itself can remove it, once it has seen that the repair worked. */
        PERMANENT
    }

    public final String name;
    public final Kind kind;
    /** Address of the computer that has it. */
    public final String from;

    public Code(String name, Kind kind, String from) {
        this.name = name;
        this.kind = kind;
        this.from = from;
    }

    static String name(int high, int low) {
        return String.format(Locale.ROOT, "%c%d%X%02X", "PCBU".charAt(high >> 6), high >> 4 & 3, high & 15, low);
    }

    /** Whether the meaning is up to the car maker, so that no public list has it. */
    public static boolean fromMaker(String name) {
        char system = name.charAt(0), second = name.charAt(1);
        if (system == 'P') return second == '1' || second == '3' && name.charAt(2) < '4';
        return second == '1' || second == '2';
    }

    @Override
    public String toString() {
        return name + (kind == Kind.STORED ? "" : " (" + kind.name().toLowerCase(Locale.ROOT) + ")");
    }
}
