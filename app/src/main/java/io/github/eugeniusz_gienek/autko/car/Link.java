package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;

/** The way to an adapter: a command goes there, and everything up to the prompt ">" comes back. */
public interface Link {
    /** Waits for the answer. Without the prompt within that time it's an IOException. */
    String ask(String command, int millis) throws IOException;

    /** What the adapter calls itself, for the report. */
    String name();

    void close();
}
