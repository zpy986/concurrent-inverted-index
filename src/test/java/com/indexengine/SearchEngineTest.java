package com.indexengine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SearchEngine unit tests")
class SearchEngineTest {

    private SearchEngine engine;

    @BeforeEach
    void setUp() {
        engine = new SearchEngine();
        engine.addDocument("doc1", "the quick brown fox jumps");
        engine.addDocument("doc2", "the lazy brown dog");
        engine.addDocument("doc3", "java concurrent programming");
        engine.addDocument("doc4", "quick java performance tuning");
        engine.addDocument("doc5", "the fox and the hound");
    }

    // -----------------------------------------------------------------------
    // search(String)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("search returns sorted list of matching docs")
    void testSearchReturnsSorted() {
        List<String> results = engine.search("the");
        // doc1, doc2, doc5 contain "the"
        assertEquals(3, results.size());
        // Must be sorted
        assertEquals(results, results.stream().sorted().toList());
        assertTrue(results.contains("doc1"));
        assertTrue(results.contains("doc2"));
        assertTrue(results.contains("doc5"));
    }

    @Test
    @DisplayName("search for absent word returns empty list")
    void testSearchAbsent() {
        List<String> results = engine.search("zzznomatch");
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("search is case-insensitive")
    void testSearchCaseInsensitive() {
        List<String> lower = engine.search("java");
        List<String> upper = engine.search("JAVA");
        List<String> mixed = engine.search("Java");
        assertEquals(lower, upper);
        assertEquals(lower, mixed);
        assertTrue(lower.contains("doc3"));
        assertTrue(lower.contains("doc4"));
    }

    @Test
    @DisplayName("search with null returns empty list")
    void testSearchNull() {
        List<String> results = engine.search(null);
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("search with blank string returns empty list")
    void testSearchBlank() {
        assertTrue(engine.search("").isEmpty());
        assertTrue(engine.search("   ").isEmpty());
    }

    // -----------------------------------------------------------------------
    // searchAll (AND / intersection)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("searchAll returns docs containing ALL terms")
    void testSearchAllIntersection() {
        // "quick" is in doc1 and doc4; "java" is in doc3 and doc4
        List<String> results = engine.searchAll(Arrays.asList("quick", "java"));
        assertEquals(1, results.size());
        assertTrue(results.contains("doc4"));
    }

    @Test
    @DisplayName("searchAll with single term behaves like search")
    void testSearchAllSingleTerm() {
        List<String> all  = engine.searchAll(Collections.singletonList("brown"));
        List<String> single = engine.search("brown");
        assertEquals(single, all);
    }

    @Test
    @DisplayName("searchAll returns empty when no doc matches all terms")
    void testSearchAllNoMatch() {
        // "concurrent" only in doc3, "fox" only in doc1 and doc5
        List<String> results = engine.searchAll(Arrays.asList("concurrent", "fox"));
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("searchAll with null list returns empty list")
    void testSearchAllNull() {
        assertTrue(engine.searchAll(null).isEmpty());
    }

    @Test
    @DisplayName("searchAll with empty list returns empty list")
    void testSearchAllEmptyList() {
        assertTrue(engine.searchAll(Collections.emptyList()).isEmpty());
    }

    @Test
    @DisplayName("searchAll result is sorted")
    void testSearchAllSorted() {
        // "the" is in doc1, doc2, doc5; "brown" is in doc1 and doc2
        List<String> results = engine.searchAll(Arrays.asList("the", "brown"));
        assertEquals(results, results.stream().sorted().toList());
    }

    // -----------------------------------------------------------------------
    // searchAny (OR / union)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("searchAny returns docs containing ANY term")
    void testSearchAnyUnion() {
        // "concurrent" in doc3; "fox" in doc1, doc5
        List<String> results = engine.searchAny(Arrays.asList("concurrent", "fox"));
        assertEquals(3, results.size());
        assertTrue(results.contains("doc1"));
        assertTrue(results.contains("doc3"));
        assertTrue(results.contains("doc5"));
    }

    @Test
    @DisplayName("searchAny with single term behaves like search")
    void testSearchAnySingleTerm() {
        List<String> any    = engine.searchAny(Collections.singletonList("java"));
        List<String> single = engine.search("java");
        assertEquals(single, any);
    }

    @Test
    @DisplayName("searchAny returns empty when no term matches")
    void testSearchAnyNoMatch() {
        List<String> results = engine.searchAny(Arrays.asList("zzz", "aaa"));
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("searchAny with null list returns empty list")
    void testSearchAnyNull() {
        assertTrue(engine.searchAny(null).isEmpty());
    }

    @Test
    @DisplayName("searchAny with empty list returns empty list")
    void testSearchAnyEmptyList() {
        assertTrue(engine.searchAny(Collections.emptyList()).isEmpty());
    }

    @Test
    @DisplayName("searchAny result is sorted")
    void testSearchAnySorted() {
        List<String> results = engine.searchAny(Arrays.asList("java", "fox"));
        assertEquals(results, results.stream().sorted().toList());
    }

    @Test
    @DisplayName("searchAny deduplicates docs that match multiple terms")
    void testSearchAnyDeduplication() {
        // "brown" is in both doc1 and doc2; "quick" is in doc1 and doc4
        List<String> results = engine.searchAny(Arrays.asList("brown", "quick"));
        // doc1 should appear exactly once
        long doc1Count = results.stream().filter("doc1"::equals).count();
        assertEquals(1, doc1Count, "doc1 should appear at most once in union results");
    }

    // -----------------------------------------------------------------------
    // getStats
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("getStats returns wordCount and documentCount")
    void testGetStats() {
        Map<String, Object> stats = engine.getStats();
        assertNotNull(stats);
        assertTrue(stats.containsKey("wordCount"),     "stats must have wordCount");
        assertTrue(stats.containsKey("documentCount"), "stats must have documentCount");

        int docCount  = (int) stats.get("documentCount");
        int wordCount = (int) stats.get("wordCount");

        assertEquals(5, docCount, "5 documents were added");
        assertTrue(wordCount > 0, "Index should have words");
    }

    @Test
    @DisplayName("getStats reflects add and remove operations")
    void testGetStatsDynamic() {
        int initialDocs = (int) engine.getStats().get("documentCount");
        engine.addDocument("doc6", "brand new unique word xylophone");
        assertEquals(initialDocs + 1, (int) engine.getStats().get("documentCount"));

        engine.removeDocument("doc6");
        assertEquals(initialDocs, (int) engine.getStats().get("documentCount"));
    }

    @Test
    @DisplayName("getStats after clear shows zeros")
    void testGetStatsAfterClear() {
        engine.clear();
        Map<String, Object> stats = engine.getStats();
        assertEquals(0, stats.get("wordCount"));
        assertEquals(0, stats.get("documentCount"));
    }

    // -----------------------------------------------------------------------
    // Constructor
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Constructor with null InvertedIndex throws")
    void testConstructorNullIndex() {
        assertThrows(IllegalArgumentException.class, () -> new SearchEngine(null));
    }

    @Test
    @DisplayName("Constructor with existing index shares state")
    void testConstructorWithExistingIndex() {
        InvertedIndex sharedIndex = new InvertedIndex();
        sharedIndex.addDocument("shared1", "shared content test");

        SearchEngine se = new SearchEngine(sharedIndex);
        List<String> results = se.search("shared");
        assertTrue(results.contains("shared1"),
                "SearchEngine wrapping existing index should see its documents");
    }
}
