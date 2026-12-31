package com.khetledger.app.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.khetledger.app.model.AttendanceRecord;
import com.khetledger.app.model.DailyChartPoint;
import com.khetledger.app.model.DashboardSummary;
import com.khetledger.app.model.PaymentRecord;
import com.khetledger.app.model.StatementData;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.model.Worker;
import com.khetledger.app.model.WorkerSummary;
import com.khetledger.app.util.DateUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Local SQLite storage for KhetLedger.
 * Every worker, attendance row, and payment is strictly scoped to a single task_id.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "khetledger.db";
    private static final int DB_VERSION = 2;

    private static DatabaseHelper instance;

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "season_note TEXT NOT NULL DEFAULT '', "
                + "is_archived INTEGER NOT NULL DEFAULT 0, "
                + "created_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE workers ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "task_id INTEGER NOT NULL, "
                + "name TEXT NOT NULL, "
                + "daily_wage REAL NOT NULL, "
                + "created_at INTEGER NOT NULL, "
                + "FOREIGN KEY(task_id) REFERENCES tasks(id) ON DELETE CASCADE)");

        db.execSQL("CREATE TABLE attendance ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "task_id INTEGER NOT NULL, "
                + "worker_id INTEGER NOT NULL, "
                + "work_date TEXT NOT NULL, "
                + "status INTEGER NOT NULL, "
                + "wage_snapshot REAL NOT NULL, "
                + "extra_amount REAL NOT NULL DEFAULT 0, "
                + "extra_note TEXT NOT NULL DEFAULT '', "
                + "UNIQUE(worker_id, work_date), "
                + "FOREIGN KEY(task_id) REFERENCES tasks(id) ON DELETE CASCADE, "
                + "FOREIGN KEY(worker_id) REFERENCES workers(id) ON DELETE CASCADE)");

        db.execSQL("CREATE TABLE payments ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "task_id INTEGER NOT NULL, "
                + "worker_id INTEGER NOT NULL, "
                + "pay_date TEXT NOT NULL, "
                + "amount REAL NOT NULL, "
                + "note TEXT NOT NULL DEFAULT '', "
                + "created_at INTEGER NOT NULL, "
                + "FOREIGN KEY(task_id) REFERENCES tasks(id) ON DELETE CASCADE, "
                + "FOREIGN KEY(worker_id) REFERENCES workers(id) ON DELETE CASCADE)");

        db.execSQL("CREATE INDEX idx_workers_task ON workers(task_id)");
        db.execSQL("CREATE INDEX idx_att_task_date ON attendance(task_id, work_date)");
        db.execSQL("CREATE INDEX idx_att_worker ON attendance(worker_id)");
        db.execSQL("CREATE INDEX idx_pay_worker ON payments(worker_id)");
        db.execSQL("CREATE INDEX idx_pay_task_date ON payments(task_id, pay_date)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE attendance ADD COLUMN extra_amount REAL NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE attendance ADD COLUMN extra_note TEXT NOT NULL DEFAULT ''");
        }
    }

    // ==================== TASKS ====================

    public long insertTask(String name, String seasonNote) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("season_note", seasonNote == null ? "" : seasonNote.trim());
        cv.put("is_archived", 0);
        cv.put("created_at", System.currentTimeMillis());
        return db.insert("tasks", null, cv);
    }

    public void updateTask(long taskId, String name, String seasonNote) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("name", name.trim());
        cv.put("season_note", seasonNote == null ? "" : seasonNote.trim());
        db.update("tasks", cv, "id = ?", new String[]{String.valueOf(taskId)});
    }

    public void setTaskArchived(long taskId, boolean archived) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_archived", archived ? 1 : 0);
        db.update("tasks", cv, "id = ?", new String[]{String.valueOf(taskId)});
    }

    public void deleteTask(long taskId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("tasks", "id = ?", new String[]{String.valueOf(taskId)});
    }

    public Task getTaskById(long taskId) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, name, season_note, is_archived, created_at FROM tasks WHERE id = ?",
                new String[]{String.valueOf(taskId)})) {
            if (c.moveToFirst()) {
                return new Task(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getLong(4));
            }
        }
        return null;
    }

    public List<Task> getAllTasks() {
        List<Task> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, name, season_note, is_archived, created_at FROM tasks ORDER BY is_archived ASC, created_at DESC, id DESC",
                null)) {
            while (c.moveToNext()) {
                list.add(new Task(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getLong(4)));
            }
        }
        return list;
    }

    public List<Task> getTasksByArchived(boolean archived) {
        List<Task> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, name, season_note, is_archived, created_at FROM tasks WHERE is_archived = ? ORDER BY created_at DESC, id DESC",
                new String[]{archived ? "1" : "0"})) {
            while (c.moveToNext()) {
                list.add(new Task(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getLong(4)));
            }
        }
        return list;
    }

    // ==================== WORKERS ====================

    public long insertWorker(long taskId, String name, double dailyWage) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("task_id", taskId);
        cv.put("name", name.trim());
        cv.put("daily_wage", dailyWage);
        cv.put("created_at", System.currentTimeMillis());
        return db.insert("workers", null, cv);
    }

    public int copyWorkersToTask(long targetTaskId, List<Worker> sourceWorkers) {
        if (sourceWorkers == null || sourceWorkers.isEmpty()) return 0;
        SQLiteDatabase db = getWritableDatabase();
        int count = 0;
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            for (Worker src : sourceWorkers) {
                ContentValues cv = new ContentValues();
                cv.put("task_id", targetTaskId);
                cv.put("name", src.name.trim());
                cv.put("daily_wage", src.dailyWage);
                cv.put("created_at", now);
                db.insert("workers", null, cv);
                count++;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return count;
    }

    public void updateWorker(long workerId, String name, double dailyWage, boolean updatePastAttendance) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name.trim());
            cv.put("daily_wage", dailyWage);
            db.update("workers", cv, "id = ?", new String[]{String.valueOf(workerId)});

            if (updatePastAttendance) {
                ContentValues attCv = new ContentValues();
                attCv.put("wage_snapshot", dailyWage);
                db.update("attendance", attCv, "worker_id = ?", new String[]{String.valueOf(workerId)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void deleteWorker(long workerId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("workers", "id = ?", new String[]{String.valueOf(workerId)});
    }

    public Worker getWorkerById(long workerId) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, task_id, name, daily_wage, created_at FROM workers WHERE id = ?",
                new String[]{String.valueOf(workerId)})) {
            if (c.moveToFirst()) {
                return new Worker(c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3), c.getLong(4));
            }
        }
        return null;
    }

    public List<Worker> getWorkersForTask(long taskId) {
        List<Worker> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, name, daily_wage, created_at FROM workers WHERE task_id = ? ORDER BY name COLLATE NOCASE ASC",
                new String[]{String.valueOf(taskId)})) {
            while (c.moveToNext()) {
                list.add(new Worker(c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3), c.getLong(4)));
            }
        }
        return list;
    }

    public List<Worker> getAllWorkers() {
        List<Worker> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, task_id, name, daily_wage, created_at FROM workers ORDER BY id ASC", null)) {
            while (c.moveToNext()) {
                list.add(new Worker(c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3), c.getLong(4)));
            }
        }
        return list;
    }

    // ==================== ATTENDANCE ====================

    public void setAttendance(long taskId, long workerId, String workDate, int status, double wageSnapshot) {
        SQLiteDatabase db = getWritableDatabase();
        double existingExtra = 0.0;
        String existingNote = "";
        try (Cursor c = db.rawQuery(
                "SELECT extra_amount, extra_note FROM attendance WHERE worker_id = ? AND work_date = ?",
                new String[]{String.valueOf(workerId), workDate})) {
            if (c.moveToFirst()) {
                existingExtra = c.getDouble(0);
                existingNote = c.getString(1);
            }
        }
        setAttendance(taskId, workerId, workDate, status, wageSnapshot, existingExtra, existingNote);
    }

    public void setAttendance(long taskId, long workerId, String workDate, int status,
                              double wageSnapshot, double extraAmount, String extraNote) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("task_id", taskId);
        cv.put("worker_id", workerId);
        cv.put("work_date", workDate);
        cv.put("status", status);
        cv.put("wage_snapshot", wageSnapshot);
        cv.put("extra_amount", extraAmount);
        cv.put("extra_note", extraNote == null ? "" : extraNote.trim());
        db.insertWithOnConflict("attendance", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void clearAttendance(long workerId, String workDate) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("attendance", "worker_id = ? AND work_date = ?", new String[]{String.valueOf(workerId), workDate});
    }

    public void deleteAttendanceById(long attendanceId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("attendance", "id = ?", new String[]{String.valueOf(attendanceId)});
    }

    public void markAllWorkersForDate(long taskId, String workDate, int status) {
        List<Worker> workers = getWorkersForTask(taskId);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Worker w : workers) {
                setAttendance(taskId, w.id, workDate, status, w.dailyWage);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void clearAllForDate(long taskId, String workDate) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("attendance", "task_id = ? AND work_date = ?", new String[]{String.valueOf(taskId), workDate});
    }

    public Map<Long, AttendanceRecord> getAttendanceMapForTaskAndDate(long taskId, String workDate) {
        Map<Long, AttendanceRecord> map = new HashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, work_date, status, wage_snapshot, extra_amount, extra_note FROM attendance WHERE task_id = ? AND work_date = ?",
                new String[]{String.valueOf(taskId), workDate})) {
            while (c.moveToNext()) {
                AttendanceRecord rec = new AttendanceRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                        c.getInt(4), c.getDouble(5), c.getDouble(6), c.getString(7));
                map.put(rec.workerId, rec);
            }
        }
        return map;
    }

    public List<AttendanceRecord> getAttendanceForWorker(long workerId) {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, work_date, status, wage_snapshot, extra_amount, extra_note FROM attendance WHERE worker_id = ? ORDER BY work_date DESC, id DESC",
                new String[]{String.valueOf(workerId)})) {
            while (c.moveToNext()) {
                list.add(new AttendanceRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                        c.getInt(4), c.getDouble(5), c.getDouble(6), c.getString(7)));
            }
        }
        return list;
    }

    public List<AttendanceRecord> getAttendanceForTask(long taskId) {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, work_date, status, wage_snapshot, extra_amount, extra_note FROM attendance WHERE task_id = ? ORDER BY work_date DESC, worker_id ASC",
                new String[]{String.valueOf(taskId)})) {
            while (c.moveToNext()) {
                list.add(new AttendanceRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                        c.getInt(4), c.getDouble(5), c.getDouble(6), c.getString(7)));
            }
        }
        return list;
    }

    public List<AttendanceRecord> getAllAttendanceRecords() {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, work_date, status, wage_snapshot, extra_amount, extra_note FROM attendance ORDER BY id ASC", null)) {
            while (c.moveToNext()) {
                list.add(new AttendanceRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                        c.getInt(4), c.getDouble(5), c.getDouble(6), c.getString(7)));
            }
        }
        return list;
    }

    // ==================== PAYMENTS ====================

    public long insertPayment(long taskId, long workerId, String payDate, double amount, String note) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("task_id", taskId);
        cv.put("worker_id", workerId);
        cv.put("pay_date", payDate);
        cv.put("amount", amount);
        cv.put("note", note == null ? "" : note.trim());
        cv.put("created_at", System.currentTimeMillis());
        return db.insert("payments", null, cv);
    }

    public double insertBulkPayments(long taskId, String payDate, List<WorkerSummary> workersToSettle, String note) {
        if (workersToSettle == null || workersToSettle.isEmpty()) return 0.0;
        SQLiteDatabase db = getWritableDatabase();
        double totalPaid = 0.0;
        long now = System.currentTimeMillis();
        String cleanNote = note == null || note.trim().isEmpty() ? "Settlement" : note.trim();
        db.beginTransaction();
        try {
            for (WorkerSummary ws : workersToSettle) {
                double due = ws.getBalanceDue();
                if (due <= 0.005) continue;
                ContentValues cv = new ContentValues();
                cv.put("task_id", taskId);
                cv.put("worker_id", ws.worker.id);
                cv.put("pay_date", payDate);
                cv.put("amount", due);
                cv.put("note", cleanNote);
                cv.put("created_at", now);
                db.insert("payments", null, cv);
                totalPaid += due;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return totalPaid;
    }

    public void deletePayment(long paymentId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("payments", "id = ?", new String[]{String.valueOf(paymentId)});
    }

    public List<PaymentRecord> getPaymentsForWorker(long workerId) {
        List<PaymentRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, pay_date, amount, note, created_at FROM payments WHERE worker_id = ? ORDER BY pay_date DESC, id DESC",
                new String[]{String.valueOf(workerId)})) {
            while (c.moveToNext()) {
                list.add(new PaymentRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), c.getDouble(4), c.getString(5), c.getLong(6)));
            }
        }
        return list;
    }

    public List<PaymentRecord> getAllPayments() {
        List<PaymentRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, task_id, worker_id, pay_date, amount, note, created_at FROM payments ORDER BY id ASC", null)) {
            while (c.moveToNext()) {
                list.add(new PaymentRecord(
                        c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), c.getDouble(4), c.getString(5), c.getLong(6)));
            }
        }
        return list;
    }

    // ==================== SUMMARIES & DASHBOARD ====================

    public List<WorkerSummary> getWorkerSummariesForTask(long taskId) {
        return getWorkerSummariesForTask(taskId, null, null);
    }

    public List<WorkerSummary> getWorkerSummariesForTask(long taskId, String startDate, String endDate) {
        List<Worker> workers = getWorkersForTask(taskId);
        Map<Long, WorkerSummary> map = new HashMap<>();
        List<WorkerSummary> ordered = new ArrayList<>(workers.size());
        for (Worker w : workers) {
            WorkerSummary ws = new WorkerSummary(w);
            map.put(w.id, ws);
            ordered.add(ws);
        }

        boolean hasDateFilter = startDate != null && !startDate.isEmpty() && endDate != null && !endDate.isEmpty();
        String[] args = hasDateFilter
                ? new String[]{String.valueOf(taskId), startDate, endDate}
                : new String[]{String.valueOf(taskId)};

        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT worker_id, "
                        + "SUM(CASE WHEN status = 2 THEN 1 ELSE 0 END), "
                        + "SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), "
                        + "SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END), "
                        + "COALESCE(SUM(extra_amount), 0), "
                        + "COALESCE(SUM(CASE WHEN status = 2 THEN wage_snapshot WHEN status = 1 THEN wage_snapshot * 0.5 ELSE 0 END + extra_amount), 0) "
                        + "FROM attendance WHERE task_id = ?"
                        + (hasDateFilter ? " AND work_date >= ? AND work_date <= ?" : "")
                        + " GROUP BY worker_id",
                args)) {
            while (c.moveToNext()) {
                WorkerSummary ws = map.get(c.getLong(0));
                if (ws != null) {
                    ws.fullDays = c.getInt(1);
                    ws.halfDays = c.getInt(2);
                    ws.absentDays = c.getInt(3);
                    ws.totalExtra = c.getDouble(4);
                    ws.totalEarned = c.getDouble(5);
                }
            }
        }

        try (Cursor c = db.rawQuery(
                "SELECT worker_id, COALESCE(SUM(amount), 0) FROM payments WHERE task_id = ?"
                        + (hasDateFilter ? " AND pay_date >= ? AND pay_date <= ?" : "")
                        + " GROUP BY worker_id",
                args)) {
            while (c.moveToNext()) {
                WorkerSummary ws = map.get(c.getLong(0));
                if (ws != null) {
                    ws.totalPaid = c.getDouble(1);
                }
            }
        }

        return ordered;
    }

    public WorkerSummary getWorkerSummary(long workerId) {
        Worker worker = getWorkerById(workerId);
        if (worker == null) return null;
        WorkerSummary ws = new WorkerSummary(worker);
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor c = db.rawQuery(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN status = 2 THEN 1 ELSE 0 END), 0), "
                        + "COALESCE(SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), 0), "
                        + "COALESCE(SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END), 0), "
                        + "COALESCE(SUM(extra_amount), 0), "
                        + "COALESCE(SUM(CASE WHEN status = 2 THEN wage_snapshot WHEN status = 1 THEN wage_snapshot * 0.5 ELSE 0 END + extra_amount), 0) "
                        + "FROM attendance WHERE worker_id = ?",
                new String[]{String.valueOf(workerId)})) {
            if (c.moveToFirst()) {
                ws.fullDays = c.getInt(0);
                ws.halfDays = c.getInt(1);
                ws.absentDays = c.getInt(2);
                ws.totalExtra = c.getDouble(3);
                ws.totalEarned = c.getDouble(4);
            }
        }

        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE worker_id = ?",
                new String[]{String.valueOf(workerId)})) {
            if (c.moveToFirst()) {
                ws.totalPaid = c.getDouble(0);
            }
        }

        return ws;
    }

    public TaskSummary getTaskSummary(Task task, String startDate, String endDate) {
        TaskSummary summary = new TaskSummary(task);
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM workers WHERE task_id = ?",
                new String[]{String.valueOf(task.id)})) {
            if (c.moveToFirst()) {
                summary.totalWorkers = c.getInt(0);
            }
        }

        boolean hasDateFilter = startDate != null && !startDate.isEmpty() && endDate != null && !endDate.isEmpty();
        String attSql = "SELECT "
                + "COUNT(DISTINCT CASE WHEN status IN (1, 2) THEN worker_id END), "
                + "COALESCE(SUM(CASE WHEN status = 2 THEN 1.0 WHEN status = 1 THEN 0.5 ELSE 0.0 END), 0), "
                + "COALESCE(SUM(CASE WHEN status = 2 THEN wage_snapshot WHEN status = 1 THEN wage_snapshot * 0.5 ELSE 0 END + extra_amount), 0) "
                + "FROM attendance WHERE task_id = ?"
                + (hasDateFilter ? " AND work_date >= ? AND work_date <= ?" : "");
        String[] attArgs = hasDateFilter
                ? new String[]{String.valueOf(task.id), startDate, endDate}
                : new String[]{String.valueOf(task.id)};

        try (Cursor c = db.rawQuery(attSql, attArgs)) {
            if (c.moveToFirst()) {
                summary.workersWorked = c.getInt(0);
                summary.totalEffectiveDays = c.getDouble(1);
                summary.totalExpense = c.getDouble(2);
            }
        }

        String paySql = "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE task_id = ?"
                + (hasDateFilter ? " AND pay_date >= ? AND pay_date <= ?" : "");
        try (Cursor c = db.rawQuery(paySql, attArgs)) {
            if (c.moveToFirst()) {
                summary.totalPaid = c.getDouble(0);
            }
        }

        return summary;
    }

    public DashboardSummary getDashboardSummary(Long filterTaskId, String startDate, String endDate) {
        DashboardSummary dash = new DashboardSummary();
        List<Task> tasks;
        if (filterTaskId != null && filterTaskId > 0) {
            Task t = getTaskById(filterTaskId);
            tasks = new ArrayList<>();
            if (t != null) tasks.add(t);
        } else {
            tasks = getAllTasks();
        }

        for (Task t : tasks) {
            TaskSummary ts = getTaskSummary(t, startDate, endDate);
            dash.taskSummaries.add(ts);
            dash.totalExpense += ts.totalExpense;
            dash.totalPaid += ts.totalPaid;
            dash.workersWorked += ts.workersWorked;
            dash.totalRegisteredWorkers += ts.totalWorkers;
            dash.totalEffectiveDays += ts.totalEffectiveDays;
        }
        return dash;
    }

    public StatementData getStatementData(Long filterTaskId, String startDate, String endDate, boolean includeDailyAttendance) {
        StatementData data = new StatementData();
        data.startDate = startDate;
        data.endDate = endDate;
        if (filterTaskId != null && filterTaskId > 0) {
            data.singleTask = getTaskById(filterTaskId);
        }
        data.summary = getDashboardSummary(filterTaskId, startDate, endDate);

        boolean hasDateFilter = startDate != null && !startDate.isEmpty() && endDate != null && !endDate.isEmpty();
        for (TaskSummary ts : data.summary.taskSummaries) {
            List<WorkerSummary> wList = getWorkerSummariesForTask(ts.task.id, startDate, endDate);
            for (WorkerSummary ws : wList) {
                if (hasDateFilter && ws.fullDays == 0 && ws.halfDays == 0 && ws.absentDays == 0
                        && Math.abs(ws.totalPaid) < 0.005 && Math.abs(ws.totalExtra) < 0.005) {
                    continue;
                }
                data.workerRows.add(new StatementData.WorkerRow(ts.task.name, ws));
            }
        }

        SQLiteDatabase db = getReadableDatabase();
        List<String> payArgsList = new ArrayList<>();
        StringBuilder paySql = new StringBuilder(
                "SELECT t.name, w.name, p.id, p.task_id, p.worker_id, p.pay_date, p.amount, p.note, p.created_at "
                        + "FROM payments p "
                        + "JOIN tasks t ON p.task_id = t.id "
                        + "JOIN workers w ON p.worker_id = w.id WHERE 1=1");
        if (filterTaskId != null && filterTaskId > 0) {
            paySql.append(" AND p.task_id = ?");
            payArgsList.add(String.valueOf(filterTaskId));
        }
        if (hasDateFilter) {
            paySql.append(" AND p.pay_date >= ? AND p.pay_date <= ?");
            payArgsList.add(startDate);
            payArgsList.add(endDate);
        }
        paySql.append(" ORDER BY p.pay_date DESC, p.id DESC");
        try (Cursor c = db.rawQuery(paySql.toString(), payArgsList.toArray(new String[0]))) {
            while (c.moveToNext()) {
                PaymentRecord rec = new PaymentRecord(
                        c.getLong(2), c.getLong(3), c.getLong(4), c.getString(5),
                        c.getDouble(6), c.getString(7), c.getLong(8));
                data.paymentRows.add(new StatementData.PaymentRow(c.getString(0), c.getString(1), rec));
            }
        }

        if (includeDailyAttendance) {
            List<String> attArgsList = new ArrayList<>();
            StringBuilder attSql = new StringBuilder(
                    "SELECT t.name, w.name, a.id, a.task_id, a.worker_id, a.work_date, a.status, a.wage_snapshot, a.extra_amount, a.extra_note "
                            + "FROM attendance a "
                            + "JOIN tasks t ON a.task_id = t.id "
                            + "JOIN workers w ON a.worker_id = w.id WHERE 1=1");
            if (filterTaskId != null && filterTaskId > 0) {
                attSql.append(" AND a.task_id = ?");
                attArgsList.add(String.valueOf(filterTaskId));
            }
            if (hasDateFilter) {
                attSql.append(" AND a.work_date >= ? AND a.work_date <= ?");
                attArgsList.add(startDate);
                attArgsList.add(endDate);
            }
            attSql.append(" ORDER BY a.work_date DESC, t.name ASC, w.name COLLATE NOCASE ASC");
            try (Cursor c = db.rawQuery(attSql.toString(), attArgsList.toArray(new String[0]))) {
                while (c.moveToNext()) {
                    AttendanceRecord rec = new AttendanceRecord(
                            c.getLong(2), c.getLong(3), c.getLong(4), c.getString(5),
                            c.getInt(6), c.getDouble(7), c.getDouble(8), c.getString(9));
                    data.attendanceRows.add(new StatementData.AttendanceRow(c.getString(0), c.getString(1), rec));
                }
            }
        }

        return data;
    }

    public List<DailyChartPoint> getLast7DaysChart(Long filterTaskId, String anchorEndIso) {
        String endIso = (anchorEndIso == null || anchorEndIso.isEmpty()) ? DateUtils.todayIso() : anchorEndIso;
        String startIso = DateUtils.shiftDays(endIso, -6);

        Map<String, double[]> byDate = new HashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        List<String> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT work_date, "
                        + "COUNT(DISTINCT CASE WHEN status IN (1, 2) THEN worker_id END), "
                        + "COALESCE(SUM(CASE WHEN status = 2 THEN wage_snapshot WHEN status = 1 THEN wage_snapshot * 0.5 ELSE 0 END + extra_amount), 0) "
                        + "FROM attendance WHERE work_date >= ? AND work_date <= ?");
        args.add(startIso);
        args.add(endIso);
        if (filterTaskId != null && filterTaskId > 0) {
            sql.append(" AND task_id = ?");
            args.add(String.valueOf(filterTaskId));
        }
        sql.append(" GROUP BY work_date");

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                byDate.put(c.getString(0), new double[]{c.getDouble(2), c.getInt(1)});
            }
        }

        List<DailyChartPoint> points = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            String d = DateUtils.shiftDays(startIso, i);
            double[] vals = byDate.get(d);
            double exp = vals == null ? 0.0 : vals[0];
            int cnt = vals == null ? 0 : (int) vals[1];
            points.add(new DailyChartPoint(d, DateUtils.formatChartAxisLabel(d), exp, cnt));
        }
        return points;
    }

    // ==================== BACKUP RESTORE ====================

    public void restoreFromBackup(List<Task> tasks,
                                  List<Worker> workers,
                                  List<AttendanceRecord> attendanceList,
                                  List<PaymentRecord> paymentList) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("payments", null, null);
            db.delete("attendance", null, null);
            db.delete("workers", null, null);
            db.delete("tasks", null, null);

            for (Task t : tasks) {
                ContentValues cv = new ContentValues();
                cv.put("id", t.id);
                cv.put("name", t.name);
                cv.put("season_note", t.seasonNote);
                cv.put("is_archived", t.isArchived ? 1 : 0);
                cv.put("created_at", t.createdAt);
                db.insertOrThrow("tasks", null, cv);
            }
            for (Worker w : workers) {
                ContentValues cv = new ContentValues();
                cv.put("id", w.id);
                cv.put("task_id", w.taskId);
                cv.put("name", w.name);
                cv.put("daily_wage", w.dailyWage);
                cv.put("created_at", w.createdAt);
                db.insertOrThrow("workers", null, cv);
            }
            for (AttendanceRecord a : attendanceList) {
                ContentValues cv = new ContentValues();
                cv.put("id", a.id);
                cv.put("task_id", a.taskId);
                cv.put("worker_id", a.workerId);
                cv.put("work_date", a.workDate);
                cv.put("status", a.status);
                cv.put("wage_snapshot", a.wageSnapshot);
                cv.put("extra_amount", a.extraAmount);
                cv.put("extra_note", a.extraNote);
                db.insertOrThrow("attendance", null, cv);
            }
            for (PaymentRecord p : paymentList) {
                ContentValues cv = new ContentValues();
                cv.put("id", p.id);
                cv.put("task_id", p.taskId);
                cv.put("worker_id", p.workerId);
                cv.put("pay_date", p.payDate);
                cv.put("amount", p.amount);
                cv.put("note", p.note);
                cv.put("created_at", p.createdAt);
                db.insertOrThrow("payments", null, cv);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
