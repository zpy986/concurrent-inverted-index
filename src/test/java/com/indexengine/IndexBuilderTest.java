package com.indexengine;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("IndexBuilder unit tests")
class IndexBuilderTest {

    private IndexBuilder builder;
    private Map<String, String> documents;

    @BeforeEach
    void setUp() {
        builder = new IndexBuilder(4);

        documents = new HashMap<>();
        documents.put("doc1", "the quick brown fox");
        documents.put("doc2", "the lazy dog jumped");
        documents.put("doc3", "quick brown dog runs");
        documents.put("doc4", "java concurrency in practice");
        documents.put("doc5", "concurrent programming with java");
    }

    @AfterEach
    void tearDown() {
        builder.shutdown();
    }

    // -----------------------------------------------------------------------
    // Single-thread build
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("buildIndexSingleThread indexes all documents")
    void testSingleThreadBuildIndexesAll() {
        InvertedIndex index = new InvertedIndex();
        builder.buildIndexSingleThread(index, documents);

        assertEquals(documents.size(), index.documentCount(),
                "All documents should be indexed");
    }

    @Test
    @DisplayName("buildIndexSingleThread produces correct posting lists")
    void testSingleThreadCorrectPostings() {
        InvertedIndex index = new InvertedIndex();
        builder.buildIndexSingleThread(index, documents);

        Set<String> theResults = index.search("the");
        assertTrue(theResults.contains("doc1"), "doc1 has 'the'");
        assertTrue(theResults.contains("doc2"), "doc2 has 'the'");
        assertFalse(theResults.contains("doc3"), "doc3 does not have 'the'");

        Set<String> javaResults = index.search("java");
        assertTrue(javaResults.contains("doc4"));
        assertTrue(javaResults.contains("doc5"));
        assertFalse(javaResults.contains("doc1"));
    }

    @Test
    @DisplayName("buildIndexSingleThread with null map is a no-op")
    void testSingleThreadNullMap() {
        InvertedIndex index = new InvertedIndex();
        assertDoesNotThrow(() -> builder.buildIndexSingleThread(index, null));
        assertEquals(0, index.documentCount());
    }

    @Test
    @DisplayName("buildIndexSingleThread with empty map is a no-op")
    void testSingleThreadEmptyMap() {
        InvertedIndex index = new InvertedIndex();
        assertDoesNotThrow(() -> builder.buildIndexSingleThread(index, new HashMap<>()));
        assertEquals(0, index.documentCount());
    }

    // -----------------------------------------------------------------------
    // Multi-thread build
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("buildIndex (multi-thread) indexes all documents")
    void testMultiThreadBuildIndexesAll() {
        InvertedIndex index = new InvertedIndex();
        builder.buildIndex(index, documents);

        assertEquals(documents.size(), index.documentCount(),
                "All documents should be indexed");
    }

    @Test
    @DisplayName("buildIndex (multi-thread) produces correct posting lists")
    void testMultiThreadCorrectPostings() {
        InvertedIndex index = new InvertedIndex();
        builder.buildIndex(index, documents);

        Set<String> theResults = index.search("the");
        assertTrue(theResults.contains("doc1"));
        assertTrue(theResults.contains("doc2"));

        Set<String> quickResults = index.search("quick");
        assertTrue(quickResults.contains("doc1"));
        assertTrue(quickResults.contains("doc3"));
        assertFalse(quickResults.contains("doc2"));
    }

    @Test
    @DisplayName("buildIndex with null map is a no-op")
    void testMultiThreadNullMap() {
        InvertedIndex index = new InvertedIndex();
        assertDoesNotThrow(() -> builder.buildIndex(index, null));
        assertEquals(0, index.documentCount());
    }

    @Test
    @DisplayName("buildIndex with empty map is a no-op")
    void testMultiThreadEmptyMap() {
        InvertedIndex index = new InvertedIndex();
        assertDoesNotThrow(() -> builder.buildIndex(index, new HashMap<>()));
        assertEquals(0, index.documentCount());
    }

    // -----------------------------------------------------------------------
    // Consistency: multi-thread == single-thread
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Multi-thread and single-thread results match for same documents")
    void testResultsMatchBetweenModes() {
        InvertedIndex singleIdx = new InvertedIndex();
        InvertedIndex multiIdx  = new InvertedIndex();

        builder.buildIndexSingleThread(singleIdx, documents);
        builder.buildIndex(multiIdx, documents);

        // Check every word found by single-thread is found by multi-thread with same docs
        String[] queryWords = {"the", "quick", "brown", "fox", "lazy", "dog",
                               "java", "concurrency", "concurrent", "practice"};
        for (String word : queryWords) {
            assertEquals(singleIdx.search(word), multiIdx.search(word),
                    "Results for '" + word + "' should match");
        }

        assertEquals(singleIdx.documentCount(), multiIdx.documentCount());
        assertEquals(singleIdx.size(), multiIdx.size());
    }

    @Test
    @DisplayName("Multi-thread build with larger document set is consistent")
    void testLargeDocumentSetConsistency() {
        Map<String, String> largeDocs = new HashMap<>();
        for (int i = 0; i < 200; i++) {
            largeDocs.put("ld" + i,
                    "token" + (i % 10) + " common word frequency index search engine");
        }

        InvertedIndex singleIdx = new InvertedIndex();
        InvertedIndex multiIdx  = new InvertedIndex();

        builder.buildIndexSingleThread(singleIdx, largeDocs);
        builder.buildIndex(multiIdx, largeDocs);

        // "common" should appear in all 200 docs under both modes
        assertEquals(200, singleIdx.search("common").size());
        assertEquals(200, multiIdx.search("common").size());

        // "token0" through "token9" should each appear in 20 docs
        for (int t = 0; t < 10; t++) {
            int singleSize = singleIdx.search("token" + t).size();
            int multiSize  = multiIdx.search("token" + t).size();
            assertEquals(singleSize, multiSize,
                    "posting list size for token" + t + " must match");
        }
    }

    // -----------------------------------------------------------------------
    // Constructor validation
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Constructor rejects numThreads < 1")
    void testInvalidThreadCount() {
        assertThrows(IllegalArgumentException.class, () -> new IndexBuilder(0));
        assertThrows(IllegalArgumentException.class, () -> new IndexBuilder(-3));
    }

    @Test
    @DisplayName("shutdown() makes thread pool unavailable")
    void testShutdownPreventsNewWork() {
        IndexBuilder b = new IndexBuilder(2);
        b.shutdown();
        assertTrue(b.getThreadPool().isShutdown(), "Thread pool should be shut down");
    }
}
