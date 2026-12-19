package com.khetledger.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated data for generating a date-range or per-task PDF Statement.
 */
public class StatementData {
    public Task singleTask; // null when All Tasks
    public String startDate; // null/empty when All Dates
    public String endDate;   // null/empty when All Dates
    public DashboardSummary summary;
    public final List<WorkerRow> workerRows = new ArrayList<>();
    public final List<PaymentRow> paymentRows = new ArrayList<>();
    public final List<AttendanceRow> attendanceRows = new ArrayList<>();

    public static final class WorkerRow {
        public String taskName;
        public WorkerSummary summary;

        public WorkerRow(String taskName, WorkerSummary summary) {
            this.taskName = taskName;
            this.summary = summary;
        }
    }

    public static final class PaymentRow {
        public String taskName;
        public String workerName;
        public PaymentRecord record;

        public PaymentRow(String taskName, String workerName, PaymentRecord record) {
            this.taskName = taskName;
            this.workerName = workerName;
            this.record = record;
        }
    }

    public static final class AttendanceRow {
        public String taskName;
        public String workerName;
        public AttendanceRecord record;

        public AttendanceRow(String taskName, String workerName, AttendanceRecord record) {
            this.taskName = taskName;
            this.workerName = workerName;
            this.record = record;
        }
    }
}
