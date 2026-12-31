package com.khetledger.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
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
import com.khetledger.app.model.DailyChartPoint;
import com.khetledger.app.model.DashboardSummary;
import com.khetledger.app.model.StatementData;
import com.khetledger.app.model.Task;
import com.khetledger.app.model.TaskSummary;
import com.khetledger.app.util.DateUtils;
import com.khetledger.app.util.ExportImportUtils;
import com.khetledger.app.util.FormatUtils;
import com.khetledger.app.util.LocaleHelper;
import com.khetledger.app.util.ThemeHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Main entry point with bottom navigation: Dashboard, Tasks, and Export & Backup.
 */
public class MainActivity extends Activity {

    private static final int REQ_EXPORT_ALL_CSV = 1001;
    private static final int REQ_EXPORT_JSON = 1002;
    private static final int REQ_RESTORE_JSON = 1003;
    private static final int REQ_SAVE_STATEMENT_PDF = 1004;

    private static final String STATE_TAB = "state_tab";
    private static final String STATE_SHOW_COMPLETED = "state_show_completed";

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
    private TextView tvDashChartSelected;
    private MiniBarChartView dashMiniBarChart;
    private LinearLayout dashEmptyState, dashTasksContainer;

    // Tasks views
    private TextView tabActiveTasks, tabCompletedTasks;
    private TextView tvTasksEmptyTitle, tvTasksEmptyDesc;
    private LinearLayout tasksEmptyState, tasksListContainer;
    private boolean showCompletedTasks = false;

