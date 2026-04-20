package com.indexengine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InvertedIndex unit tests")
class InvertedIndexTest {

    private InvertedIndex index;

    @BeforeEach
    void setUp() {
        index = new InvertedIndex();
    }

    // -----------------------------------------------------------------------
    // addDocument / search
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Single document is indexed and retrievable")
    void testAddAndSearchSingleDoc() {
        index.addDocument("doc1", "Hello World");
        Set<String> result = index.search("hello");
        assertTrue(result.contains("doc1"), "doc1 should be found for 'hello'");
        assertTrue(index.search("world").contains("doc1"));
    }

    @Test
    @DisplayName("Tokenisation is case-insensitive")
    void testCaseInsensitive() {
        index.addDocument("d1", "Java JAVA java");
        Set<String> result = index.search("java");
        assertEquals(1, result.size());
        assertTrue(result.contains("d1"));
    }

    @Test
    @DisplayName("Multiple documents containing the same word")
    void testMultipleDocsForSameWord() {
        index.addDocument("a", "the quick brown fox");
        index.addDocument("b", "the lazy dog");
        index.addDocument("c", "a quick brown dog");

        Set<String> theResults = index.search("the");
        assertTrue(theResults.contains("a"));
        assertTrue(theResults.contains("b"));
        assertFalse(theResults.contains("c"));

        Set<String> quickResults = index.search("quick");
        assertTrue(quickResults.contains("a"));
        assertTrue(quickResults.contains("c"));
    }

