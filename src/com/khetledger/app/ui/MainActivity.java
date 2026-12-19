package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.khetledger.app.R;
import com.khetledger.app.db.DatabaseHelper;
import com.khetledger.app.model.DashboardSummary;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.ExportImportUtils;
import com.khetledger.app.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Main entry point with bottom navigation: Dashboard, Tasks, and Export & Backup.
 */
public class MainActivity extends Activity {

    private static final int REQ_EXPORT_ALL_CSV = 1001;
    private static final int REQ_EXPORT_JSON = 1002;
    private static final int REQ_RESTORE_JSON = 1003;

    private static final int TAB_DASHBOARD = 0;
    private static final int TAB_TASKS = 1;
    private static final int TAB_BACKUP = 2;

    private DatabaseHelper db;
    private int currentTab = TAB_DASHBOARD;

    // Pages
    private View pageDashboard;
    private View pageTasks;
    private View pageBackup;

    // Bottom nav views
    private ImageView ivNavDashboard, ivNavTasks, ivNavBackup;
    private TextView tvNavDashboard, tvNavTasks, tvNavBackup;

    // Dashboard views
    private Spinner spDashTaskFilter;
    private Spinner spDashDateFilter;
    private LinearLayout dashCustomDateRow;
    private TextView tvDashFromDate, tvDashToDate;
    private TextView tvDashTotalExpense, tvDashPaid, tvDashBalanceDue;
    private TextView tvDashWorkersWorked, tvDashTotalDays;
    private LinearLayout dashEmptyState, dashTasksContainer;

    // Tasks views
    private TextView tabActiveTasks, tabCompletedTasks;
    private TextView tvTasksEmptyTitle, tvTasksEmptyDesc;
    private LinearLayout tasksEmptyState, tasksListContainer;
    private boolean showCompletedTasks = false;

    // Filter state
    private final List<Task> filterTaskList = new ArrayList<>();
    private long selectedTaskFilterId = -1L; // -1 = All Tasks
    private int selectedDatePreset = 0; // 0=All, 1=Today, 2=7d, 3=Month, 4=Custom
    private String customFromIso = DateUtils.startOfMonthIso();
    private String customToIso = DateUtils.todayIso();
    private boolean suppressSpinnerEvents = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        db = DatabaseHelper.getInstance(this);

        bindViews();
        setupNavigation();
        setupDashboardFilters();
        setupTasksActions();
        setupBackupActions();

