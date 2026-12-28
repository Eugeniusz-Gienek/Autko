package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import java.util.List;

/**
 * One adapter can visit many cars. The vehicle number (VIN) tells them apart, and it never changes.
 *
 * Cars that don't tell theirs, mostly older ones, all end up as one unknown car.
 */
final class Cars {
    private Cars() {
    }

    /** What to call it: the name that somebody has given it, or the brand, or at least some of the number. */
    static String label(Context c, Session session, String vin) {
        if (vin.isEmpty()) return c.getString(R.string.car_unknown);
        String name = session.store().carName(vin);
        if (!name.isEmpty()) return name;
        String brand = session.brands().of(vin), end = vin.substring(vin.length() - 4);
        if (brand.isEmpty()) return c.getString(R.string.car_numbered, end);
        for (String other : session.store().cars()) {
            // Two of the same brand, and nobody has given them names
            if (!other.equals(vin) && brand.equals(session.brands().of(other))) return brand + " …" + end;
        }
        return brand;
    }

    /** Only worth a word if there's more than one. */
    static boolean several(Session session) {
        List<String> cars = session.store().cars();
        return cars.size() > 1;
    }
}
