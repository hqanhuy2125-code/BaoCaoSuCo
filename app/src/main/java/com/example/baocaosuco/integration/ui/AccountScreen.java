package com.example.baocaosuco.integration.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.baocaosuco.R;
import com.example.baocaosuco.auth.AuthRepositories;
import com.example.baocaosuco.auth.AuthRepository;
import com.example.baocaosuco.auth.LoginActivity;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.model.User;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.manager.HandlerSuggestionStore;
import com.example.baocaosuco.manager.ManagerMainActivity;
import com.example.baocaosuco.resident.ResidentMainActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Read-only account screen shared by both roles: identity (name, email, role, creation date),
 * a small overview counted from the incidents already loaded, the incident workflow, appearance,
 * app info and a confirmed sign-out. It performs no write. As in the former profile dialog the
 * identity is shown only when the active uid and the expected role match; otherwise it stays "—".
 */
public final class AccountScreen {
    /** Extra for the main screens: open the incident list with this filter chip selected. */
    public static final String EXTRA_OPEN_FILTER = "account_open_filter_chip";
    /** Extra for the resident main screen: open a tab or the report form. */
    public static final String EXTRA_OPEN_TARGET = "account_open_target";
    public static final String TARGET_PENDING = "pending";
    public static final String TARGET_CREATE = "create";
    public static final String TARGET_TRACKING = "tracking";

    private final AppCompatActivity activity;
    private final boolean manager;
    private final TextView email;
    private final View skeleton;
    private final View overviewContent;
    private final GridLayout grid;
    private final TextView overviewStatus;
    private final View overviewError;
    private final com.google.android.material.button.MaterialButton action;
    private IncidentListUi.PageLoader pages;
    private String currentEmail = "";

    private AccountScreen(AppCompatActivity activity, boolean manager) {
        this.activity = activity;
        this.manager = manager;
        email = activity.findViewById(R.id.acc_email);
        skeleton = activity.findViewById(R.id.acc_overview_skeleton);
        overviewContent = activity.findViewById(R.id.acc_overview_content);
        grid = activity.findViewById(R.id.acc_overview_grid);
        overviewStatus = activity.findViewById(R.id.acc_overview_status);
        overviewError = activity.findViewById(R.id.acc_overview_error);
        action = activity.findViewById(R.id.btn_acc_overview_action);
    }

    public static void attach(AppCompatActivity activity, String expectedRole) {
        AccountScreen screen = new AccountScreen(activity, User.ROLE_MANAGER.equals(expectedRole));
        // Same as the system Back: closes this screen only, nothing about the session changes.
        activity.findViewById(R.id.btn_acc_back).setOnClickListener(
                v -> activity.getOnBackPressedDispatcher().onBackPressed());
        screen.bindIdentity(expectedRole);
        screen.bindStatic();
        screen.bindOverview();
        screen.bindResidentExtras();
    }

    // ---- resident only: shortcuts and frequently asked questions ----

    private void bindResidentExtras() {
        styleLogout();
        if (manager) {
            arrangeBody(true);
            return;
        }
        activity.findViewById(R.id.acc_resident_extras).setVisibility(View.VISIBLE);
        UiMotion.press(activity.findViewById(R.id.btn_acc_report_new), true);
        activity.findViewById(R.id.btn_acc_report_new).setOnClickListener(
                v -> openResidentTarget(TARGET_CREATE));
        activity.findViewById(R.id.btn_acc_open_pending).setOnClickListener(
                v -> openResidentTarget(TARGET_PENDING));
        activity.findViewById(R.id.row_acc_tracking).setOnClickListener(
                v -> openResidentTarget(TARGET_TRACKING));
        ((TextView) activity.findViewById(R.id.tv_acc_app_title)).setText(R.string.account_section_settings);
        arrangeBody(false);

        LayoutInflater inflater = LayoutInflater.from(activity);
        LinearLayout faq = activity.findViewById(R.id.acc_faq_container);
        addFaq(inflater, faq, R.string.faq_q1, activity.getString(R.string.faq_a1,
                SlaHours.forPriority("URGENT"), SlaHours.forPriority("NORMAL"),
                SlaHours.forPriority("LOW")));
        addFaq(inflater, faq, R.string.faq_q2, activity.getString(R.string.faq_a2));
        addFaq(inflater, faq, R.string.faq_q3, activity.getString(R.string.faq_a3));
        addFaq(inflater, faq, R.string.faq_q4, activity.getString(R.string.faq_a4));
    }

