package com.khetledger.app.model;

/**
 * Aggregated totals for a single task (optionally filtered by date range).
 */
public class TaskSummary {
    public Task task;
    public int totalWorkers;
    public int workersWorked;
    public double totalEffectiveDays;
    public double totalExpense;
    public double totalPaid;

    public TaskSummary(Task task) {
        this.task = task;
    }

    public double getBalanceDue() {
        return totalExpense - totalPaid;
    }
}
