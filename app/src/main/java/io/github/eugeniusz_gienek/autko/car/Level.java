package io.github.eugeniusz_gienek.autko.car;

/** How bad it is, in steps that make a difference for what somebody does next. */
public enum Level {
    /** Nothing to do. */
    FINE,
    /** No rush: with the next service is good enough. */
    LATER,
    /** To a garage in the next days, and gently until then. */
    SOON,
    /** Not a kilometre more. */
    STOP
}
