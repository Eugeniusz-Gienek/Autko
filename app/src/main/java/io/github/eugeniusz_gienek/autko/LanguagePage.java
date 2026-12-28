package io.github.eugeniusz_gienek.autko;

/** For a phone that speaks one language and an owner who prefers another. */
final class LanguagePage extends Page {
    static final String[] TAGS = {"", "en", "pl", "uk"};

    LanguagePage(MainActivity at) {
        super(at);
    }

    /** Each language by its own name, or nobody finds back. */
    static int name(String tag) {
        if (tag.startsWith("en")) return R.string.language_en;
        if (tag.startsWith("pl")) return R.string.language_pl;
        if (tag.startsWith("uk")) return R.string.language_uk;
        return R.string.language_phone;
    }

    @Override
    String title() {
        return at.getString(R.string.language);
    }

    @Override
    void build() {
        String now = at.language();
        for (String tag : TAGS) {
            boolean chosen = tag.isEmpty() ? now.isEmpty() : now.startsWith(tag);
            Look.add(body, Look.entry(at, chosen ? R.drawable.ic_fine : R.drawable.ic_language, chosen ? R.color.fine : R.color.quiet,
                    at.getString(name(tag)), null, () -> {
                        at.home();
                        at.language(tag);
                    }), 10);
        }
    }
}
