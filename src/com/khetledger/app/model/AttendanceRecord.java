package com.khetledger.app.model;

/**
 * Daily attendance entry for a worker in a task.
 * status: 2 = Full Day (1.0x), 1 = Half Day (0.5x), 0 = Absent (0.0x).
 * extraAmount: optional overtime/bonus (+) or deduction (-).
 */
public class AttendanceRecord {
    public static final int STATUS_ABSENT = 0;
    public static final int STATUS_HALF = 1;
    public static final int STATUS_FULL = 2;

    public long id;
    public long taskId;
    public long workerId;
    public String workDate;
    public int status;
    public double wageSnapshot;
    public double extraAmount;
    public String extraNote;

    public AttendanceRecord(long id, long taskId, long workerId, String workDate, int status, double wageSnapshot) {
        this(id, taskId, workerId, workDate, status, wageSnapshot, 0.0, "");
    }

    public AttendanceRecord(long id, long taskId, long workerId, String workDate,
                            int status, double wageSnapshot, double extraAmount, String extraNote) {
        this.id = id;
        this.taskId = taskId;
        this.workerId = workerId;
        this.workDate = workDate;
        this.status = status;
        this.wageSnapshot = wageSnapshot;
        this.extraAmount = extraAmount;
        this.extraNote = extraNote == null ? "" : extraNote;
    }

    public double getBaseAmount() {
        if (status == STATUS_FULL) return wageSnapshot;
        if (status == STATUS_HALF) return wageSnapshot * 0.5;
        return 0.0;
    }

    public double getEarnedAmount() {
        return getBaseAmount() + extraAmount;
    }
}
