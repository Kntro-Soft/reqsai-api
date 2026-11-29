package com.kntro.reqsai.discovery.domain.model;

/**
 * How a story relates to another one of the same backlog (F3), as the AI classifies a pair: the same capability
 * ({@link #DUPLICADA}), rules that cannot both hold ({@link #CONTRADICTORIA}), related stories that work together
 * ({@link #COMPLEMENTARIA}) or nothing worth the analyst's attention ({@link #SIN_RELACION}). The names are the ones
 * the product speaks in, so the API and the screen share them.
 */
public enum StoryRelation {

    DUPLICADA,
    CONTRADICTORIA,
    COMPLEMENTARIA,
    SIN_RELACION;

    /** True for the relations the analyst must look at before approving: a duplicate or a contradiction. */
    public boolean isConflict() {
        return this == DUPLICADA || this == CONTRADICTORIA;
    }

    /** The relation named by {@code value} (case-insensitive, accents tolerated), or {@link #SIN_RELACION}. */
    public static StoryRelation parse(String value) {
        if (value == null) {
            return SIN_RELACION;
        }
        String text = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").strip().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
        for (StoryRelation relation : values()) {
            if (relation.name().equals(text)) {
                return relation;
            }
        }
        return switch (text) {
            case "DUPLICATE", "DUPLICATED" -> DUPLICADA;
            case "CONTRADICTORY", "CONTRADICTION", "CONFLICT" -> CONTRADICTORIA;
            case "COMPLEMENTARY" -> COMPLEMENTARIA;
            default -> SIN_RELACION;
        };
    }
}