        switchTab(TAB_DASHBOARD);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
    }

    private void bindViews() {
        pageDashboard = findViewById(R.id.pageDashboard);
        pageTasks = findViewById(R.id.pageTasks);
        pageBackup = findViewById(R.id.pageBackup);

        ivNavDashboard = findViewById(R.id.ivNavDashboard);
        ivNavTasks = findViewById(R.id.ivNavTasks);
        ivNavBackup = findViewById(R.id.ivNavBackup);
        tvNavDashboard = findViewById(R.id.tvNavDashboard);
        tvNavTasks = findViewById(R.id.tvNavTasks);
        tvNavBackup = findViewById(R.id.tvNavBackup);

        spDashTaskFilter = findViewById(R.id.spDashTaskFilter);
        spDashDateFilter = findViewById(R.id.spDashDateFilter);
        dashCustomDateRow = findViewById(R.id.dashCustomDateRow);
        tvDashFromDate = findViewById(R.id.tvDashFromDate);
        tvDashToDate = findViewById(R.id.tvDashToDate);
        tvDashTotalExpense = findViewById(R.id.tvDashTotalExpense);
        tvDashPaid = findViewById(R.id.tvDashPaid);
        tvDashBalanceDue = findViewById(R.id.tvDashBalanceDue);
        tvDashWorkersWorked = findViewById(R.id.tvDashWorkersWorked);
        tvDashTotalDays = findViewById(R.id.tvDashTotalDays);
        dashEmptyState = findViewById(R.id.dashEmptyState);
        dashTasksContainer = findViewById(R.id.dashTasksContainer);

        tabActiveTasks = findViewById(R.id.tabActiveTasks);
        tabCompletedTasks = findViewById(R.id.tabCompletedTasks);
        tvTasksEmptyTitle = findViewById(R.id.tvTasksEmptyTitle);
        tvTasksEmptyDesc = findViewById(R.id.tvTasksEmptyDesc);
        tasksEmptyState = findViewById(R.id.tasksEmptyState);
        tasksListContainer = findViewById(R.id.tasksListContainer);
    }

    private void setupNavigation() {
        findViewById(R.id.navDashboard).setOnClickListener(v -> switchTab(TAB_DASHBOARD));
        findViewById(R.id.navTasks).setOnClickListener(v -> switchTab(TAB_TASKS));
        findViewById(R.id.navBackup).setOnClickListener(v -> switchTab(TAB_BACKUP));
    }

    private void switchTab(int tab) {
        currentTab = tab;
        pageDashboard.setVisibility(tab == TAB_DASHBOARD ? View.VISIBLE : View.GONE);
        pageTasks.setVisibility(tab == TAB_TASKS ? View.VISIBLE : View.GONE);
        pageBackup.setVisibility(tab == TAB_BACKUP ? View.VISIBLE : View.GONE);

        int activeColor = getColor(R.color.emerald_primary);
        int inactiveColor = getColor(R.color.text_muted);

        ivNavDashboard.setColorFilter(tab == TAB_DASHBOARD ? activeColor : inactiveColor);
        tvNavDashboard.setTextColor(tab == TAB_DASHBOARD ? activeColor : inactiveColor);

        ivNavTasks.setColorFilter(tab == TAB_TASKS ? activeColor : inactiveColor);
        tvNavTasks.setTextColor(tab == TAB_TASKS ? activeColor : inactiveColor);

        ivNavBackup.setColorFilter(tab == TAB_BACKUP ? activeColor : inactiveColor);
        tvNavBackup.setTextColor(tab == TAB_BACKUP ? activeColor : inactiveColor);

        refreshAll();
    }

    private void setupDashboardFilters() {
        String[] datePresets = new String[]{
                "All Time", "Today", "Last 7 Days", "This Month", "Custom Range"
        };
        ArrayAdapter<String> dateAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, datePresets);
        dateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDashDateFilter.setAdapter(dateAdapter);

        spDashDateFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinnerEvents) return;
                selectedDatePreset = position;
                dashCustomDateRow.setVisibility(position == 4 ? View.VISIBLE : View.GONE);
                renderDashboard();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        spDashTaskFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinnerEvents) return;
                if (position == 0) {
                    selectedTaskFilterId = -1L;
                } else if (position - 1 < filterTaskList.size()) {
                    selectedTaskFilterId = filterTaskList.get(position - 1).id;
                }
                renderDashboard();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        tvDashFromDate.setOnClickListener(v -> UiHelper.showDatePicker(this, customFromIso, picked -> {
            customFromIso = picked;
            if (customFromIso.compareTo(customToIso) > 0) {
                customToIso = customFromIso;
            }
            updateCustomDateLabels();
            renderDashboard();
        }));

        tvDashToDate.setOnClickListener(v -> UiHelper.showDatePicker(this, customToIso, picked -> {
            customToIso = picked;
            if (customToIso.compareTo(customFromIso) < 0) {
                customFromIso = customToIso;
            }
            updateCustomDateLabels();
            renderDashboard();
        }));
        updateCustomDateLabels();

        findViewById(R.id.tvDashGoTasks).setOnClickListener(v -> showTaskDialog(null));
        findViewById(R.id.btnDashCreateFirstTask).setOnClickListener(v -> showTaskDialog(null));
    }

    private void updateCustomDateLabels() {
        tvDashFromDate.setText("From: " + DateUtils.formatShortDisplay(customFromIso));
        tvDashToDate.setText("To: " + DateUtils.formatShortDisplay(customToIso));
    }

    private void setupTasksActions() {
        tabActiveTasks.setOnClickListener(v -> {
            showCompletedTasks = false;
            renderTasksList();
        });
        tabCompletedTasks.setOnClickListener(v -> {
            showCompletedTasks = true;
            renderTasksList();
        });
        findViewById(R.id.fabNewTask).setOnClickListener(v -> showTaskDialog(null));
    }

    private void setupBackupActions() {
        findViewById(R.id.btnExportAllCsv).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE, "khetledger_summary_" + DateUtils.todayIso() + ".csv");
            startActivityForResult(intent, REQ_EXPORT_ALL_CSV);
        });

        findViewById(R.id.btnExportJson).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "khetledger_backup_" + DateUtils.todayIso() + ".json");
            startActivityForResult(intent, REQ_EXPORT_JSON);
        });

        findViewById(R.id.btnRestoreJson).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Restore Backup?")
                        .setMessage("Restoring a backup replaces all current tasks, workers, attendance, and payment records on this phone. Continue?")
                        .setPositiveButton("Choose File", (d, w) -> {
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            intent.addCategory(Intent.CATEGORY_OPENABLE);
                            intent.setType("*/*");
                            startActivityForResult(intent, REQ_RESTORE_JSON);
                        })
                        .setNegativeButton("Cancel", null)
                        .show());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        try {
            if (requestCode == REQ_EXPORT_ALL_CSV) {
                String csv = ExportImportUtils.buildAllTasksCsv(db);
                ExportImportUtils.writeTextToUri(getContentResolver(), uri, csv);
                Toast.makeText(this, "CSV report saved.", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_EXPORT_JSON) {
                String json = ExportImportUtils.buildJsonBackup(db);
                ExportImportUtils.writeTextToUri(getContentResolver(), uri, json);
                Toast.makeText(this, "Backup saved.", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_RESTORE_JSON) {
                String content = ExportImportUtils.readTextFromUri(getContentResolver(), uri);
                ExportImportUtils.restoreJsonBackup(db, content);
                Toast.makeText(this, "Backup restored successfully.", Toast.LENGTH_LONG).show();
                refreshAll();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Operation failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshAll() {
        refreshTaskFilterSpinner();
        if (currentTab == TAB_DASHBOARD) {
            renderDashboard();
        } else if (currentTab == TAB_TASKS) {
            renderTasksList();
        }
    }

    private void refreshTaskFilterSpinner() {
        filterTaskList.clear();
        filterTaskList.addAll(db.getAllTasks());

        List<String> names = new ArrayList<>();
        names.add("All Tasks");
        int selectionIndex = 0;
        for (int i = 0; i < filterTaskList.size(); i++) {
            Task t = filterTaskList.get(i);
            names.add(t.isArchived ? t.name + " (Completed)" : t.name);
            if (t.id == selectedTaskFilterId) {
                selectionIndex = i + 1;
            }
        }
        if (selectionIndex == 0) {
            selectedTaskFilterId = -1L;
        }

        suppressSpinnerEvents = true;
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spDashTaskFilter.setAdapter(adapter);
        spDashTaskFilter.setSelection(selectionIndex, false);
        suppressSpinnerEvents = false;
    }

    private String[] resolveDateRange() {
        String today = DateUtils.todayIso();
        switch (selectedDatePreset) {
            case 1:
                return new String[]{today, today};
            case 2:
                return new String[]{DateUtils.daysAgoIso(6), today};
            case 3:
                return new String[]{DateUtils.startOfMonthIso(), today};
            case 4:
                return new String[]{customFromIso, customToIso};
            default:
                return new String[]{null, null};
        }
    }

    private void renderDashboard() {
        String[] range = resolveDateRange();
        Long filterId = selectedTaskFilterId > 0 ? selectedTaskFilterId : null;
        DashboardSummary dash = db.getDashboardSummary(filterId, range[0], range[1]);

        tvDashTotalExpense.setText(FormatUtils.formatRupees(dash.totalExpense));
        tvDashPaid.setText(FormatUtils.formatRupees(dash.totalPaid));
        tvDashBalanceDue.setText(FormatUtils.formatRupees(dash.getBalanceDue()));
        tvDashWorkersWorked.setText(dash.workersWorked + " / " + dash.totalRegisteredWorkers);
        tvDashTotalDays.setText(FormatUtils.formatDays(dash.totalEffectiveDays) + " days");

        dashTasksContainer.removeAllViews();
        if (dash.taskSummaries.isEmpty()) {
            dashEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        dashEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (TaskSummary ts : dash.taskSummaries) {
            View card = inflater.inflate(R.layout.item_dashboard_task, dashTasksContainer, false);
            TextView tvName = card.findViewById(R.id.tvDashTaskName);
            TextView tvSub = card.findViewById(R.id.tvDashTaskSub);
            TextView tvExpense = card.findViewById(R.id.tvDashTaskExpense);
            TextView tvDue = card.findViewById(R.id.tvDashTaskDue);

            String title = ts.task.name;
            if (!ts.task.seasonNote.isEmpty()) {
                title += " · " + ts.task.seasonNote;
            }
            if (ts.task.isArchived) {
                title += " (Completed)";
            }
            tvName.setText(title);
            tvSub.setText(ts.workersWorked + "/" + ts.totalWorkers + " workers worked · "
                    + FormatUtils.formatDays(ts.totalEffectiveDays) + " days");
            tvExpense.setText(FormatUtils.formatRupees(ts.totalExpense));
            tvDue.setText("Due: " + FormatUtils.formatRupees(ts.getBalanceDue()));

            card.setOnClickListener(v -> openTaskDetail(ts.task.id));
            dashTasksContainer.addView(card);
        }
    }

    private void renderTasksList() {
        List<Task> activeTasks = db.getTasksByArchived(false);
        List<Task> completedTasks = db.getTasksByArchived(true);

        tabActiveTasks.setText("Active (" + activeTasks.size() + ")");
        tabCompletedTasks.setText("Completed (" + completedTasks.size() + ")");

        UiHelper.styleTogglePill(tabActiveTasks, !showCompletedTasks,
                getColor(R.color.emerald_soft), getColor(R.color.emerald_dark), getColor(R.color.emerald_primary),
                getColor(R.color.bg_card), getColor(R.color.text_secondary), getColor(R.color.border_subtle));
        UiHelper.styleTogglePill(tabCompletedTasks, showCompletedTasks,
                getColor(R.color.emerald_soft), getColor(R.color.emerald_dark), getColor(R.color.emerald_primary),
                getColor(R.color.bg_card), getColor(R.color.text_secondary), getColor(R.color.border_subtle));

        List<Task> visible = showCompletedTasks ? completedTasks : activeTasks;
        tasksListContainer.removeAllViews();

        if (visible.isEmpty()) {
            tasksEmptyState.setVisibility(View.VISIBLE);
            if (showCompletedTasks) {
                tvTasksEmptyTitle.setText("No Completed Tasks");
                tvTasksEmptyDesc.setText("Finished tasks marked as Completed will appear here while keeping all totals in the Dashboard.");
            } else {
                tvTasksEmptyTitle.setText(R.string.no_tasks_title);
                tvTasksEmptyDesc.setText(R.string.no_tasks_desc);
            }
            return;
        }
        tasksEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final Task t : visible) {
            TaskSummary ts = db.getTaskSummary(t, null, null);
            View card = inflater.inflate(R.layout.item_task_card, tasksListContainer, false);

            TextView tvName = card.findViewById(R.id.tvTaskName);
            TextView tvCompletedBadge = card.findViewById(R.id.tvTaskCompletedBadge);
            TextView tvSeason = card.findViewById(R.id.tvTaskSeason);
            TextView tvMeta = card.findViewById(R.id.tvTaskMeta);
            TextView tvExp = card.findViewById(R.id.tvTaskExpense);
            TextView tvPaid = card.findViewById(R.id.tvTaskPaid);
            TextView tvDue = card.findViewById(R.id.tvTaskDue);
            View btnMenu = card.findViewById(R.id.btnTaskMenu);

            tvName.setText(t.name);
            tvCompletedBadge.setVisibility(t.isArchived ? View.VISIBLE : View.GONE);
            if (t.seasonNote.isEmpty()) {
                tvSeason.setVisibility(View.GONE);
            } else {
                tvSeason.setVisibility(View.VISIBLE);
                tvSeason.setText(t.seasonNote);
            }

            tvMeta.setText(ts.totalWorkers + " workers · "
                    + FormatUtils.formatDays(ts.totalEffectiveDays) + " total work-days");
            tvExp.setText(FormatUtils.formatRupees(ts.totalExpense));
            tvPaid.setText(FormatUtils.formatRupees(ts.totalPaid));
            tvDue.setText(FormatUtils.formatRupees(ts.getBalanceDue()));

            card.setOnClickListener(v -> openTaskDetail(t.id));
            btnMenu.setOnClickListener(v -> showTaskMenu(v, t));

            tasksListContainer.addView(card);
        }
    }

    private void showTaskMenu(View anchor, final Task task) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Edit Task");
        popup.getMenu().add(0, 2, 1, task.isArchived ? "Move to Active" : "Mark Completed");
        popup.getMenu().add(0, 3, 2, "Delete Task");
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                showTaskDialog(task);
            } else if (id == 2) {
                db.setTaskArchived(task.id, !task.isArchived);
                Toast.makeText(this, task.isArchived ? "Moved back to Active tasks." : "Marked as Completed.", Toast.LENGTH_SHORT).show();
                refreshAll();
            } else if (id == 3) {
                confirmDeleteTask(task);
            }
            return true;
        });
        popup.show();
    }

    private void openTaskDetail(long taskId) {
        Intent i = new Intent(this, TaskDetailActivity.class);
        i.putExtra(TaskDetailActivity.EXTRA_TASK_ID, taskId);
        startActivity(i);
    }

    private void showTaskDialog(final Task existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_task, null);
        EditText etName = view.findViewById(R.id.etTaskName);
        EditText etSeason = view.findViewById(R.id.etTaskSeason);

        if (existing != null) {
            etName.setText(existing.name);
            etSeason.setText(existing.seasonNote);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "New Field Task" : "Edit Field Task")
                .setView(view)
                .setPositiveButton(existing == null ? "Create" : "Save", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String season = etSeason.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError("Enter a task name");
                return;
            }
            if (existing == null) {
                long newId = db.insertTask(name, season);
                dialog.dismiss();
                openTaskDetail(newId);
            } else {
                db.updateTask(existing.id, name, season);
                dialog.dismiss();
                refreshAll();
            }
        }));
        dialog.show();
    }

    private void confirmDeleteTask(final Task task) {
        new AlertDialog.Builder(this)
                .setTitle("Delete \"" + task.name + "\"?")
                .setMessage("This will permanently remove this task and all its workers, attendance records, and payment history.")
                .setPositiveButton("Delete", (d, w) -> {
                    db.deleteTask(task.id);
                    refreshAll();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
