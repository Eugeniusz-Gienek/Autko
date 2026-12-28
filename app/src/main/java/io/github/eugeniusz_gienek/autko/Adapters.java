package io.github.eugeniusz_gienek.autko;

import java.util.Locale;
import java.util.UUID;

/** What's known about adapters: how they call themselves, and where in Bluetooth LE their serial line hides. */
final class Adapters {
    private static final String[] NAMES = {"obd", "vlink", "v-link", "vgate", "icar", "elm327", "elm 327", "veepeak", "viecar", "konnwei",
            "carista", "lelink", "unicarscan", "scantool", "panlong", "micro mechanic", "kiwi 3", "kiwi 4", "car scanner", "ecu link"};

    /** Service, where the answers come from, where the commands go. Each maker has chosen something else. */
    static final UUID[][] LINES = {
            // Vgate iCar Pro and vLinker, and many others with the same chip
            {uuid("18f0"), uuid("2af0"), uuid("2af1")},
            {UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2"), UUID.fromString("bef8d6c9-9c21-4c9e-b632-bd58c1009f9f"),
                    UUID.fromString("bef8d6c9-9c21-4c9e-b632-bd58c1009f9f")},
            // Veepeak, OBDLink and a lot of small ones
            {uuid("fff0"), uuid("fff1"), uuid("fff2")},
            {uuid("ffe0"), uuid("ffe1"), uuid("ffe1")},
            {UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e"), UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e"),
                    UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")},
    };

    /** Bluetooth's own place for what a device is, and in it: model, hardware, software, maker. */
    static final UUID ABOUT = uuid("180a");
    static final UUID[] ABOUT_PARTS = {uuid("2a24"), uuid("2a27"), uuid("2a28"), uuid("2a29")};

    private Adapters() {
    }

    private static UUID uuid(String sixteenBits) {
        return UUID.fromString("0000" + sixteenBits + "-0000-1000-8000-00805f9b34fb");
    }

    static boolean known(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        for (String part : NAMES) if (lower.contains(part)) return true;
        return false;
    }
}
