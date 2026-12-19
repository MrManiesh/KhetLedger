package com.khetledger.app.model;

/**
 * Represents a worker scoped strictly to a single Task.
 */
public class Worker {
    public long id;
    public long taskId;
    public String name;
    public double dailyWage;
    public long createdAt;

    public Worker(long id, long taskId, String name, double dailyWage, long createdAt) {
        this.id = id;
        this.taskId = taskId;
        this.name = name;
        this.dailyWage = dailyWage;
        this.createdAt = createdAt;
    }
}
