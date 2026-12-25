package com.accurateaccounts.app.ui.admin;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.accurateaccounts.app.R;
import com.accurateaccounts.app.api.ApiClient;
import com.accurateaccounts.app.models.RegisterRequest;
import com.accurateaccounts.app.models.UpdateClientRequest;
import com.accurateaccounts.app.models.UpdateUserRequest;
import com.accurateaccounts.app.models.User;
import com.accurateaccounts.app.utils.ResponsiveHelper;
import com.accurateaccounts.app.utils.SessionManager;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ManageUsersFragment extends Fragment {

    private static final Pattern PHONE_10_DIGITS = Pattern.compile("^[0-9]{10}$");
    private static final Pattern STRONG_PASSWORD =
            Pattern.compile("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s]).{8,}$");

    // Tab buttons & containers
    private MaterialButton btnTabDirectory, btnTabCreate;
    private View layoutDirectoryContainer, layoutCreateContainer;
    private SwipeRefreshLayout swipeRefresh;

    // Form fields
    private TextInputEditText etNewUsername, etNewPassword, etNewFirstName, etNewLastName, etNewEmail, etNewPhone;
    private TextInputLayout tilNewUsername, tilNewPassword, tilNewFirstName, tilNewLastName, tilNewEmail, tilNewPhone;
    private RadioGroup rgRoleSelection;
    private RadioButton rbRoleAdmin, rbRoleEmployee, rbRoleClient;
    private MaterialButton btnSubmitCreateUser, btnRefreshUsers;
    private ProgressBar pbCreateUser, pbLoadingUsers;
    private TextView tvDirectoryTitle, tvNoUsersFound;

    // Directory list & Pagination
    private static final int PAGE_SIZE = 10;
    private int currentPage = 1;
    private View layoutPaginationControls;
    private LinearLayout layoutPageNumbers;
    private TextView tvPaginationInfo;
    private RecyclerView rvUsersList;
    private UserAdapter userAdapter;
    private SessionManager sessionManager;
    private final List<User> allUsers = new ArrayList<>();
    private final List<User> pagedUsers = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_manage_users, container, false);

        // Tabs
        btnTabDirectory = view.findViewById(R.id.btnTabDirectory);
        btnTabCreate = view.findViewById(R.id.btnTabCreate);
        layoutDirectoryContainer = view.findViewById(R.id.layoutDirectoryContainer);
        layoutCreateContainer = view.findViewById(R.id.layoutCreateContainer);
        swipeRefresh = view.findViewById(R.id.swipeRefreshManageUsers);

        // Form
        etNewUsername = view.findViewById(R.id.etNewUsername);
        etNewPassword = view.findViewById(R.id.etNewPassword);
        etNewFirstName = view.findViewById(R.id.etNewFirstName);
        etNewLastName = view.findViewById(R.id.etNewLastName);
        etNewEmail = view.findViewById(R.id.etNewEmail);
        etNewPhone = view.findViewById(R.id.etNewPhone);

        tilNewUsername = view.findViewById(R.id.tilNewUsername);
        tilNewPassword = view.findViewById(R.id.tilNewPassword);
        tilNewFirstName = view.findViewById(R.id.tilNewFirstName);
        tilNewLastName = view.findViewById(R.id.tilNewLastName);
        tilNewEmail = view.findViewById(R.id.tilNewEmail);
        tilNewPhone = view.findViewById(R.id.tilNewPhone);

        if (tilNewPassword != null) {
            tilNewPassword.setHelperText("Min 8 chars with uppercase, lowercase, number & symbol");
        }
        if (tilNewEmail != null) {
            tilNewEmail.setHint("Email Address *");
        }
        if (tilNewPhone != null) {
            tilNewPhone.setHint("Phone Number (10 digits) *");
        }

        rgRoleSelection = view.findViewById(R.id.rgRoleSelection);
        rbRoleAdmin = view.findViewById(R.id.rbRoleAdmin);
        rbRoleEmployee = view.findViewById(R.id.rbRoleEmployee);
        rbRoleClient = view.findViewById(R.id.rbRoleClient);

        btnSubmitCreateUser = view.findViewById(R.id.btnSubmitCreateUser);
        btnRefreshUsers = view.findViewById(R.id.btnRefreshUsers);
        pbCreateUser = view.findViewById(R.id.pbCreateUser);
        pbLoadingUsers = view.findViewById(R.id.pbLoadingUsers);

        tvDirectoryTitle = view.findViewById(R.id.tvDirectoryTitle);
        tvNoUsersFound = view.findViewById(R.id.tvNoUsersFound);
        rvUsersList = view.findViewById(R.id.rvUsersList);

        // Pagination Views
        layoutPaginationControls = view.findViewById(R.id.layoutPaginationControls);
        layoutPageNumbers = view.findViewById(R.id.layoutPageNumbers);
        tvPaginationInfo = view.findViewById(R.id.tvPaginationInfo);

        // RecyclerView setup with pagedUsers
        sessionManager = new SessionManager(requireContext());
        rvUsersList.setLayoutManager(ResponsiveHelper.createResponsiveLayoutManager(getContext()));
        rvUsersList.setHasFixedSize(true);
        userAdapter = new UserAdapter(pagedUsers, this::showUserActionsPopup);
        rvUsersList.setAdapter(userAdapter);

        // Tab click listeners
        btnTabDirectory.setOnClickListener(v -> showDirectoryTab());
        btnTabCreate.setOnClickListener(v -> showCreateTab());

        // Role change listener
        rgRoleSelection.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbRoleClient) {
                tilNewFirstName.setHint("Company Name *");
                tilNewLastName.setHint("Contact Person");
            } else {
                tilNewFirstName.setHint("First Name *");
                tilNewLastName.setHint("Last Name");
            }
        });

        btnSubmitCreateUser.setOnClickListener(v -> performCreateUser());
        btnRefreshUsers.setOnClickListener(v -> loadUsers());
        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(this::loadUsers);
        }

        // Show Directory Tab initially & load live database users
        showDirectoryTab();

        return view;
    }

    private void showDirectoryTab() {
        layoutDirectoryContainer.setVisibility(View.VISIBLE);
        layoutCreateContainer.setVisibility(View.GONE);

        btnTabDirectory.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2563EB")));
        btnTabDirectory.setTextColor(Color.WHITE);
        btnTabDirectory.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2563EB")));

        btnTabCreate.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
        btnTabCreate.setTextColor(Color.parseColor("#2563EB"));
        btnTabCreate.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2563EB")));

        loadUsers();
    }

    private void showCreateTab() {
        layoutDirectoryContainer.setVisibility(View.GONE);
        layoutCreateContainer.setVisibility(View.VISIBLE);

        btnTabCreate.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2563EB")));
        btnTabCreate.setTextColor(Color.WHITE);
        btnTabCreate.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2563EB")));

        btnTabDirectory.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
        btnTabDirectory.setTextColor(Color.parseColor("#2563EB"));
        btnTabDirectory.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2563EB")));
    }

    /**
     * Validates username, primary name, email, 10-digit phone, and password strength across Create & Edit forms.
     */
    private boolean validateAccountFields(
            TextInputLayout tilUsername, String username,
            TextInputLayout tilPassword, String password, boolean passwordRequired,
            TextInputLayout tilPrimaryName, String primaryName, String primaryLabel,
            TextInputLayout tilEmail, String email,
            TextInputLayout tilPhone, String phone) {

        boolean valid = true;

        if (tilUsername != null) tilUsername.setError(null);
        if (tilPassword != null) tilPassword.setError(null);
        if (tilPrimaryName != null) tilPrimaryName.setError(null);
        if (tilEmail != null) tilEmail.setError(null);
        if (tilPhone != null) tilPhone.setError(null);

        if (username.isEmpty()) {
            if (tilUsername != null) tilUsername.setError("Username is required");
            valid = false;
        } else if (username.length() < 3) {
            if (tilUsername != null) tilUsername.setError("Username must be at least 3 characters");
            valid = false;
        }

        if (passwordRequired || !password.isEmpty()) {
            if (password.isEmpty()) {
                if (tilPassword != null) tilPassword.setError("Password is required");
                valid = false;
            } else if (!STRONG_PASSWORD.matcher(password).matches()) {
                if (tilPassword != null) {
                    tilPassword.setError("Use 8+ chars with uppercase, lowercase, digit & special symbol (e.g. Pass@123)");
                }
                valid = false;
            }
        }

        if (primaryName.isEmpty()) {
            if (tilPrimaryName != null) tilPrimaryName.setError(primaryLabel + " is required");
            valid = false;
        }

        if (email.isEmpty()) {
            if (tilEmail != null) tilEmail.setError("Email address is required");
            valid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            if (tilEmail != null) tilEmail.setError("Enter a valid email with '@' and domain (e.g. name@domain.com)");
            valid = false;
        }

        if (phone.isEmpty()) {
            if (tilPhone != null) tilPhone.setError("Phone number is required");
            valid = false;
        } else if (!PHONE_10_DIGITS.matcher(phone).matches()) {
            if (tilPhone != null) tilPhone.setError("Phone number must be exactly 10 digits");
            valid = false;
        }

        return valid;
    }

    private void performCreateUser() {
        String username = etNewUsername.getText() != null ? etNewUsername.getText().toString().trim() : "";
        String password = etNewPassword.getText() != null ? etNewPassword.getText().toString().trim() : "";
        String firstName = etNewFirstName.getText() != null ? etNewFirstName.getText().toString().trim() : "";
        String lastName = etNewLastName.getText() != null ? etNewLastName.getText().toString().trim() : "";
        String email = etNewEmail.getText() != null ? etNewEmail.getText().toString().trim() : "";
        String phone = etNewPhone.getText() != null ? etNewPhone.getText().toString().trim() : "";

        String role = "employee";
        if (rbRoleAdmin.isChecked()) {
            role = "admin";
        } else if (rbRoleClient.isChecked()) {
            role = "client";
        }

        String primaryLabel = "client".equals(role) ? "Company Name" : "First Name";
        if (!validateAccountFields(
                tilNewUsername, username,
                tilNewPassword, password, true,
                tilNewFirstName, firstName, primaryLabel,
                tilNewEmail, email,
                tilNewPhone, phone)) {
            Toast.makeText(getContext(), "Please fix the highlighted validation errors", Toast.LENGTH_SHORT).show();
            return;
        }

        final String finalRole = role;
        final String finalUsername = username;

        pbCreateUser.setVisibility(View.VISIBLE);
        btnSubmitCreateUser.setEnabled(false);

        RegisterRequest request;
        if ("client".equals(finalRole)) {
            request = new RegisterRequest(finalUsername, password, finalRole, firstName,
                    lastName.isEmpty() ? firstName : lastName, email, phone, "", "");
        } else {
            request = new RegisterRequest(finalUsername, password, finalRole, firstName, lastName, email, phone);
        }

        ApiClient.getService().registerUser(request).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!isAdded()) return;
                pbCreateUser.setVisibility(View.GONE);
                btnSubmitCreateUser.setEnabled(true);

                if (response.isSuccessful()) {
                    Toast.makeText(getContext(),
                            "User @" + finalUsername + " (" + finalRole + ") created successfully!", Toast.LENGTH_LONG)
                            .show();
                    etNewUsername.setText("");
                    etNewPassword.setText("");
                    etNewFirstName.setText("");
                    etNewLastName.setText("");
                    etNewEmail.setText("");
                    etNewPhone.setText("");

                    showDirectoryTab();
                } else {
                    String errorMsg = parseErrorMessage(response, "Creation failed.");
                    Toast.makeText(getContext(), errorMsg, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                if (!isAdded()) return;
                pbCreateUser.setVisibility(View.GONE);
                btnSubmitCreateUser.setEnabled(true);
                Toast.makeText(getContext(), "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadUsers() {
        pbLoadingUsers.setVisibility(View.VISIBLE);
        tvNoUsersFound.setVisibility(View.GONE);

        ApiClient.getService().getAllUsers().enqueue(new Callback<List<User>>() {
            @Override
            public void onResponse(Call<List<User>> call, Response<List<User>> response) {
                if (!isAdded()) return;
                pbLoadingUsers.setVisibility(View.GONE);
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);

                if (response.isSuccessful() && response.body() != null) {
                    allUsers.clear();
                    allUsers.addAll(response.body());
                }
                fetchClients();
            }

            @Override
            public void onFailure(Call<List<User>> call, Throwable t) {
                if (!isAdded()) return;
                fetchClients();
            }
        });
    }

    private void fetchClients() {
        ApiClient.getService().getAllClients().enqueue(new Callback<List<User>>() {
            @Override
            public void onResponse(Call<List<User>> call, Response<List<User>> response) {
                if (!isAdded()) return;
                pbLoadingUsers.setVisibility(View.GONE);
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);

                if (response.isSuccessful() && response.body() != null) {
                    for (User clientUser : response.body()) {
                        boolean exists = false;
                        for (User u : allUsers) {
                            if (u.getAuthId() == clientUser.getAuthId() && u.getAuthId() != 0) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            allUsers.add(clientUser);
                        }
                    }
                }
                updatePagination();
                btnTabDirectory.setText("👥 Directory (" + allUsers.size() + ")");
                tvDirectoryTitle.setText("Registered Users (" + allUsers.size() + ")");
                tvNoUsersFound.setVisibility(allUsers.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(Call<List<User>> call, Throwable t) {
                if (!isAdded()) return;
                pbLoadingUsers.setVisibility(View.GONE);
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);

                updatePagination();
                btnTabDirectory.setText("👥 Directory (" + allUsers.size() + ")");
                tvDirectoryTitle.setText("Registered Users (" + allUsers.size() + ")");
                tvNoUsersFound.setVisibility(allUsers.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void updatePagination() {
        int totalUsers = allUsers.size();
        int totalPages = (int) Math.ceil((double) totalUsers / PAGE_SIZE);
        if (totalPages < 1) totalPages = 1;
        if (currentPage > totalPages) currentPage = totalPages;
        if (currentPage < 1) currentPage = 1;

        int fromIndex = (currentPage - 1) * PAGE_SIZE;
        int toIndex = Math.min(fromIndex + PAGE_SIZE, totalUsers);

        pagedUsers.clear();
        if (fromIndex < totalUsers) {
            pagedUsers.addAll(allUsers.subList(fromIndex, toIndex));
        }
        userAdapter.notifyDataSetChanged();

        if (totalUsers > 0) {
            tvPaginationInfo.setText("Showing " + (fromIndex + 1) + "–" + toIndex + " of " + totalUsers + " registered users");
            layoutPaginationControls.setVisibility(View.VISIBLE);

            if (layoutPageNumbers != null) {
                layoutPageNumbers.removeAllViews();
                for (int p = 1; p <= totalPages; p++) {
                    final int pageNum = p;
                    TextView btnPage = new TextView(getContext());
                    btnPage.setText(String.valueOf(p));
                    btnPage.setTextSize(13f);
                    btnPage.setTypeface(null, android.graphics.Typeface.BOLD);
                    btnPage.setGravity(android.view.Gravity.CENTER);

                    int sizePx = (int) (32 * getResources().getDisplayMetrics().density);
                    int marginPx = (int) (3 * getResources().getDisplayMetrics().density);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sizePx, sizePx);
                    lp.setMargins(marginPx, 0, marginPx, 0);
                    btnPage.setLayoutParams(lp);

                    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                    bg.setCornerRadius(8 * getResources().getDisplayMetrics().density);

                    if (p == currentPage) {
                        bg.setColor(Color.parseColor("#2563EB"));
                        btnPage.setTextColor(Color.WHITE);
                    } else {
                        bg.setColor(Color.parseColor("#F1F5F9"));
                        bg.setStroke((int) (1 * getResources().getDisplayMetrics().density), Color.parseColor("#CBD5E1"));
                        btnPage.setTextColor(Color.parseColor("#1E293B"));
                    }
                    btnPage.setBackground(bg);

                    btnPage.setOnClickListener(v -> {
                        if (currentPage != pageNum) {
                            currentPage = pageNum;
                            updatePagination();
                            rvUsersList.scrollToPosition(0);
                        }
                    });

                    layoutPageNumbers.addView(btnPage);
                }
            }
        } else {
            layoutPaginationControls.setVisibility(View.GONE);
        }
    }

    private void showUserActionsPopup(User user) {
        if (getContext() == null || user == null) return;

        BottomSheetDialog bottomSheet = new BottomSheetDialog(
                requireContext(),
                com.google.android.material.R.style.Theme_Design_BottomSheetDialog
        );
        View sheetView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_user_actions, null);
        bottomSheet.setContentView(sheetView);
        ResponsiveHelper.configureBottomSheet(bottomSheet, requireContext());

        TextView tvInitial = sheetView.findViewById(R.id.tvActionUserInitial);
        TextView tvName = sheetView.findViewById(R.id.tvActionUserName);
        TextView tvMeta = sheetView.findViewById(R.id.tvActionUserMeta);
        ImageButton btnClose = sheetView.findViewById(R.id.btnActionClose);
        View cardEdit = sheetView.findViewById(R.id.cardActionEditUser);
        View cardDelete = sheetView.findViewById(R.id.cardActionDeleteUser);

        String displayName = user.getDisplayName();
        tvName.setText(displayName);
        if (displayName != null && !displayName.trim().isEmpty()) {
            tvInitial.setText(displayName.trim().substring(0, 1).toUpperCase());
        } else {
            tvInitial.setText("U");
        }

        String role = user.getRole() != null ? user.getRole().toLowerCase() : "user";
        String roleLabel = "admin".equals(role) ? "Admin" : ("employee".equals(role) ? "Staff" : "Client");
        String username = user.getUsername() != null ? user.getUsername() : "user";
        tvMeta.setText("@" + username + " • " + roleLabel);

        btnClose.setOnClickListener(v -> bottomSheet.dismiss());
        cardEdit.setOnClickListener(v -> {
            bottomSheet.dismiss();
            showEditUserDialog(user);
        });
        cardDelete.setOnClickListener(v -> {
            bottomSheet.dismiss();
            showConfirmDeleteUserDialog(user);
        });

        bottomSheet.show();
    }

    private void showEditUserDialog(User user) {
        if (getContext() == null || user == null) return;

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_user, null);
        dialog.setContentView(dialogView);
        ResponsiveHelper.configureDialog(dialog, requireContext(), false);

        ImageButton btnBack = dialogView.findViewById(R.id.btnEditUserBack);
        TextView tvSubtitle = dialogView.findViewById(R.id.tvEditUserSubtitle);
        View layoutRoleSection = dialogView.findViewById(R.id.layoutEditRoleSection);
        RadioButton rbAdmin = dialogView.findViewById(R.id.rbEditRoleAdmin);
        RadioButton rbEmployee = dialogView.findViewById(R.id.rbEditRoleEmployee);

        TextInputLayout tilUsername = dialogView.findViewById(R.id.tilEditUsername);
        TextInputLayout tilFirstName = dialogView.findViewById(R.id.tilEditFirstName);
        TextInputLayout tilLastName = dialogView.findViewById(R.id.tilEditLastName);
        TextInputLayout tilEmail = dialogView.findViewById(R.id.tilEditEmail);
        TextInputLayout tilPhone = dialogView.findViewById(R.id.tilEditPhone);

        TextInputEditText etUsername = dialogView.findViewById(R.id.etEditUsername);
        TextInputEditText etFirstName = dialogView.findViewById(R.id.etEditFirstName);
        TextInputEditText etLastName = dialogView.findViewById(R.id.etEditLastName);
        TextInputEditText etEmail = dialogView.findViewById(R.id.etEditEmail);
        TextInputEditText etPhone = dialogView.findViewById(R.id.etEditPhone);
        TextInputEditText etGstin = dialogView.findViewById(R.id.etEditGstin);
        TextInputEditText etPan = dialogView.findViewById(R.id.etEditPanNumber);
        TextInputEditText etPassword = dialogView.findViewById(R.id.etEditPassword);
        TextInputLayout tilPassword = dialogView.findViewById(R.id.tilEditPassword);

        View layoutClientFields = dialogView.findViewById(R.id.layoutEditClientFields);
        ProgressBar pbSaving = dialogView.findViewById(R.id.pbEditUser);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelEditUser);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSubmitEditUser);

        boolean isClient = "client".equalsIgnoreCase(user.getRole()) || user.getClientId() > 0;
        String currentUsername = user.getUsername() != null ? user.getUsername() : "";
        tvSubtitle.setText("@" + currentUsername + " • " + (isClient ? "Client" : ("admin".equalsIgnoreCase(user.getRole()) ? "Admin" : "Staff")));

        etUsername.setText(currentUsername);
        etEmail.setText(user.getEmail() != null ? user.getEmail() : "");
        etPhone.setText(user.getPhone() != null ? user.getPhone() : "");

        if (isClient) {
            layoutRoleSection.setVisibility(View.GONE);
            layoutClientFields.setVisibility(View.VISIBLE);
            tilFirstName.setHint("Company Name *");
            tilLastName.setHint("Contact Person");
            etFirstName.setText(user.getCompanyName() != null ? user.getCompanyName() : "");
            etLastName.setText(user.getContactPerson() != null ? user.getContactPerson() : "");
            etGstin.setText(user.getGstin() != null ? user.getGstin() : "");
            etPan.setText(user.getPanNumber() != null ? user.getPanNumber() : "");
        } else {
            layoutRoleSection.setVisibility(View.VISIBLE);
            layoutClientFields.setVisibility(View.GONE);
            tilFirstName.setHint("First Name *");
            tilLastName.setHint("Last Name");
            etFirstName.setText(user.getFirstName() != null ? user.getFirstName() : "");
            etLastName.setText(user.getLastName() != null ? user.getLastName() : "");
            if ("admin".equalsIgnoreCase(user.getRole())) {
                rbAdmin.setChecked(true);
            } else {
                rbEmployee.setChecked(true);
            }
        }

        btnBack.setOnClickListener(v -> dialog.dismiss());
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String newUsername = etUsername.getText() != null ? etUsername.getText().toString().trim() : "";
            String primaryName = etFirstName.getText() != null ? etFirstName.getText().toString().trim() : "";
            String secondaryName = etLastName.getText() != null ? etLastName.getText().toString().trim() : "";
            String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
            String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
            String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

            if (!validateAccountFields(
                    tilUsername, newUsername,
                    tilPassword, password, false,
                    tilFirstName, primaryName, isClient ? "Company Name" : "First Name",
                    tilEmail, email,
                    tilPhone, phone)) {
                Toast.makeText(getContext(), "Please fix the highlighted validation errors", Toast.LENGTH_SHORT).show();
                return;
            }

            pbSaving.setVisibility(View.VISIBLE);
            btnSave.setEnabled(false);
            btnCancel.setEnabled(false);

            Callback<ResponseBody> updateCallback = new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                    if (!isAdded()) return;
                    pbSaving.setVisibility(View.GONE);
                    btnSave.setEnabled(true);
                    btnCancel.setEnabled(true);

                    if (response.isSuccessful()) {
                        if (sessionManager != null && user.getAuthId() == sessionManager.getAuthId()) {
                            sessionManager.updateProfileDetails(
                                    email,
                                    phone,
                                    isClient ? primaryName : null,
                                    isClient ? secondaryName : null,
                                    isClient && etGstin.getText() != null ? etGstin.getText().toString().trim() : null,
                                    isClient && etPan.getText() != null ? etPan.getText().toString().trim() : null
                            );
                        }
                        Toast.makeText(getContext(), "✅ Details updated for @" + newUsername, Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        loadUsers();
                    } else {
                        String msg = parseErrorMessage(response, "Failed to update details.");
                        Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                    }
                }

                @Override
                public void onFailure(Call<ResponseBody> call, Throwable t) {
                    if (!isAdded()) return;
                    pbSaving.setVisibility(View.GONE);
                    btnSave.setEnabled(true);
                    btnCancel.setEnabled(true);
                    Toast.makeText(getContext(), "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            };

            if (isClient) {
                String gstin = etGstin.getText() != null ? etGstin.getText().toString().trim() : "";
                String pan = etPan.getText() != null ? etPan.getText().toString().trim() : "";
                List<UpdateClientRequest.ClientContactItem> contacts = Collections.singletonList(
                        new UpdateClientRequest.ClientContactItem(secondaryName, phone, email)
                );
                UpdateClientRequest req = new UpdateClientRequest(
                        user.getAuthId(),
                        user.getClientId(),
                        newUsername,
                        password.isEmpty() ? null : password,
                        primaryName,
                        secondaryName,
                        email,
                        gstin,
                        pan,
                        user.getProfilePic(),
                        contacts
                );
                ApiClient.getService().updateClient(req).enqueue(updateCallback);
            } else {
                String selectedRole = rbAdmin.isChecked() ? "admin" : "employee";
                UpdateUserRequest req = new UpdateUserRequest(
                        user.getAuthId(),
                        user.getUserId(),
                        newUsername,
                        password.isEmpty() ? null : password,
                        primaryName,
                        secondaryName,
                        email,
                        phone,
                        selectedRole,
                        user.getProfilePic()
                );
                ApiClient.getService().updateUser(req).enqueue(updateCallback);
            }
        });

        dialog.show();
    }

    private void showConfirmDeleteUserDialog(User user) {
        if (getContext() == null || user == null) return;

        if (sessionManager != null && user.getAuthId() == sessionManager.getAuthId()) {
            Toast.makeText(getContext(), "You cannot delete your currently logged-in account.", Toast.LENGTH_LONG).show();
            return;
        }

        BottomSheetDialog bottomSheet = new BottomSheetDialog(
                requireContext(),
                com.google.android.material.R.style.Theme_Design_BottomSheetDialog
        );
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_confirm_delete_user, null);
        bottomSheet.setContentView(dialogView);
        ResponsiveHelper.configureBottomSheet(bottomSheet, requireContext());

        TextView tvBadge = dialogView.findViewById(R.id.tvDeleteUserBadge);
        ProgressBar pbDelete = dialogView.findViewById(R.id.pbDeleteUser);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelDeleteUser);
        MaterialButton btnConfirm = dialogView.findViewById(R.id.btnConfirmDeleteUser);

        String username = user.getUsername() != null ? user.getUsername() : "user";
        tvBadge.setText(user.getDisplayName() + " (@" + username + ")");

        btnCancel.setOnClickListener(v -> bottomSheet.dismiss());
        btnConfirm.setOnClickListener(v -> {
            boolean isClient = "client".equalsIgnoreCase(user.getRole()) || user.getClientId() > 0;
            String type = isClient ? "client" : "user";
            int targetId = isClient ? user.getClientId() : user.getUserId();

            if (targetId <= 0) {
                Toast.makeText(getContext(), "Invalid user ID for deletion.", Toast.LENGTH_SHORT).show();
                return;
            }

            pbDelete.setVisibility(View.VISIBLE);
            btnConfirm.setEnabled(false);
            btnCancel.setEnabled(false);

            ApiClient.getService().softDeleteAccount(type, targetId).enqueue(new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                    if (!isAdded()) return;
                    pbDelete.setVisibility(View.GONE);
                    btnConfirm.setEnabled(true);
                    btnCancel.setEnabled(true);

                    if (response.isSuccessful()) {
                        Toast.makeText(getContext(), "🗑️ @" + username + " deactivated (soft deleted).", Toast.LENGTH_SHORT).show();
                        bottomSheet.dismiss();
                        loadUsers();
                    } else {
                        String msg = parseErrorMessage(response, "Failed to delete user.");
                        Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                    }
                }

                @Override
                public void onFailure(Call<ResponseBody> call, Throwable t) {
                    if (!isAdded()) return;
                    pbDelete.setVisibility(View.GONE);
                    btnConfirm.setEnabled(true);
                    btnCancel.setEnabled(true);
                    Toast.makeText(getContext(), "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        });

        bottomSheet.show();
    }

    private String parseErrorMessage(Response<ResponseBody> response, String fallback) {
        try {
            if (response.errorBody() != null) {
                String raw = response.errorBody().string();
                org.json.JSONObject obj = new org.json.JSONObject(raw);
                if (obj.has("error")) {
                    String msg = obj.getString("error");
                    if (obj.has("details")) {
                        msg += ": " + obj.getString("details");
                    }
                    return msg;
                }
                if (obj.has("message")) return obj.getString("message");
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
