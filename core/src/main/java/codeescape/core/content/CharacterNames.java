package codeescape.core.content;

/**
 * Display names for the selectable runner characters.
 *
 * Characters are identified internally by gender ("Male"/"Female") plus an outfit
 * variant (0..3). These names are presentation-only: they are derived from that
 * pair so no profile migration is required.
 */
public final class CharacterNames {
    private static final String[] MALE = {"Primo", "Jeo Ong", "Nathan", "Robbie"};
    private static final String[] FEMALE = {"Yza", "Ghelee", "Daniela", "Bela"};

    private CharacterNames() {}

    public static String nameFor(String character, int variant) {
        String[] names = "Female".equalsIgnoreCase(character) ? FEMALE : MALE;
        int idx = Math.max(0, Math.min(names.length - 1, variant));
        return names[idx];
    }
}
