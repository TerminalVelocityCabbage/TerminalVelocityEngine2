package com.terminalvelocitycabbage.engine.util;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Ranks strings by how well they match what someone has typed so far, for suggestions
 */
public final class FuzzySearch {

    private FuzzySearch() {
    }

    // How well the query's characters appear in order, ignoring case, in the candidate, or -1 when they don't. A match at the
    // start of the candidate or of a word, and unbroken runs of characters, score higher
    public static int score(String query, String candidate) {
        var q = query.toLowerCase(Locale.ROOT);
        var c = candidate.toLowerCase(Locale.ROOT);
        int score = 0, from = 0, last = -2;
        for (int i = 0; i < q.length(); i++) {
            int at = c.indexOf(q.charAt(i), from);
            if (at < 0) return -1;
            if (at == last + 1) score += 10;
            else score++;
            if (at == 0) score += 15;
            else if (!Character.isLetterOrDigit(c.charAt(at - 1))) score += 5;
            last = at;
            from = at + 1;
        }
        return score;
    }

    // The candidates the query matches, best first; ties go to the shorter, then alphabetically
    public static List<String> rank(String query, Collection<String> candidates) {
        return candidates.stream()
                .filter(candidate -> score(query, candidate) >= 0)
                .sorted(Comparator.comparingInt((String candidate) -> -score(query, candidate)).thenComparingInt(String::length).thenComparing(Comparator.naturalOrder()))
                .toList();
    }
}
