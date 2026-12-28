package io.github.eugeniusz_gienek.autko.car;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** The brand is in the first characters of the vehicle number. Which model it is, only the maker knows for sure. */
public final class Brands {
    private final Map<String, String> brands = new HashMap<>();

    public Brands(InputStream from) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(from, StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab > 0) brands.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
    }

    /** Empty if it isn't in the list. */
    public String of(String vin) {
        if (vin == null || vin.length() < 3) return "";
        String brand = brands.get(vin.substring(0, 3));
        if (brand == null) brand = brands.get(vin.substring(0, 2));
        return brand == null ? "" : brand;
    }
}
