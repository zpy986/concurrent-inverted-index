package com.indexengine;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe inverted index backed by a ReentrantReadWriteLock.
 * Maps each word (token) to the set of document IDs that contain it.
 */
public class InvertedIndex {

    // word -> set of document IDs
    private final Map<String, Set<String>> index = new HashMap<>();

    // document ID -> set of words (needed for removeDocument)
    private final Map<String, Set<String>> docWords = new HashMap<>();

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final ReentrantReadWriteLock.ReadLock  readLock  = lock.readLock();
    private final ReentrantReadWriteLock.WriteLock writeLock = lock.writeLock();

    /**
     * Tokenize content: split on non-word characters, lowercase, skip blanks.
     */
    private Set<String> tokenize(String content) {
        if (content == null || content.isBlank()) {
            return Collections.emptySet();
        }
        Set<String> tokens = new HashSet<>();
        for (String token : content.split("\\W+")) {
            if (!token.isEmpty()) {
                tokens.add(token.toLowerCase());
            }
        }
        return tokens;
    }

    /**
     * Add (or re-index) a document.
     *
     * @param docId   unique document identifier
     * @param content raw text of the document
     */
    public void addDocument(String docId, String content) {
        if (docId == null) {
            return;
        }
        Set<String> tokens = tokenize(content);

        writeLock.lock();
        try {
            // If the document was already indexed, remove stale entries first
            Set<String> existing = docWords.get(docId);
            if (existing != null) {
                for (String word : existing) {
                    Set<String> docs = index.get(word);
                    if (docs != null) {
                        docs.remove(docId);
                        if (docs.isEmpty()) {
                            index.remove(word);
                        }
                    }
                }
            }

            if (tokens.isEmpty()) {
                docWords.remove(docId);
                return;
            }

            docWords.put(docId, tokens);
            for (String word : tokens) {
                index.computeIfAbsent(word, k -> new HashSet<>()).add(docId);
            }
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Search for documents containing the given word (exact, lowercase).
     *
     * @param word the query word
     * @return an unmodifiable snapshot of matching document IDs, never null
     */
    public Set<String> search(String word) {
        if (word == null || word.isBlank()) {
            return Collections.emptySet();
        }
        String normalized = word.toLowerCase().trim();

        readLock.lock();
        try {
            Set<String> result = index.get(normalized);
            if (result == null) {
                return Collections.emptySet();
            }
            // Return a snapshot so callers see a stable view
            return Collections.unmodifiableSet(new HashSet<>(result));
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Remove a document from the index entirely.
     *
     * @param docId the document to remove
     */
    public void removeDocument(String docId) {
        if (docId == null) {
            return;
        }

        writeLock.lock();
        try {
            Set<String> words = docWords.remove(docId);
            if (words == null) {
                return;
            }
            for (String word : words) {
                Set<String> docs = index.get(word);
                if (docs != null) {
                    docs.remove(docId);
                    if (docs.isEmpty()) {
                        index.remove(word);
                    }
                }
            }
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Add a document using a pre-computed token set (supplied by IndexBuilder
     * after its parallel preprocessing phase).  Avoids redundant tokenisation
     * work and keeps the write-lock held for the minimum possible time.
     *
     * @param docId  unique document identifier
     * @param tokens pre-computed, normalised token set for this document
     */
    public void addPreprocessed(String docId, Set<String> tokens) {
        if (docId == null) {
            return;
        }
        if (tokens == null) {
            tokens = Collections.emptySet();
        }

        writeLock.lock();
        try {
            // Remove any stale entries for a previous version of this document
            Set<String> existing = docWords.get(docId);
            if (existing != null) {
                for (String word : existing) {
                    Set<String> docs = index.get(word);
                    if (docs != null) {
                        docs.remove(docId);
                        if (docs.isEmpty()) {
                            index.remove(word);
                        }
                    }
                }
            }

            if (tokens.isEmpty()) {
                docWords.remove(docId);
                return;
            }

            docWords.put(docId, new HashSet<>(tokens));
            for (String word : tokens) {
                index.computeIfAbsent(word, k -> new HashSet<>()).add(docId);
            }
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * @return the number of unique words in the index
     */
    public int size() {
        readLock.lock();
        try {
            return index.size();
        } finally {
            readLock.unlock();
        }
    }

    /**
     * @return the number of indexed documents
     */
    public int documentCount() {
        readLock.lock();
        try {
            return docWords.size();
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Remove all documents and words from the index.
     */
    public void clear() {
        writeLock.lock();
        try {
            index.clear();
            docWords.clear();
        } finally {
            writeLock.unlock();
        }
    }
}
