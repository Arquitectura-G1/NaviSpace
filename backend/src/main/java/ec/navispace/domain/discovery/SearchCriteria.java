package ec.navispace.domain.discovery;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** CU07: matching without changing the original names returned to visitors. */
public record SearchCriteria(String query, String category, Kind kind) {
    public enum Kind { PLACE, SERVICE }
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    public static final int NO_MATCH = 3;

    public SearchCriteria {
        query = validate(query, 200, "q");
        category = validate(category, 80, "category");
        if (query == null && category == null) {
            throw new IllegalArgumentException("q o category es obligatorio.");
        }
    }

    public static SearchCriteria from(String query, String category, String kind) {
        return new SearchCriteria(query, category, kind == null ? null : Kind.valueOf(kind));
    }

    private static String validate(String value, int max, String field) {
        if (value == null) return null;
        int length = value.codePointCount(0, value.length());
        String normalized = normalize(value);
        if (length > max || normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " no es válido.");
        }
        return normalized;
    }

    public static String normalize(String text) {
        if (text == null) return "";
        return MARKS.matcher(Normalizer.normalize(text.strip(), Normalizer.Form.NFD))
                .replaceAll("").toLowerCase(Locale.ROOT);
    }

    public int rank(Kind candidateKind, String name, String code, String candidateCategory) {
        if (kind != null && kind != candidateKind) return NO_MATCH;
        if (category != null && !category.equals(normalize(candidateCategory))) return NO_MATCH;
        if (query == null) return 0;
        return Math.min(score(name), Math.min(score(code), score(candidateCategory)));
    }

    private int score(String field) {
        String value = normalize(field);
        if (value.equals(query)) return 0;
        if (value.startsWith(query)) return 1;
        if (value.contains(query)) return 2;
        return NO_MATCH;
    }
}