    @Test
    @DisplayName("Search for absent word returns empty set")
    void testSearchAbsentWord() {
        index.addDocument("doc1", "foo bar baz");
        Set<String> result = index.search("nonexistent");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("size() returns number of unique words")
    void testSize() {
        assertEquals(0, index.size());
        index.addDocument("d1", "alpha beta gamma");
        assertEquals(3, index.size());
        index.addDocument("d2", "alpha delta");   // 'alpha' already counted
        assertEquals(4, index.size());
    }

    @Test
    @DisplayName("documentCount() is accurate")
    void testDocumentCount() {
        assertEquals(0, index.documentCount());
        index.addDocument("d1", "foo");
        assertEquals(1, index.documentCount());
        index.addDocument("d2", "bar");
        assertEquals(2, index.documentCount());
    }

    // -----------------------------------------------------------------------
    // removeDocument
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("removeDocument removes the doc from posting lists")
    void testRemoveDocument() {
        index.addDocument("d1", "java concurrency");
        index.addDocument("d2", "java performance");

        assertTrue(index.search("java").contains("d1"));
        assertTrue(index.search("java").contains("d2"));

        index.removeDocument("d1");

        assertFalse(index.search("java").contains("d1"),
                "d1 should no longer appear");
        assertTrue(index.search("java").contains("d2"),
                "d2 should still appear");

        // "concurrency" belonged only to d1 – the word should vanish
        assertTrue(index.search("concurrency").isEmpty());
    }

    @Test
    @DisplayName("removeDocument on non-existent doc is a no-op")
    void testRemoveNonExistent() {
        index.addDocument("d1", "hello");
        assertDoesNotThrow(() -> index.removeDocument("ghost"));
        assertEquals(1, index.documentCount());
    }

    // -----------------------------------------------------------------------
    // clear
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("clear() empties index completely")
    void testClear() {
        index.addDocument("d1", "alpha");
        index.addDocument("d2", "beta");
        index.clear();
        assertEquals(0, index.size());
        assertEquals(0, index.documentCount());
        assertTrue(index.search("alpha").isEmpty());
    }

    // -----------------------------------------------------------------------
    // Edge / null cases
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("addDocument with null docId is silently ignored")
    void testNullDocId() {
        assertDoesNotThrow(() -> index.addDocument(null, "some content"));
        assertEquals(0, index.documentCount());
    }

    @Test
    @DisplayName("addDocument with null content produces no tokens")
    void testNullContent() {
        assertDoesNotThrow(() -> index.addDocument("d1", null));
        // doc not actually indexed (no tokens)
        assertEquals(0, index.size());
    }

    @Test
    @DisplayName("addDocument with blank content produces no tokens")
    void testBlankContent() {
        assertDoesNotThrow(() -> index.addDocument("d1", "   "));
        assertEquals(0, index.size());
    }

    @Test
    @DisplayName("search with null returns empty set")
    void testSearchNull() {
        Set<String> result = index.search(null);
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("search with blank string returns empty set")
    void testSearchBlank() {
        assertTrue(index.search("").isEmpty());
        assertTrue(index.search("   ").isEmpty());
    }

    @Test
    @DisplayName("Re-indexing a document updates its words correctly")
    void testReindexDocument() {
        index.addDocument("d1", "apple banana");
        assertTrue(index.search("apple").contains("d1"));
        assertTrue(index.search("banana").contains("d1"));

        // Re-index with different content
        index.addDocument("d1", "cherry");
        assertFalse(index.search("apple").contains("d1"),
                "old word 'apple' should be gone after re-index");
        assertFalse(index.search("banana").contains("d1"));
        assertTrue(index.search("cherry").contains("d1"));
    }

    // -----------------------------------------------------------------------
    // Concurrency
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("Concurrent reads and writes from 10 threads produce consistent state")
    void testConcurrentReadsAndWrites() throws InterruptedException {
        final int THREAD_COUNT = 10;
        final int DOCS_PER_THREAD = 50;

        ExecutorService exec = Executors.newFixedThreadPool(THREAD_COUNT);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch  = new CountDownLatch(THREAD_COUNT);
        AtomicInteger errors = new AtomicInteger(0);

        for (int t = 0; t < THREAD_COUNT; t++) {
            final int threadId = t;
            exec.submit(() -> {
                try {
                    startLatch.await();
                    for (int d = 0; d < DOCS_PER_THREAD; d++) {
                        String docId = "thread-" + threadId + "-doc-" + d;
                        index.addDocument(docId, "word" + threadId + " common shared");
                        // interleave reads
                        index.search("common");
                        index.search("shared");
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();                          // release all threads
        assertTrue(doneLatch.await(30, TimeUnit.SECONDS), "Timed out waiting for threads");
        exec.shutdown();

        assertEquals(0, errors.get(), "No thread should have thrown an exception");
        assertEquals(THREAD_COUNT * DOCS_PER_THREAD, index.documentCount(),
                "All documents should be indexed");
        // "common" and "shared" should appear in every document
        assertEquals(THREAD_COUNT * DOCS_PER_THREAD, index.search("common").size());
        assertEquals(THREAD_COUNT * DOCS_PER_THREAD, index.search("shared").size());
    }

    @Test
    @DisplayName("Concurrent writes then concurrent reads see all documents")
    void testConcurrentWritesThenReads() throws InterruptedException {
        final int WRITERS = 5;
        final int DOCS_PER_WRITER = 100;

        // Phase 1: parallel writes
        ExecutorService writers = Executors.newFixedThreadPool(WRITERS);
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int w = 0; w < WRITERS; w++) {
            final int wId = w;
            futures.add(writers.submit(() -> {
                for (int d = 0; d < DOCS_PER_WRITER; d++) {
                    index.addDocument("w" + wId + "d" + d, "token" + wId + " universal");
                }
            }));
        }
        for (var f : futures) {
            try { f.get(); } catch (Exception e) { fail("Writer threw: " + e); }
        }
        writers.shutdown();

        // Phase 2: parallel reads
        ExecutorService readers = Executors.newFixedThreadPool(WRITERS);
        AtomicInteger readErrors = new AtomicInteger(0);
        CountDownLatch rl = new CountDownLatch(WRITERS);
        for (int r = 0; r < WRITERS; r++) {
            readers.submit(() -> {
                try {
                    Set<String> universal = index.search("universal");
                    if (universal.size() != WRITERS * DOCS_PER_WRITER) {
                        readErrors.incrementAndGet();
                    }
                } finally {
                    rl.countDown();
                }
            });
        }
        assertTrue(rl.await(10, TimeUnit.SECONDS));
        readers.shutdown();

        assertEquals(0, readErrors.get(), "All readers should see the complete index");
    }
}
