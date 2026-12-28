package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.List;

/** One thing to tell the owner. Several codes about the same thing are one finding. */
public final class Finding {
    public final Trouble trouble;
    public Level level;
    public final List<Code> codes = new ArrayList<>();
    /** Which cylinder, 0 if it isn't about one, or about several. */
    public int cylinder;
    /** The car isn't sure yet. */
    public boolean once;

    Finding(Trouble trouble, Level level) {
        this.trouble = trouble;
        this.level = level;
    }
}
