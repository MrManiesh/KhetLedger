package com.khetledger.app.util;

import android.content.ContentResolver;
import android.net.Uri;

import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.PaymentRecord;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.model.Worker;
import com.khetledger.app.model.WorkerSummary;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline CSV report generation and JSON backup/restore helpers using Android SAF.
 */
public final class ExportImportUtils {

    private ExportImportUtils() {}

    public static String buildAllTasksCsv(DatabaseHelper db) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Task,Status,Season/Note,Worker Name,Daily Wage (INR),Full Days,Half Days,Absent Days,Effective Days,Overtime/Adj (INR),Total Earned (INR),Paid (INR),Balance Due (INR)\n");

        List<Task> tasks = db.getAllTasks();
        double grandEarned = 0;
        double grandPaid = 0;

        for (Task t : tasks) {
            String taskStatus = t.isArchived ? "Completed" : "Active";
            List<WorkerSummary> workers = db.getWorkerSummariesForTask(t.id);
            if (workers.isEmpty()) {
                sb.append(csvCell(t.name)).append(',')
                  .append(taskStatus).append(',')
                  .append(csvCell(t.seasonNote)).append(',')
                  .append("(No workers),0,0,0,0,0,0,0,0,0\n");
                continue;
            }
            for (WorkerSummary ws : workers) {
                grandEarned += ws.totalEarned;
                grandPaid += ws.totalPaid;
                sb.append(csvCell(t.name)).append(',')
                  .append(taskStatus).append(',')
                  .append(csvCell(t.seasonNote)).append(',')
                  .append(csvCell(ws.worker.name)).append(',')
                  .append(FormatUtils.formatPlainAmount(ws.worker.dailyWage)).append(',')
                  .append(ws.fullDays).append(',')
                  .append(ws.halfDays).append(',')
                  .append(ws.absentDays).append(',')
                  .append(FormatUtils.formatDays(ws.getEffectiveDays())).append(',')
                  .append(FormatUtils.formatPlainAmount(ws.totalExtra)).append(',')
                  .append(FormatUtils.formatPlainAmount(ws.totalEarned)).append(',')
                  .append(FormatUtils.formatPlainAmount(ws.totalPaid)).append(',')
                  .append(FormatUtils.formatPlainAmount(ws.getBalanceDue())).append('\n');
            }
        }