    // Filter state
    private final List<Task> filterTaskList = new ArrayList<>();
    private long selectedTaskFilterId = -1L;
    private int selectedDatePreset = 0;
    private String customFromIso = DateUtils.startOfMonthIso();
    private String customToIso = DateUtils.todayIso();
    private boolean suppressSpinnerEvents = false;
    private StatementData pendingStatementData;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        db = DatabaseHelper.getInstance(this);

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, TAB_DASHBOARD);
            showCompletedTasks = savedInstanceState.getBoolean(STATE_SHOW_COMPLETED, false);
        }

        bindViews();
        setupNavigation();
        setupDashboardFilters();
        setupTasksActions();
        setupBackupActions();

        findViewById(R.id.btnThemeSwitch).setOnClickListener(v -> ThemeHelper.showThemeDialog(this));
        findViewById(R.id.btnLanguageSwitch).setOnClickListener(v -> LocaleHelper.showLanguageDialog(this));

        switchTab(currentTab);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
        outState.putBoolean(STATE_SHOW_COMPLETED, showCompletedTasks);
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
        tvDashChartSelected = findViewById(R.id.tvDashChartSelected);
        dashMiniBarChart = findViewById(R.id.dashMiniBarChart);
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
                getString(R.string.preset_all_time),
                getString(R.string.preset_today),
                getString(R.string.preset_last_7),
                getString(R.string.preset_this_month),
                getString(R.string.preset_custom)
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
        findViewById(R.id.btnDashStatementPdf).setOnClickListener(v -> {
            String[] range = resolveDateRange();
            Long filterId = selectedTaskFilterId > 0 ? selectedTaskFilterId : null;
            openStatementDialog(filterId, range[0], range[1]);
        });
    }

    private void updateCustomDateLabels() {
        tvDashFromDate.setText(getString(R.string.from_date, DateUtils.formatShortDisplay(customFromIso)));
        tvDashToDate.setText(getString(R.string.to_date, DateUtils.formatShortDisplay(customToIso)));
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
        findViewById(R.id.btnBackupStatementPdf).setOnClickListener(v -> openStatementDialog(null, null, null));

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
                        .setTitle(R.string.restore_title)
                        .setMessage(R.string.restore_msg)
                        .setPositiveButton(R.string.choose_file, (d, w) -> {
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            intent.addCategory(Intent.CATEGORY_OPENABLE);
                            intent.setType("*/*");
                            startActivityForResult(intent, REQ_RESTORE_JSON);
                        })
                        .setNegativeButton(R.string.cancel, null)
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
                Toast.makeText(this, R.string.csv_saved, Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_EXPORT_JSON) {
                String json = ExportImportUtils.buildJsonBackup(db);
                ExportImportUtils.writeTextToUri(getContentResolver(), uri, json);
                Toast.makeText(this, R.string.backup_saved, Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_RESTORE_JSON) {
                String content = ExportImportUtils.readTextFromUri(getContentResolver(), uri);
                ExportImportUtils.restoreJsonBackup(db, content);
                Toast.makeText(this, R.string.backup_restored, Toast.LENGTH_LONG).show();
                refreshAll();
            } else if (requestCode == REQ_SAVE_STATEMENT_PDF && pendingStatementData != null) {
                StatementHelper.writeStatementToUri(this, uri, pendingStatementData);
                pendingStatementData = null;
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.op_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void openStatementDialog(Long initialTaskId, String startIso, String endIso) {
        StatementHelper.showStatementDialog(this, db, initialTaskId, startIso, endIso,
                (data, suggestedName) -> {
                    pendingStatementData = data;
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/pdf");
                    intent.putExtra(Intent.EXTRA_TITLE, suggestedName);
                    startActivityForResult(intent, REQ_SAVE_STATEMENT_PDF);
                });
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
        names.add(getString(R.string.all_tasks));
        int selectionIndex = 0;
        String completedSuffix = " (" + getString(R.string.completed_label) + ")";
        for (int i = 0; i < filterTaskList.size(); i++) {
            Task t = filterTaskList.get(i);
            names.add(t.isArchived ? t.name + completedSuffix : t.name);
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
        tvDashTotalDays.setText(FormatUtils.formatDays(dash.totalEffectiveDays) + " " + getString(R.string.days_unit));

        String anchorEndIso = (range[1] != null && !range[1].isEmpty()) ? range[1] : DateUtils.todayIso();
        List<DailyChartPoint> chartPoints = db.getLast7DaysChart(filterId, anchorEndIso);
        tvDashChartSelected.setText(R.string.chart_tap_hint);
        dashMiniBarChart.setData(chartPoints, point -> {
            if (point == null) return;
            String dateLabel = DateUtils.formatShortDisplay(point.isoDate);
            if (point.workersWorked == 0 && point.expense <= 0.005) {
                tvDashChartSelected.setText(getString(R.string.chart_no_activity, dateLabel));
            } else {
                tvDashChartSelected.setText(getString(
                        R.string.chart_day_detail_fmt,
                        dateLabel,
                        FormatUtils.formatRupees(point.expense),
                        point.workersWorked));
            }
        });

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
                title += " (" + getString(R.string.completed_label) + ")";
            }
            tvName.setText(title);
            tvSub.setText(getString(R.string.dash_task_sub,
                    ts.workersWorked, ts.totalWorkers, FormatUtils.formatDays(ts.totalEffectiveDays)));
            tvExpense.setText(FormatUtils.formatRupees(ts.totalExpense));
            tvDue.setText(getString(R.string.due_prefix, FormatUtils.formatRupees(ts.getBalanceDue())));

            card.setOnClickListener(v -> openTaskDetail(ts.task.id));
            dashTasksContainer.addView(card);
        }
    }

    private void renderTasksList() {
        List<Task> activeTasks = db.getTasksByArchived(false);
        List<Task> completedTasks = db.getTasksByArchived(true);

        tabActiveTasks.setText(getString(R.string.active_tab_fmt, activeTasks.size()));
        tabCompletedTasks.setText(getString(R.string.completed_tab_fmt, completedTasks.size()));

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
                tvTasksEmptyTitle.setText(R.string.no_completed_title);
                tvTasksEmptyDesc.setText(R.string.no_completed_desc);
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

            tvMeta.setText(getString(R.string.task_meta_fmt,
                    ts.totalWorkers, FormatUtils.formatDays(ts.totalEffectiveDays)));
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
        popup.getMenu().add(0, 1, 0, R.string.edit_task);
        popup.getMenu().add(0, 2, 1, task.isArchived ? R.string.move_to_active : R.string.mark_completed);
        popup.getMenu().add(0, 3, 2, R.string.delete_task);
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                showTaskDialog(task);
            } else if (id == 2) {
                db.setTaskArchived(task.id, !task.isArchived);
                Toast.makeText(this, task.isArchived ? R.string.moved_to_active : R.string.marked_completed, Toast.LENGTH_SHORT).show();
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
                .setTitle(existing == null ? R.string.new_field_task : R.string.edit_field_task)
                .setView(view)
                .setPositiveButton(existing == null ? R.string.create : R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String season = etSeason.getText().toString().trim();
            if (name.isEmpty()) {
                etName.setError(getString(R.string.err_enter_task_name));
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
                .setTitle(getString(R.string.delete_task_title, task.name))
                .setMessage(R.string.delete_task_msg)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    db.deleteTask(task.id);
                    refreshAll();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
