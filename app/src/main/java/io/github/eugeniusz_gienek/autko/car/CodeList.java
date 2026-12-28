package io.github.eugeniusz_gienek.autko.car;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** All the generic codes, from codes.tsv. */
public final class CodeList implements Judge.Codes {
    private final Map<String, String> lines = new HashMap<>(16384);

    public CodeList(InputStream in) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab > 0) lines.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
    }

    @Override
    public Trouble trouble(String code) {
        String line = lines.get(code);
        return line == null ? null : Trouble.valueOf(line.substring(0, line.indexOf('\t')));
    }

    @Override
    public String title(String code) {
        String line = lines.get(code);
        return line == null ? "" : line.substring(line.indexOf('\t') + 1);
    }

    public int size() {
        return lines.size();
    }
}
