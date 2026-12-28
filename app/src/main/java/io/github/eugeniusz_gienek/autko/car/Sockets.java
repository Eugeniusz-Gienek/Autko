package io.github.eugeniusz_gienek.autko.car;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Where the socket for the adapter is, as far as anybody has written it down. See assets/sockets.tsv. */
public final class Sockets {
    /** From the likeliest to the rarest, if nothing is known about the car. */
    public enum Place {DOOR, WHEEL, MIDDLE, CONSOLE, SEATS, PASSENGER}

    /** What one has to open first. */
    public enum Front {NOTHING, COVER, FUSES, ASHTRAY, BOX}

    /** One model from one year to another. */
    public static final class Model {
        public final String brand, name;
        public final int from;
        /** 0: they still make it like that. */
        public final int to;
        public final List<Place> places;
        public final Front front;

        Model(String line) {
            String[] parts = line.split("\t", -1);
            if (parts.length != 7) throw new IllegalArgumentException(line);
            brand = parts[0];
            name = parts[1];
            from = Integer.parseInt(parts[2]);
            to = parts[3].isEmpty() ? 0 : Integer.parseInt(parts[3]);
            List<Place> all = new ArrayList<>();
            for (String place : parts[4].split(",")) all.add(Place.valueOf(place));
            places = Collections.unmodifiableList(all);
            front = parts[5].isEmpty() ? Front.NOTHING : Front.valueOf(parts[5]);
        }

        /** Something from this century's cars says more about a car that's driving today. */
        private int weight() {
            return to == 0 || to >= 2005 ? 3 : 1;
        }
    }

    /** The answer: look here first, and then there. */
    public static final class Answer {
        public final List<Place> likely = new ArrayList<>(), others = new ArrayList<>();
        /** What's in front of it at the first place, if that's known. */
        public Front front = Front.NOTHING;
        /** It's about exactly this model. */
        public boolean exact;
    }

    private final List<Model> all = new ArrayList<>();

    public Sockets(InputStream from) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(from, StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) if (!line.isEmpty() && line.charAt(0) != '#') all.add(new Model(line));
        }
    }

    public List<String> brands() {
        LinkedHashSet<String> brands = new LinkedHashSet<>();
        for (Model model : all) brands.add(model.brand);
        return new ArrayList<>(brands);
    }

    public List<String> models(String brand) {
        LinkedHashSet<String> models = new LinkedHashSet<>();
        for (Model model : all) if (model.brand.equals(brand) && !model.name.equals("-")) models.add(model.name);
        return new ArrayList<>(models);
    }

    /** The newest first. */
    public List<Model> years(String brand, String name) {
        List<Model> years = new ArrayList<>();
        for (Model model : all) if (model.brand.equals(brand) && model.name.equals(name)) years.add(0, model);
        return years;
    }

    /** Exactly this one. */
    public Answer of(Model model) {
        Answer answer = new Answer();
        answer.likely.addAll(model.places);
        answer.front = model.front;
        answer.exact = true;
        return rest(answer);
    }

    /** @param brand null: no idea. @param name null: only the brand is known */
    public Answer of(String brand, String name) {
        Answer answer = new Answer();
        if (brand == null) {
            answer.likely.addAll(Arrays.asList(Place.DOOR, Place.WHEEL, Place.MIDDLE));
            return rest(answer);
        }
        Map<Place, Integer> votes = new EnumMap<>(Place.class);
        for (Model model : all) {
            if (!model.brand.equals(brand) || name != null && !model.name.equals(name)) continue;
            int weight = model.weight();
            for (Place place : model.places) {
                Integer sum = votes.get(place);
                votes.put(place, (sum == null ? 0 : sum) + weight);
                weight = 1;
            }
        }
        List<Place> order = new ArrayList<>(votes.keySet());
        order.sort((a, b) -> votes.get(a).equals(votes.get(b)) ? a.compareTo(b) : votes.get(b) - votes.get(a));
        for (Place place : order) {
            // With a model it's one of these. With a brand alone, the rare ones come later
            boolean often = name != null || votes.get(place) * 3 >= votes.get(order.get(0));
            (often && answer.likely.size() < 3 ? answer.likely : answer.others).add(place);
        }
        return rest(answer);
    }

    private static Answer rest(Answer answer) {
        for (Place place : Place.values()) if (!answer.likely.contains(place) && !answer.others.contains(place)) answer.others.add(place);
        return answer;
    }
}
