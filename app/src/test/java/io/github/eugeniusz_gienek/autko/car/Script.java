package io.github.eugeniusz_gienek.autko.car;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** An adapter that says what it's told to. */
final class Script implements Link {
    private final Map<String, String> answers = new HashMap<>();
    final StringBuilder asked = new StringBuilder();

    Script(String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) answers.put(pairs[i], pairs[i + 1]);
    }

    @Override
    public String ask(String command, int millis) throws IOException {
        asked.append(command).append(' ');
        String answer = answers.get(command);
        if (answer == null) answer = command.startsWith("AT") ? "OK" : "NO DATA";
        if (answer.equals("!")) throw new IOException("no answer");
        return answer + "\r\r>";
    }

    @Override
    public String name() {
        return "Script";
    }

    @Override
    public void close() {
    }
}
