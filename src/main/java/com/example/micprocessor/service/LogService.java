package com.example.micprocessor.service;

import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Global in-memory log shared across all pages.
 * Entries are kept up to {@link #MAX_ENTRIES} and can be
 * posted/read via REST.
 */
@ApplicationScoped
public class LogService {

    private static final int MAX_ENTRIES = 500;

    private final CopyOnWriteArrayList<Entry> entries = new CopyOnWriteArrayList<>();

    public void log(String message, String color) {
        entries.add(new Entry(Instant.now(), message, color != null ? color : "#8899aa"));
        // Trim from head if over limit
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
    }

    /** Returns a snapshot of all entries, newest last. */
    public List<Entry> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /** Returns entries after the given index (for polling). */
    public List<Entry> getSince(int index) {
        List<Entry> all = entries;
        if (index >= all.size()) return List.of();
        return Collections.unmodifiableList(new ArrayList<>(all.subList(index, all.size())));
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }

    public record Entry(Instant time, String message, String color) {}
}
