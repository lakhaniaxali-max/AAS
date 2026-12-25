package com.accurateaccounts.app.ui.tasks;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.accurateaccounts.app.R;
import com.accurateaccounts.app.api.ApiClient;
import com.accurateaccounts.app.models.CreateTaskRequest;
import com.accurateaccounts.app.models.Task;
import com.accurateaccounts.app.models.User;
import com.accurateaccounts.app.ui.main.MainActivity;
import com.accurateaccounts.app.utils.ResponsiveHelper;
import com.accurateaccounts.app.utils.SessionManager;
import com.accurateaccounts.app.utils.TaskPreferenceManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TasksFragment extends Fragment {

    private static final String TAB_PENDING = "Pending";
    private static final String TAB_IN_PROGRESS = "In Progress";
    private static final String TAB_COMPLETED = "Completed";

    private RecyclerView rvTasks;
    private TaskAdapter taskAdapter;
    private final List<Task> allTasks = new ArrayList<>();
    private final List<Task> taskList = new ArrayList<>();
    private SwipeRefreshLayout swipeRefresh;
    private ProgressBar progressBar;
    private TextView tvEmpty;
    private MaterialButton btnAssignTask;
    private SessionManager sessionManager;

    private LinearLayout tabPending, tabInProgress, tabCompleted;
    private TextView tvTabPending, tvTabInProgress, tvTabCompleted;
    private View dotTabPending, dotTabInProgress, dotTabCompleted;
    private String selectedTab = TAB_PENDING;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_tasks, container, false);

        rvTasks = view.findViewById(R.id.rvTasks);
        swipeRefresh = view.findViewById(R.id.swipeRefresh);
        progressBar = view.findViewById(R.id.progressBar);
        tvEmpty = view.findViewById(R.id.tvEmpty);
        btnAssignTask = view.findViewById(R.id.btnAssignTask);

        tabPending = view.findViewById(R.id.tabTaskPending);
        tabInProgress = view.findViewById(R.id.tabTaskInProgress);
        tabCompleted = view.findViewById(R.id.tabTaskCompleted);
        tvTabPending = view.findViewById(R.id.tvTabPending);
        tvTabInProgress = view.findViewById(R.id.tvTabInProgress);
        tvTabCompleted = view.findViewById(R.id.tvTabCompleted);
        dotTabPending = view.findViewById(R.id.dotTabPending);
        dotTabInProgress = view.findViewById(R.id.dotTabInProgress);
        dotTabCompleted = view.findViewById(R.id.dotTabCompleted);

        sessionManager = new SessionManager(requireContext());

        // Strict Role Check: Only Admin can assign tasks; Employees and Clients CANNOT assign tasks
        if ("admin".equalsIgnoreCase(sessionManager.getUserRole())) {
            btnAssignTask.setVisibility(View.VISIBLE);
            btnAssignTask.setOnClickListener(v -> showAssignTaskDialog());
        } else {
            btnAssignTask.setVisibility(View.GONE);
        }

        rvTasks.setLayoutManager(ResponsiveHelper.createResponsiveLayoutManager(getContext()));
        taskAdapter = new TaskAdapter(taskList, (task, newStatus, position) -> {
            task.setStatus(newStatus);
            applyTabFilter();
        });
        rvTasks.setAdapter(taskAdapter);

        if (tabPending != null) tabPending.setOnClickListener(v -> switchTab(TAB_PENDING));
        if (tabInProgress != null) tabInProgress.setOnClickListener(v -> switchTab(TAB_IN_PROGRESS));
        if (tabCompleted != null) tabCompleted.setOnClickListener(v -> switchTab(TAB_COMPLETED));
        updateTabStyles();

        if (swipeRefresh != null && rvTasks != null) {
            swipeRefresh.setOnChildScrollUpCallback((parent, child) -> rvTasks.canScrollVertically(-1));
        }

        swipeRefresh.setOnRefreshListener(this::fetchTasks);

        fetchTasks();

        return view;
    }

    private void switchTab(String newTab) {
        if (selectedTab.equals(newTab)) return;
        markDisplayedTasksSeen();
        selectedTab = newTab;
        updateTabStyles();
        applyTabFilter();
    }

    private void updateTabStyles() {
        if (getContext() == null) return;
        float density = getResources().getDisplayMetrics().density;
        styleSingleTab(tabPending, tvTabPending, TAB_PENDING.equals(selectedTab), density);
        styleSingleTab(tabInProgress, tvTabInProgress, TAB_IN_PROGRESS.equals(selectedTab), density);
        styleSingleTab(tabCompleted, tvTabCompleted, TAB_COMPLETED.equals(selectedTab), density);
    }

    private void styleSingleTab(LinearLayout container, TextView label, boolean isActive, float density) {
        if (container == null || label == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(10 * density);
        if (isActive) {
            bg.setColor(Color.parseColor("#2563EB"));
            label.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.parseColor("#F1F5F9"));
            bg.setStroke((int) density, Color.parseColor("#E2E8F0"));
            label.setTextColor(Color.parseColor("#475569"));
        }
        container.setBackground(bg);
    }

    private String normalizeStatus(@Nullable String rawStatus) {
        if (rawStatus == null) return TAB_PENDING;
        String s = rawStatus.trim();
        if ("Completed".equalsIgnoreCase(s)) return TAB_COMPLETED;
        if ("In Progress".equalsIgnoreCase(s) || "In-Progress".equalsIgnoreCase(s) || "In Process".equalsIgnoreCase(s)) {
            return TAB_IN_PROGRESS;
        }
        return TAB_PENDING;
    }

    private void applyTabFilter() {
        int pendingCount = 0, inProgressCount = 0, completedCount = 0;
        boolean pendingNew = false, inProgressNew = false, completedNew = false;

        taskList.clear();
        for (Task t : allTasks) {
            String norm = normalizeStatus(t.getStatus());
            if (TAB_COMPLETED.equals(norm)) {
                completedCount++;
                if (t.isNew()) completedNew = true;
            } else if (TAB_IN_PROGRESS.equals(norm)) {
                inProgressCount++;
                if (t.isNew()) inProgressNew = true;
            } else {
                pendingCount++;
                if (t.isNew()) pendingNew = true;
            }

            if (selectedTab.equals(norm)) {
                taskList.add(t);
            }
        }

        if (tvTabPending != null) tvTabPending.setText("Pending (" + pendingCount + ")");
        if (tvTabInProgress != null) tvTabInProgress.setText("In Progress (" + inProgressCount + ")");
        if (tvTabCompleted != null) tvTabCompleted.setText("Completed (" + completedCount + ")");

        if (dotTabPending != null) dotTabPending.setVisibility(pendingNew ? View.VISIBLE : View.GONE);
        if (dotTabInProgress != null) dotTabInProgress.setVisibility(inProgressNew ? View.VISIBLE : View.GONE);
        if (dotTabCompleted != null) dotTabCompleted.setVisibility(completedNew ? View.VISIBLE : View.GONE);

        updateTabStyles();
        if (taskAdapter != null) {
            taskAdapter.notifyDataSetChanged();
        }

        if (tvEmpty != null) {
            if (taskList.isEmpty()) {
                tvEmpty.setVisibility(View.VISIBLE);
                if (TAB_COMPLETED.equals(selectedTab)) {
                    tvEmpty.setText("No completed tasks.");
                } else if (TAB_IN_PROGRESS.equals(selectedTab)) {
                    tvEmpty.setText("No in-progress tasks.");
                } else {
                    tvEmpty.setText("No pending tasks.");
                }
            } else {
                tvEmpty.setVisibility(View.GONE);
            }
        }
    }

    private void showAssignTaskDialog() {
        if (getContext() == null) return;

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_assign_task, null);
        dialog.setContentView(dialogView);

        ResponsiveHelper.configureDialog(dialog, requireContext(), false);

        ImageButton btnBack = dialogView.findViewById(R.id.btnAssignTaskBack);
        TextInputLayout tilTaskName = dialogView.findViewById(R.id.tilTaskName);
        TextInputEditText etTaskName = dialogView.findViewById(R.id.etTaskName);
        Spinner spinnerAssignTo = dialogView.findViewById(R.id.spinnerAssignTo);
        RadioGroup rgPriority = dialogView.findViewById(R.id.rgTaskPriority);
        TextInputLayout tilDueDate = dialogView.findViewById(R.id.tilTaskDueDate);
        TextInputEditText etDueDate = dialogView.findViewById(R.id.etTaskDueDate);
        ProgressBar pbAssign = dialogView.findViewById(R.id.pbAssignTask);
        MaterialButton btnSubmit = dialogView.findViewById(R.id.btnSubmitAssignTask);

        btnBack.setOnClickListener(v -> dialog.dismiss());

        // Default due date = tomorrow
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, 2);
        String defaultDate = String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
        etDueDate.setText(defaultDate);

        etDueDate.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            new DatePickerDialog(requireContext(), (dp, year, month, dayOfMonth) -> {
                String picked = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                etDueDate.setText(picked);
                tilDueDate.setError(null);
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });

        etTaskName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { tilTaskName.setError(null); }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Populate Employee/Staff spinner from live database
        List<User> assignableUsers = new ArrayList<>();
        List<String> userLabels = new ArrayList<>();
        userLabels.add("Loading staff...");
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, userLabels);
        spinnerAssignTo.setAdapter(spinnerAdapter);

        ApiClient.getService().getAllUsers().enqueue(new Callback<List<User>>() {
            @Override
            public void onResponse(Call<List<User>> call, Response<List<User>> response) {
                if (!isAdded()) return;
                assignableUsers.clear();
                userLabels.clear();
                if (response.isSuccessful() && response.body() != null) {
                    for (User u : response.body()) {
                        if ("employee".equalsIgnoreCase(u.getRole()) || "admin".equalsIgnoreCase(u.getRole())) {
                            assignableUsers.add(u);
                            userLabels.add(u.getDisplayName() + " (@" + u.getUsername() + ")");
                        }
                    }
                }
                if (userLabels.isEmpty()) {
                    userLabels.add("No staff available");
                }
                spinnerAdapter.notifyDataSetChanged();
            }

            @Override
            public void onFailure(Call<List<User>> call, Throwable t) {
                if (!isAdded()) return;
                userLabels.clear();
                userLabels.add("Failed to load staff");
                spinnerAdapter.notifyDataSetChanged();
            }
        });

        btnSubmit.setOnClickListener(v -> {
            String taskName = etTaskName.getText() != null ? etTaskName.getText().toString().trim() : "";
            String dueDate = etDueDate.getText() != null ? etDueDate.getText().toString().trim() : "";

            boolean hasError = false;
            if (taskName.isEmpty()) {
                tilTaskName.setError("Task title is required");
                hasError = true;
            }
            if (dueDate.isEmpty()) {
                tilDueDate.setError("Due date is required");
                hasError = true;
            }
            if (hasError) return;

            Integer assignedToId = null;
            int selectedPos = spinnerAssignTo.getSelectedItemPosition();
            if (selectedPos >= 0 && selectedPos < assignableUsers.size()) {
                assignedToId = assignableUsers.get(selectedPos).getUserId();
            }

            String priority = "Medium";
            int checkedId = rgPriority.getCheckedRadioButtonId();
            if (checkedId == R.id.rbPriorityHigh) priority = "High";
            else if (checkedId == R.id.rbPriorityLow) priority = "Low";

            int assignedBy = sessionManager.getUserId() > 0 ? sessionManager.getUserId() : 1;

            pbAssign.setVisibility(View.VISIBLE);
            btnSubmit.setEnabled(false);

            CreateTaskRequest req = new CreateTaskRequest(taskName, assignedBy, assignedToId, dueDate, "Pending", priority);
            ApiClient.getService().createTask(req).enqueue(new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                    pbAssign.setVisibility(View.GONE);
                    btnSubmit.setEnabled(true);
                    if (response.isSuccessful()) {
                        Toast.makeText(getContext(), "Task assigned successfully!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        fetchTasks();
                    } else {
                        tilTaskName.setError("Failed to assign task. Please try again.");
                    }
                }

                @Override
                public void onFailure(Call<ResponseBody> call, Throwable t) {
                    pbAssign.setVisibility(View.GONE);
                    btnSubmit.setEnabled(true);
                    tilTaskName.setError("Network error. Please check your connection.");
                }
            });
        });

        dialog.show();
    }

    private void fetchTasks() {
        progressBar.setVisibility(View.VISIBLE);

        Call<List<Task>> call;
        if ("admin".equalsIgnoreCase(sessionManager.getUserRole())) {
            call = ApiClient.getService().getAllTasks();
        } else {
            call = ApiClient.getService().getUserTasks(sessionManager.getUserId());
        }

        call.enqueue(new Callback<List<Task>>() {
            @Override
            public void onResponse(Call<List<Task>> call, Response<List<Task>> response) {
                progressBar.setVisibility(View.GONE);
                swipeRefresh.setRefreshing(false);

                if (response.isSuccessful() && response.body() != null) {
                    allTasks.clear();
                    int userId = sessionManager.getUserId();
                    taskAdapter.setCurrentUserId(userId);
                    for (Task t : response.body()) {
                        boolean isNew = TaskPreferenceManager.isTaskNew(getContext(), userId, t.getTaskId());
                        t.setNew(isNew);
                        allTasks.add(t);
                    }
                    applyTabFilter();
                } else {
                    Toast.makeText(getContext(), "Failed to load tasks", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<List<Task>> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                swipeRefresh.setRefreshing(false);
                Toast.makeText(getContext(), "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onPause() {
        super.onPause();
        markDisplayedTasksSeen();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        markDisplayedTasksSeen();
    }

    private void markDisplayedTasksSeen() {
        if (getContext() == null || sessionManager == null || taskList.isEmpty()) return;
        int userId = sessionManager.getUserId();
        List<Integer> ids = new ArrayList<>();
        for (Task t : taskList) {
            ids.add(t.getTaskId());
            t.setNew(false);
        }
        TaskPreferenceManager.markAllTasksAsSeen(getContext(), userId, ids);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).checkUnreadTasks();
        }
    }
}