    /** Resident order: overview, report button + shortcuts, settings, about, sign-out, process, FAQ. */
    private void arrangeBody(boolean forManager) {
        int stroke = androidx.core.content.ContextCompat.getColor(activity, R.color.f7_card_stroke);
        for (int id : new int[]{R.id.card_acc_overview, R.id.card_acc_rows, R.id.card_acc_appearance,
                R.id.card_acc_about, R.id.card_acc_workflow, R.id.card_acc_faq}) {
            ((com.google.android.material.card.MaterialCardView) activity.findViewById(id))
                    .setStrokeColor(stroke);
        }
        if (forManager) {
            // Manager: overview, settings, about, sign-out, workflow (no resident-only blocks).
            View overviewCard = activity.findViewById(R.id.card_acc_overview);
            if (!(overviewCard.getParent() instanceof android.view.ViewGroup)) return;
            android.view.ViewGroup root = (android.view.ViewGroup) overviewCard.getParent();
            View[] order = {overviewCard, activity.findViewById(R.id.card_acc_appearance),
                    activity.findViewById(R.id.card_acc_about), activity.findViewById(R.id.btn_acc_logout),
                    activity.findViewById(R.id.card_acc_workflow)};
            for (View view : order) root.removeView(view);
            for (View view : order) root.addView(view);
            android.view.ViewGroup.LayoutParams p = order[3].getLayoutParams();
            if (p instanceof android.view.ViewGroup.MarginLayoutParams) {
                ((android.view.ViewGroup.MarginLayoutParams) p).bottomMargin =
                        Math.round(16 * activity.getResources().getDisplayMetrics().density);
            }
            return;
        }
        View overview = activity.findViewById(R.id.card_acc_overview);
        if (!(overview.getParent() instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup root = (android.view.ViewGroup) overview.getParent();
        View extras = activity.findViewById(R.id.acc_resident_extras);
        View faq = activity.findViewById(R.id.card_acc_faq);
        ((android.view.ViewGroup) faq.getParent()).removeView(faq);
        View[] order = {overview, extras, activity.findViewById(R.id.card_acc_appearance),
                activity.findViewById(R.id.card_acc_about), activity.findViewById(R.id.btn_acc_logout),
                activity.findViewById(R.id.card_acc_workflow), faq};
        for (View view : order) root.removeView(view);
        for (View view : order) root.addView(view);
        android.view.ViewGroup.LayoutParams params = order[4].getLayoutParams();
        if (params instanceof android.view.ViewGroup.MarginLayoutParams) {
            ((android.view.ViewGroup.MarginLayoutParams) params).bottomMargin =
                    Math.round(16 * activity.getResources().getDisplayMetrics().density);
        }
    }

    /** Outlined red sign-out button; the words and the dialog are unchanged. */
    private void styleLogout() {
        com.google.android.material.button.MaterialButton logout =
                activity.findViewById(R.id.btn_acc_logout);
        int red = androidx.core.content.ContextCompat.getColor(activity, R.color.f7_warning);
        logout.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        logout.setTextColor(red);
        logout.setIconTint(android.content.res.ColorStateList.valueOf(red));
        logout.setStrokeColor(android.content.res.ColorStateList.valueOf(red));
        logout.setStrokeWidth(Math.round(2 * activity.getResources().getDisplayMetrics().density));
    }

    private void addFaq(LayoutInflater inflater, LinearLayout parent, int questionRes, String answer) {
        View item = inflater.inflate(R.layout.item_account_faq, parent, false);
        View row = item.findViewById(R.id.faq_question_row);
        TextView question = item.findViewById(R.id.tv_faq_question);
        TextView body = item.findViewById(R.id.tv_faq_answer);
        View chevron = item.findViewById(R.id.iv_faq_chevron);
        question.setText(questionRes);
        body.setText(answer);
        androidx.core.view.ViewCompat.setStateDescription(row, activity.getString(R.string.faq_collapsed));
        row.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            chevron.setRotation(open ? 180f : 0f);
            androidx.core.view.ViewCompat.setStateDescription(row, activity.getString(
                    open ? R.string.faq_expanded : R.string.faq_collapsed));
        });
        parent.addView(item);
    }