        sb.append("\nTOTAL,,,,,,,,,,")
          .append(FormatUtils.formatPlainAmount(grandEarned)).append(',')
          .append(FormatUtils.formatPlainAmount(grandPaid)).append(',')
          .append(FormatUtils.formatPlainAmount(grandEarned - grandPaid)).append('\n');
        return sb.toString();
    }

    public static String buildTaskDetailCsv(DatabaseHelper db, long taskId) {
        Task task = db.getTaskById(taskId);
        if (task == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Task: ").append(csvCell(task.name));
        if (!task.seasonNote.isEmpty()) {
            sb.append(" (").append(csvCell(task.seasonNote)).append(")");
        }
        sb.append(task.isArchived ? " [Completed]" : " [Active]");
        sb.append("\n\n");

        sb.append("WORKER SUMMARY\n");
        sb.append("Worker Name,Daily Wage (INR),Full Days,Half Days,Absent Days,Effective Days,Overtime/Adj (INR),Total Earned (INR),Paid (INR),Balance Due (INR)\n");
        List<WorkerSummary> summaries = db.getWorkerSummariesForTask(taskId);
        Map<Long, String> workerNames = new HashMap<>();
        TaskSummary ts = db.getTaskSummary(task, null, null);
        for (WorkerSummary ws : summaries) {
            workerNames.put(ws.worker.id, ws.worker.name);
            sb.append(csvCell(ws.worker.name)).append(',')
              .append(FormatUtils.formatPlainAmount(ws.worker.dailyWage)).append(',')
              .append(ws.fullDays).append(',')
              .append(ws.halfDays).append(',')
              .append(ws.absentDays).append(',')
              .append(FormatUtils.formatDays(ws.getEffectiveDays())).append(',')
              .append(FormatUtils.formatPlainAmount(ws.totalExtra)).append(',')
              .append(FormatUtils.formatPlainAmount(ws.totalEarned)).append(',')
              .append(FormatUtils.formatPlainAmount(ws.totalPaid)).append(',')
              .append(FormatUtils.formatPlainAmount(ws.getBalanceDue())).append('\n');
        }
        sb.append("TASK TOTAL,,,,,").append(FormatUtils.formatDays(ts.totalEffectiveDays)).append(",,")
          .append(FormatUtils.formatPlainAmount(ts.totalExpense)).append(',')
          .append(FormatUtils.formatPlainAmount(ts.totalPaid)).append(',')
          .append(FormatUtils.formatPlainAmount(ts.getBalanceDue())).append('\n');

        sb.append("\nDAILY ATTENDANCE LOG\n");
        sb.append("Date,Worker Name,Status,Base Wage (INR),Overtime/Adj (INR),Total Earned (INR),Adj Note\n");
        List<AttendanceRecord> logs = db.getAttendanceForTask(taskId);
        for (AttendanceRecord rec : logs) {
            String wName = workerNames.get(rec.workerId);
            if (wName == null) wName = "Worker #" + rec.workerId;
            String statusLabel = rec.status == AttendanceRecord.STATUS_FULL ? "Full Day"
                    : (rec.status == AttendanceRecord.STATUS_HALF ? "Half Day" : "Absent");
            sb.append(rec.workDate).append(',')
              .append(csvCell(wName)).append(',')
              .append(statusLabel).append(',')
              .append(FormatUtils.formatPlainAmount(rec.getBaseAmount())).append(',')
              .append(FormatUtils.formatPlainAmount(rec.extraAmount)).append(',')
              .append(FormatUtils.formatPlainAmount(rec.getEarnedAmount())).append(',')
              .append(csvCell(rec.extraNote)).append('\n');
        }

        return sb.toString();
    }

    public static String buildJsonBackup(DatabaseHelper db) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("app", "KhetLedger");
        root.put("version", 2);
        root.put("exportedAt", System.currentTimeMillis());

        JSONArray tasksArr = new JSONArray();
        for (Task t : db.getAllTasks()) {
            JSONObject obj = new JSONObject();
            obj.put("id", t.id);
            obj.put("name", t.name);
            obj.put("seasonNote", t.seasonNote);
            obj.put("isArchived", t.isArchived);
            obj.put("createdAt", t.createdAt);
            tasksArr.put(obj);
        }
        root.put("tasks", tasksArr);

        JSONArray workersArr = new JSONArray();
        for (Worker w : db.getAllWorkers()) {
            JSONObject obj = new JSONObject();
            obj.put("id", w.id);
            obj.put("taskId", w.taskId);
            obj.put("name", w.name);
            obj.put("dailyWage", w.dailyWage);
            obj.put("createdAt", w.createdAt);
            workersArr.put(obj);
        }
        root.put("workers", workersArr);

        JSONArray attArr = new JSONArray();
        for (AttendanceRecord a : db.getAllAttendanceRecords()) {
            JSONObject obj = new JSONObject();
            obj.put("id", a.id);
            obj.put("taskId", a.taskId);
            obj.put("workerId", a.workerId);
            obj.put("workDate", a.workDate);
            obj.put("status", a.status);
            obj.put("wageSnapshot", a.wageSnapshot);
            obj.put("extraAmount", a.extraAmount);
            obj.put("extraNote", a.extraNote);
            attArr.put(obj);
        }
        root.put("attendance", attArr);

        JSONArray payArr = new JSONArray();
        for (PaymentRecord p : db.getAllPayments()) {
            JSONObject obj = new JSONObject();
            obj.put("id", p.id);
            obj.put("taskId", p.taskId);
            obj.put("workerId", p.workerId);
            obj.put("payDate", p.payDate);
            obj.put("amount", p.amount);
            obj.put("note", p.note);
            obj.put("createdAt", p.createdAt);
            payArr.put(obj);
        }
        root.put("payments", payArr);

        return root.toString(2);
    }

    public static void restoreJsonBackup(DatabaseHelper db, String jsonContent) throws JSONException {
        JSONObject root = new JSONObject(jsonContent);
        if (!"KhetLedger".equals(root.optString("app"))) {
            throw new JSONException("Invalid backup file: not a KhetLedger backup.");
        }

        List<Task> tasks = new ArrayList<>();
        JSONArray tasksArr = root.getJSONArray("tasks");
        for (int i = 0; i < tasksArr.length(); i++) {
            JSONObject o = tasksArr.getJSONObject(i);
            tasks.add(new Task(
                    o.getLong("id"),
                    o.getString("name"),
                    o.optString("seasonNote", ""),
                    o.optBoolean("isArchived", false),
                    o.optLong("createdAt", System.currentTimeMillis())
            ));
        }

        List<Worker> workers = new ArrayList<>();
        JSONArray workersArr = root.getJSONArray("workers");
        for (int i = 0; i < workersArr.length(); i++) {
            JSONObject o = workersArr.getJSONObject(i);
            workers.add(new Worker(
                    o.getLong("id"),
                    o.getLong("taskId"),
                    o.getString("name"),
                    o.getDouble("dailyWage"),
                    o.optLong("createdAt", System.currentTimeMillis())
            ));
        }

        List<AttendanceRecord> attendanceList = new ArrayList<>();
        JSONArray attArr = root.getJSONArray("attendance");
        for (int i = 0; i < attArr.length(); i++) {
            JSONObject o = attArr.getJSONObject(i);
            attendanceList.add(new AttendanceRecord(
                    o.getLong("id"),
                    o.getLong("taskId"),
                    o.getLong("workerId"),
                    o.getString("workDate"),
                    o.getInt("status"),
                    o.getDouble("wageSnapshot"),
                    o.optDouble("extraAmount", 0.0),
                    o.optString("extraNote", "")
            ));
        }

        List<PaymentRecord> paymentList = new ArrayList<>();
        JSONArray payArr = root.optJSONArray("payments");
        if (payArr != null) {
            for (int i = 0; i < payArr.length(); i++) {
                JSONObject o = payArr.getJSONObject(i);
                paymentList.add(new PaymentRecord(
                        o.getLong("id"),
                        o.getLong("taskId"),
                        o.getLong("workerId"),
                        o.getString("payDate"),
                        o.getDouble("amount"),
                        o.optString("note", ""),
                        o.optLong("createdAt", System.currentTimeMillis())
                ));
            }
        }

        db.restoreFromBackup(tasks, workers, attendanceList, paymentList);
    }

    public static void writeTextToUri(ContentResolver resolver, Uri uri, String content) throws IOException {
        try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException("Could not open output stream.");
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    public static String readTextFromUri(ContentResolver resolver, Uri uri) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open input stream.");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            char[] buf = new char[4096];
            int n;
            while ((n = reader.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    private static String csvCell(String val) {
        if (val == null) return "";
        String s = val.replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s + "\"";
        }
        return s;
    }
}
