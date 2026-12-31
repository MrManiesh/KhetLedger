package com.khetledger.app.model;

/**
 * Single day data point for the 7-day expense and worker headcount mini bar chart.
 */
public class DailyChartPoint {
    public String isoDate;
    public String shortLabel;
    public double expense;
    public int workersWorked;

    public DailyChartPoint(String isoDate, String shortLabel, double expense, int workersWorked) {
        this.isoDate = isoDate;
        this.shortLabel = shortLabel;
        this.expense = expense;
        this.workersWorked = workersWorked;
    }
}