    /** Brings the running resident screen back and asks it for a tab or the report form. */
    private void openResidentTarget(String target) {
        Intent intent = new Intent(activity, ResidentMainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_OPEN_TARGET, target);
        activity.startActivity(intent);
        activity.finish();
    }

    // ---- identity ----

    private void bindIdentity(String expectedRole) {
        TextView initial = activity.findViewById(R.id.acc_initial);
        TextView name = activity.findViewById(R.id.acc_name);
        TextView role = activity.findViewById(R.id.acc_role);
        TextView created = activity.findViewById(R.id.acc_created);
        String dash = activity.getString(R.string.profile_dash);
        for (TextView field : new TextView[]{initial, name, email, role, created}) field.setText(dash);

        activity.findViewById(R.id.btn_acc_copy_email).setOnClickListener(v -> copyEmail());

        FirebaseUser active = FirebaseAuth.getInstance().getCurrentUser();
        final String uid = active == null ? null : active.getUid();
        if (uid == null) return;
        AuthRepositories.get(activity).getCurrentUser(new AuthRepository.Callback<User>() {
            @Override
            public void onSuccess(User user) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                FirebaseUser now = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null || now == null || !uid.equals(now.getUid())
                        || !uid.equals(user.getUid()) || expectedRole == null
                        || !expectedRole.equals(user.getRole())) return;
                String shown = DisplayNameUi.friendly(user.getDisplayName(), user.getEmail(),
                        activity.getString(manager ? R.string.profile_role_manager
                                : R.string.profile_role_resident));
                name.setText(shown);
                currentEmail = user.getEmail() == null ? "" : user.getEmail();
                email.setText(valueOrDash(user.getEmail(), dash));
                role.setText(activity.getString(manager ? R.string.profile_role_manager
                        : R.string.profile_role_resident));
                initial.setText(initialOf(shown, dash));
                if (user.getCreatedAt() != null) {
                    Date when = new Date(user.getCreatedAt().toDate().getTime());
                    Locale vi = Locale.forLanguageTag("vi-VN");
                    created.setText(manager
                            ? activity.getString(R.string.account_created_on,
                                    new SimpleDateFormat("dd/MM/yyyy", vi).format(when))
                            : activity.getString(R.string.account_member_since,
                                    new SimpleDateFormat("MM/yyyy", vi).format(when)));
                }
            }

            @Override
            public void onError(String message) { }
        });
    }

    private void copyEmail() {
        if (currentEmail.isEmpty()) return;
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText(activity.getString(R.string.account_copy_email),
                currentEmail));
        Toast.makeText(activity, R.string.account_email_copied, Toast.LENGTH_SHORT).show();
    }

    // ---- workflow, appearance, about, sign-out (no data needed) ----

    private void bindStatic() {
        LayoutInflater inflater = LayoutInflater.from(activity);
        LinearLayout steps = activity.findViewById(R.id.acc_workflow_container);
        addStep(inflater, steps, 1, R.string.stats_status_new, R.string.account_step_new_body,
                R.string.account_actor_resident);
        addStep(inflater, steps, 2, R.string.stats_status_assigned, R.string.account_step_assigned_body,
                R.string.account_actor_manager);
        addStep(inflater, steps, 3, R.string.stats_status_in_progress, R.string.account_step_in_progress_body,
                R.string.account_actor_manager);
        addStep(inflater, steps, 4, R.string.stats_status_completed, R.string.account_step_completed_body,
                R.string.account_actor_manager);
        addStep(inflater, steps, 5, R.string.stats_status_closed, R.string.account_step_closed_body,
                R.string.account_actor_resident);

        LinearLayout sla = activity.findViewById(R.id.acc_sla_container);
        addSla(sla, R.string.stats_priority_urgent, "URGENT");
        addSla(sla, R.string.stats_priority_normal, "NORMAL");
        addSla(sla, R.string.stats_priority_low, "LOW");

        MaterialSwitch theme = activity.findViewById(R.id.switch_acc_theme);
        theme.setChecked((activity.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        theme.setOnCheckedChangeListener((button, checked) -> AppCompatDelegate.setDefaultNightMode(
                checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO));
        ((TextView) activity.findViewById(R.id.acc_version)).setText(versionText(activity));

        activity.findViewById(R.id.btn_acc_logout).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.profile_logout)
                        .setMessage(R.string.account_logout_confirm)
                        .setNegativeButton(R.string.account_cancel, null)
                        .setPositiveButton(R.string.profile_logout, (d, w) -> signOutAndLeave())
                        .show());
    }

    private void addStep(LayoutInflater inflater, LinearLayout parent, int number, int titleRes,
                         int bodyRes, int actorRes) {
        View step = inflater.inflate(manager ? R.layout.item_account_workflow_step
                : R.layout.item_account_step_resident, parent, false);
        if (!manager) {
            ((TextView) step.findViewById(R.id.tv_step_number)).setText(String.valueOf(number));
            if (number == 5) step.findViewById(R.id.step_connector).setVisibility(View.INVISIBLE);
        }
        ((TextView) step.findViewById(R.id.tv_step_title)).setText(
                manager ? activity.getString(R.string.account_step_title, number, activity.getString(titleRes))
                        : activity.getString(titleRes));
        ((TextView) step.findViewById(R.id.tv_step_body)).setText(bodyRes);
        ((TextView) step.findViewById(R.id.tv_step_role)).setText(
                activity.getString(R.string.account_step_role, activity.getString(actorRes)));
        parent.addView(step);
    }

    private void addSla(LinearLayout parent, int labelRes, String priority) {
        TextView line = new TextView(activity);
        line.setText(activity.getString(R.string.account_sla_line, activity.getString(labelRes),
                SlaHours.forPriority(priority)));
        line.setTextSize(13);
        line.setMinHeight(Math.round(32 * activity.getResources().getDisplayMetrics().density));
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.setTextColor(androidx.core.content.ContextCompat.getColor(activity, R.color.f7_nav_active));
        parent.addView(line);
    }

    private void signOutAndLeave() {
        HandlerSuggestionStore.shared().clear();
        com.example.baocaosuco.resident.PendingCountStore.shared().clear();
        AuthRepositories.get(activity).signOut();
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }

    // ---- overview: the incidents already available through the existing pager ----

    private void bindOverview() {
        FirebaseIncidentRepository repository = new FirebaseIncidentRepository();
        pages = new IncidentListUi.PageLoader(manager ? repository.managerPages()
                : repository.residentPages(), new IncidentListUi.PageLoader.Listener() {
            @Override public void onPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
                showOverview(rows, hasMore, loading);
            }

            @Override public void onError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
                showOverviewError(rows);
            }
        });
        activity.findViewById(R.id.btn_acc_overview_retry).setOnClickListener(v -> {
            showSkeleton();
            pages.restart();
        });
        showSkeleton();
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override public void onResume(@NonNull LifecycleOwner owner) { pages.restart(); }

            @Override public void onPause(@NonNull LifecycleOwner owner) { pages.clear(); }
        });
    }

    private void showSkeleton() {
        skeleton.setVisibility(View.VISIBLE);
        overviewContent.setVisibility(View.GONE);
        overviewError.setVisibility(View.GONE);
    }

    private void showOverview(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) { showSkeleton(); return; }
        bindCounts(rows);
        overviewStatus.setText(rows.isEmpty() ? activity.getString(R.string.stats_empty)
                : activity.getString(loading ? R.string.stats_loading_more
                        : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
    }

    private void showOverviewError(List<IncidentSnapshot> rows) {
        if (rows.isEmpty()) {
            // Only this card is affected; identity, workflow and sign-out keep working.
            skeleton.setVisibility(View.GONE);
            overviewContent.setVisibility(View.GONE);
            overviewError.setVisibility(View.VISIBLE);
            return;
        }
        bindCounts(rows);
        overviewStatus.setText(activity.getString(R.string.stats_loaded_partial, rows.size()));
    }

    private void bindCounts(List<IncidentSnapshot> rows) {
        AccountSummary summary = AccountSummary.count(rows, System.currentTimeMillis());
        grid.removeAllViews();
        grid.setColumnCount(2);
        if (manager) {
            addStat(R.string.account_stat_open, summary.open());
            addStat(R.string.account_stat_overdue, summary.overdue());
            addStat(R.string.account_stat_unassigned, summary.unassigned());
            configureAction(R.string.account_action_manager, summary.unassigned(),
                    ManagerMainActivity.class, R.id.chip_mgr_pending);
        } else {
            // Mới + Đang xử lý (assigned or in progress) = the count on the Theo dõi tab.
            addStat(R.string.account_stat_new, summary.unassigned(),
                    v -> openResidentTarget(TARGET_TRACKING));
            addStat(R.string.account_stat_in_progress, summary.inProgress(),
                    v -> openResidentTarget(TARGET_TRACKING));
            addStat(R.string.account_stat_pending_confirm, summary.awaitingConfirmation(),
                    v -> openResidentTarget(TARGET_PENDING));
            addStat(R.string.account_stat_closed, summary.closed(), v -> openResidentFilter(R.id.chip_mgr_closed));
            action.setVisibility(View.GONE);
        }
        skeleton.setVisibility(View.GONE);
        overviewError.setVisibility(View.GONE);
        overviewContent.setVisibility(View.VISIBLE);
    }

    private void openResidentFilter(int chipId) {
        Intent intent = new Intent(activity, ResidentMainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_OPEN_FILTER, chipId);
        activity.startActivity(intent);
        activity.finish();
    }

    private void addStat(int labelRes, int value) {
        addStat(labelRes, value, null);
    }

    private void addStat(int labelRes, int value, View.OnClickListener onClick) {
        View tile = LayoutInflater.from(activity).inflate(R.layout.item_account_stat, grid, false);
        ((TextView) tile.findViewById(R.id.tv_acc_stat_value)).setText(String.valueOf(value));
        ((TextView) tile.findViewById(R.id.tv_acc_stat_label)).setText(labelRes);
        tile.setContentDescription(activity.getString(R.string.account_stat_card_description,
                activity.getString(labelRes), value));
        if (onClick != null) {
            android.util.TypedValue ripple = new android.util.TypedValue();
            activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            tile.setBackgroundResource(ripple.resourceId);
            tile.setClickable(true);
            tile.setFocusable(true);
            tile.setOnClickListener(onClick);
        }
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        params.width = 0;
        grid.addView(tile, params);
    }

    private void configureAction(int labelRes, int count, Class<?> target, int chipId) {
        if (count <= 0) {
            action.setVisibility(View.GONE);
            return;
        }
        action.setText(labelRes);
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> {
            // Bring the existing main screen back and ask it to show the filtered list; it does
            // not recreate itself, re-check the role or touch the session.
            Intent intent = new Intent(activity, target);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            if (chipId != 0) intent.putExtra(EXTRA_OPEN_FILTER, chipId);
            else intent.putExtra(EXTRA_OPEN_TARGET, TARGET_PENDING);
            activity.startActivity(intent);
            activity.finish();
        });
    }

    private static String versionText(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return context.getString(R.string.account_version, info.versionName,
                    PackageInfoCompat.getLongVersionCode(info));
        } catch (PackageManager.NameNotFoundException e) {
            return context.getString(R.string.profile_dash);
        }
    }

    private static String valueOrDash(String value, String dash) {
        return value == null || value.trim().isEmpty() ? dash : value;
    }

    static String initialOf(String displayName, String fallback) {
        if (displayName == null || displayName.trim().isEmpty()) return fallback;
        String trimmed = displayName.trim();
        int end = trimmed.offsetByCodePoints(0, 1);
        return trimmed.substring(0, end).toUpperCase(Locale.ROOT);
    }
}
