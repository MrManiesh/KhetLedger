package com.khetledger.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated dashboard totals across filtered tasks and date range.
 */
public class DashboardSummary {
    public double totalExpense;
    public double totalPaid;
    public int workersWorked;
    public int totalRegisteredWorkers;
    public double totalEffectiveDays;
    public final List<TaskSummary> taskSummaries = new ArrayList<>();

    public double getBalanceDue() {
        return totalExpense - totalPaid;
    }
}
