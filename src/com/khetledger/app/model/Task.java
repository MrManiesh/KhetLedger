package com.khetledger.app.model;

/**
 * Represents an isolated field task / work category (e.g. "Cutting the Field").
 * Workers, attendance, and payments inside each task have zero overlap with other tasks.
 */
public class Task {
    public long id;
    public String name;
    public String seasonNote;
    public boolean isArchived;
    public long createdAt;

    public Task(long id, String name, String seasonNote, long createdAt) {
        this(id, name, seasonNote, false, createdAt);
    }

    public Task(long id, String name, String seasonNote, boolean isArchived, long createdAt) {
        this.id = id;
        this.name = name;
        this.seasonNote = seasonNote == null ? "" : seasonNote;
        this.isArchived = isArchived;
        this.createdAt = createdAt;
    }
}
