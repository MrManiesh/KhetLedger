package com.khetledger.app.model;

/**
 * Aggregated attendance, wages earned, adjustments, and payments for a single worker within a task.
 */
public class WorkerSummary {
    public Worker worker;
    public int fullDays;
    public int halfDays;
    public int absentDays;
    public double totalExtra;
    public double totalEarned;
    public double totalPaid;

    public WorkerSummary(Worker worker) {
        this.worker = worker;
    }

    public double getEffectiveDays() {
        return fullDays + (halfDays * 0.5);
    }

    public double getBalanceDue() {
        return totalEarned - totalPaid;
    }
}
