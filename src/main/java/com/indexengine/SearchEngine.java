package com.indexengine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * High-level search interface that wraps an {@link InvertedIndex} and exposes
 * single-term lookup, intersection (AND), union (OR), and statistics.
 */
public class SearchEngine {

    private final InvertedIndex index;

    public SearchEngine() {
        this.index = new InvertedIndex();
    }

    /** Use an externally-created index (useful for testing / sharing). */
    public SearchEngine(InvertedIndex index) {
        if (index == null) {
            throw new IllegalArgumentException("index must not be null");
        }
        this.index = index;
    }

    // -----------------------------------------------------------------------
    // Document management (delegates to the index)
    // -----------------------------------------------------------------------

    public void addDocument(String docId, String content) {
        index.addDocument(docId, content);
    }

    public void removeDocument(String docId) {
        index.removeDocument(docId);
    }

    public void clear() {
        index.clear();
    }

    // -----------------------------------------------------------------------
    // Search operations
    // -----------------------------------------------------------------------

    /**
     * Search for a single query word.
     *
     * @param query the word to look up (tokenised the same way as documents)
     * @return sorted list of matching document IDs
     */
    public List<String> search(String query) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }
        Set<String> results = index.search(query.trim());
        List<String> sorted = new ArrayList<>(results);
        Collections.sort(sorted);
        return sorted;
    }

    /**
     * Return documents that contain ALL of the given terms (AND / intersection).
     *
     * @param terms list of query words
     * @return sorted list of document IDs present in every term's posting list
     */
    public List<String> searchAll(List<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> result = null;
        for (String term : terms) {
            if (term == null || term.isBlank()) {
                continue;
            }
            Set<String> posting = index.search(term.trim());
            if (result == null) {
                result = new HashSet<>(posting);
            } else {
                result.retainAll(posting);
            }
            if (result.isEmpty()) {
                return Collections.emptyList();
            }
        }

        if (result == null) {
            return Collections.emptyList();
        }
        List<String> sorted = new ArrayList<>(result);
        Collections.sort(sorted);
        return sorted;
    }

    /**
     * Return documents that contain ANY of the given terms (OR / union).
     *
     * @param terms list of query words
     * @return sorted list of document IDs present in at least one term's posting list
     */
    public List<String> searchAny(List<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> result = new HashSet<>();
        for (String term : terms) {
            if (term == null || term.isBlank()) {
                continue;
            }
            result.addAll(index.search(term.trim()));
        }

        List<String> sorted = new ArrayList<>(result);
        Collections.sort(sorted);
        return sorted;
    }

    // -----------------------------------------------------------------------
    // Statistics
    // -----------------------------------------------------------------------

    /**
     * Return basic statistics about the index.
     *
     * @return map containing:
     *   <ul>
     *     <li>{@code wordCount}     – number of unique indexed words</li>
     *     <li>{@code documentCount} – number of indexed documents</li>
     *   </ul>
     */
    public Map<String, Object> getStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("wordCount",     index.size());
        stats.put("documentCount", index.documentCount());
        return stats;
    }

    /** Expose the underlying index for advanced use. */
    public InvertedIndex getIndex() {
        return index;
    }
}
