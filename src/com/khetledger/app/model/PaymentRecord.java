package com.khetledger.app.model;

/**
 * Payment or advance given to a worker inside a specific task.
 */
public class PaymentRecord {
    public long id;
    public long taskId;
    public long workerId;
    public String payDate;
    public double amount;
    public String note;
    public long createdAt;

    public PaymentRecord(long id, long taskId, long workerId, String payDate, double amount, String note, long createdAt) {
        this.id = id;
        this.taskId = taskId;
        this.workerId = workerId;
        this.payDate = payDate;
        this.amount = amount;
        this.note = note == null ? "" : note;
        this.createdAt = createdAt;
    }
}
