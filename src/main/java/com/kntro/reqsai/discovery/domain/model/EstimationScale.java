package com.kntro.reqsai.discovery.domain.model;

import java.util.List;

/**
 * The team's story point scale, a modified Fibonacci as in Planning Poker: 1, 2, 3, 5, 8, 13, 21. An estimate the
 * AI suggests must be one of these values, and {@link #SPLIT_FROM} or more is too big to build as one story.
 */
public final class EstimationScale {

    /** The values a suggested estimate may take, smallest first. */
    public static final List<Integer> VALUES = List.of(1, 2, 3, 5, 8, 13, 21);

    /** From this many points a story should be split before it is planned. */
    public static final int SPLIT_FROM = 13;

    private EstimationScale() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    public static boolean contains(int points) {
        return VALUES.contains(points);
    }

    /** True when an estimate is large enough that the story should be split. */
    public static boolean recommendsSplit(int points) {
        return points >= SPLIT_FROM;
    }
}
