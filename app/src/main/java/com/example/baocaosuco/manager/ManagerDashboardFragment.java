package com.example.baocaosuco.manager;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.BarChartView;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.example.baocaosuco.integration.ui.ShareBarView;
import com.google.android.material.color.MaterialColors;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Read-only statistics over the incidents loaded through the same pager as the list. */
public class ManagerDashboardFragment extends Fragment {
    private static final int WEEK_DAYS = 7;
    private static final long HOUR = 60L * 60 * 1000;

    private IncidentListUi.PageLoader pages;
    private View refresh;
    private View content;
    private View progress;
    private TextView status;
    private TextView updated;
    private TextView state;
    private View retry;
    private View more;
    private TextView total;
    private TextView pending;
    private TextView processing;
    private TextView overdue;
    private TextView completed;
    private LinearLayout statusContainer;
    private LinearLayout priorityContainer;
    private LinearLayout overdueContainer;
    private TextView overdueEmpty;
    private BarChartView chart;
    private LinearLayout workloadContainer;
    private TextView workloadEmpty;
    private TextView averageAge;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_manager_dashboard, container, false);
        refresh = view.findViewById(R.id.btn_stats_refresh);
        content = view.findViewById(R.id.stats_content);
        progress = view.findViewById(R.id.stats_progress);
        status = view.findViewById(R.id.tv_stats_status);
        updated = view.findViewById(R.id.tv_system_health_msg);
        state = view.findViewById(R.id.tv_stats_state);
        retry = view.findViewById(R.id.btn_stats_retry);
        more = view.findViewById(R.id.btn_stats_more);
        total = view.findViewById(R.id.tv_stat_total);
        pending = view.findViewById(R.id.tv_stat_pending);
        processing = view.findViewById(R.id.tv_stat_processing);
        overdue = view.findViewById(R.id.tv_stat_overdue);
        completed = view.findViewById(R.id.tv_stat_completed);
        statusContainer = view.findViewById(R.id.stats_status_container);
        priorityContainer = view.findViewById(R.id.stats_priority_container);
        overdueContainer = view.findViewById(R.id.stats_overdue_container);
        overdueEmpty = view.findViewById(R.id.tv_stats_overdue_empty);
        chart = view.findViewById(R.id.stats_chart_week);
        workloadContainer = view.findViewById(R.id.stats_workload_container);
        workloadEmpty = view.findViewById(R.id.tv_stats_workload_empty);
        averageAge = view.findViewById(R.id.tv_stats_avg_age);

        pages = new IncidentListUi.PageLoader(new FirebaseIncidentRepository().managerPages(),
                new IncidentListUi.PageLoader.Listener() {
                    @Override public void onPage(List<IncidentSnapshot> rows, boolean hasMore,
                                                 boolean loading) {
                        showPage(rows, hasMore, loading);
                    }

                    @Override public void onError(List<IncidentSnapshot> rows,
                                                  IncidentRepository.Error error) {
                        showError(rows, error);
                    }
                });
        refresh.setOnClickListener(v -> { if (pages != null) pages.restart(); });
        retry.setOnClickListener(v -> pages.restart());
        more.setOnClickListener(v -> pages.openMoreOrStop());
        view.findViewById(R.id.card_stat_total).setOnClickListener(v -> open(R.id.chip_mgr_all));
        view.findViewById(R.id.card_stat_pending).setOnClickListener(v -> open(R.id.chip_mgr_waiting));
        view.findViewById(R.id.card_stat_processing).setOnClickListener(v -> open(R.id.chip_mgr_processing));
        view.findViewById(R.id.card_stat_overdue).setOnClickListener(v -> open(R.id.chip_mgr_overdue));
        view.findViewById(R.id.card_stat_completed).setOnClickListener(v -> open(R.id.chip_mgr_done));
        showLoadingOnly();
        return view;
    }

    private void open(int chipId) {
        if (getActivity() instanceof ManagerMainActivity) {
            ((ManagerMainActivity) getActivity()).openIncidents(chipId);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        pages.restart();
    }

    @Override
    public void onPause() {
        pages.clear();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        pages.clear();
        pages = null;
        super.onDestroyView();
    }

    private void showLoadingOnly() {
        content.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
        updated.setText("");
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty()) {
            if (loading) { showLoadingOnly(); return; }
            content.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            more.setVisibility(View.GONE);
            status.setText("");
            updated.setText("");
            state.setText(R.string.stats_empty);
            state.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }
        bind(rows);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        status.setText(getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        if (rows.isEmpty()) {
            content.setVisibility(View.GONE);
            status.setText("");
            updated.setText("");
            state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
            state.setVisibility(View.VISIBLE);
            return;
        }
        bind(rows);
        state.setVisibility(View.GONE);
        status.setText(getString(R.string.stats_loaded_partial, rows.size()));
    }

    private void bind(List<IncidentSnapshot> rows) {
        long now = System.currentTimeMillis();
        ManagerStatistics stats = ManagerStatistics.count(rows, now);
        total.setText(String.valueOf(stats.total()));
        pending.setText(String.valueOf(stats.pending()));
        processing.setText(String.valueOf(stats.inProgress()));
        overdue.setText(String.valueOf(stats.overdue()));
        completed.setText(String.valueOf(stats.finished()));
        updated.setText(getString(R.string.stats_updated_at,
                new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now))));

        statusContainer.removeAllViews();
        addShareRow(statusContainer, R.string.stats_status_new, stats.created(), stats.total(),
                R.color.f7_new_fg);
        addShareRow(statusContainer, R.string.stats_status_assigned, stats.assigned(), stats.total(),
                R.color.f7_assigned_fg);
        addShareRow(statusContainer, R.string.stats_status_in_progress, stats.inProgress(),
                stats.total(), R.color.f7_progress_fg);
        addShareRow(statusContainer, R.string.stats_status_completed, stats.completed(),
                stats.total(), R.color.f7_completed_fg);
        addShareRow(statusContainer, R.string.stats_status_closed, stats.closed(), stats.total(),
                R.color.f7_closed_fg);

        priorityContainer.removeAllViews();
        addShareRow(priorityContainer, R.string.stats_priority_urgent, stats.urgent(), stats.total(),
                R.color.f7_new_fg);
        addShareRow(priorityContainer, R.string.stats_priority_normal, stats.normal(), stats.total(),
                R.color.f7_assigned_fg);
        addShareRow(priorityContainer, R.string.stats_priority_low, stats.low(), stats.total(),
                R.color.f7_completed_fg);

        com.google.firebase.auth.FirebaseUser user =
                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        HandlerSuggestionStore.shared().update(user == null ? null : user.getUid(),
                HandlerDirectory.build(rows, now));
        bindOverdueTop(rows, now);
        bindWeek(rows, now);
        bindWorkload(rows);

        long age = ManagerStatistics.averageOpenAgeMillis(rows, now);
        averageAge.setText(age < 0 ? getString(R.string.stats_avg_age_none)
                : getString(R.string.stats_avg_age, formatDuration(age)));
        content.setVisibility(View.VISIBLE);
    }

    private void addShareRow(LinearLayout parent, int labelRes, int count, int whole,
                             @ColorRes int colorRes) {
        View row = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_stats_share_row, parent, false);
        ((TextView) row.findViewById(R.id.tv_share_label)).setText(labelRes);
        int percent = ManagerStatistics.percent(count, whole);
        ((TextView) row.findViewById(R.id.tv_share_value))
                .setText(getString(R.string.stats_row_value, count, percent));
        ((ShareBarView) row.findViewById(R.id.share_bar)).setShare(
                whole <= 0 ? 0f : count / (float) whole,
                ContextCompat.getColor(parent.getContext(), colorRes));
        parent.addView(row);
    }

    private void bindOverdueTop(List<IncidentSnapshot> rows, long now) {
        overdueContainer.removeAllViews();
        List<IncidentSnapshot> top = ManagerStatistics.mostOverdue(rows, now, 5);
        overdueEmpty.setVisibility(top.isEmpty() ? View.VISIBLE : View.GONE);
        for (IncidentSnapshot incident : top) {
            View row = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_stats_overdue_row, overdueContainer, false);
            ((TextView) row.findViewById(R.id.tv_overdue_title)).setText(incident.getTitle());
            ((TextView) row.findViewById(R.id.tv_overdue_detail)).setText(
                    getString(R.string.stats_overdue_by, formatDuration(now - incident.getDueAtMillis()),
                            incident.getLocation()));
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ManagerDetailActivity.class);
                intent.putExtra("incident_id", incident.getId());
                startActivity(intent);
            });
            overdueContainer.addView(row);
        }
    }

    private void bindWeek(List<IncidentSnapshot> rows, long now) {
        TimeZone zone = TimeZone.getDefault();
        int[] perDay = ManagerStatistics.createdPerDay(rows, now, zone, WEEK_DAYS);
        String[] labels = new String[WEEK_DAYS];
        SimpleDateFormat format = new SimpleDateFormat("dd/MM", Locale.getDefault());
        format.setTimeZone(zone);
        Calendar day = Calendar.getInstance(zone);
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_YEAR, -(WEEK_DAYS - 1));
        StringBuilder description = new StringBuilder(getString(R.string.stats_section_week));
        for (int i = 0; i < WEEK_DAYS; i++) {
            labels[i] = format.format(day.getTime());
            description.append(i == 0 ? ": " : ", ").append(labels[i]).append(" ").append(perDay[i]);
            day.add(Calendar.DAY_OF_YEAR, 1);
        }
        int textColor = MaterialColors.getColor(chart,
                com.google.android.material.R.attr.colorOnSurface);
        chart.setData(perDay, labels, ContextCompat.getColor(requireContext(), R.color.pink_primary),
                textColor);
        chart.setContentDescription(description.toString());
    }

    private void bindWorkload(List<IncidentSnapshot> rows) {
        workloadContainer.removeAllViews();
        List<ManagerStatistics.Workload> workload = ManagerStatistics.workload(rows, 5);
        workloadEmpty.setVisibility(workload.isEmpty() ? View.VISIBLE : View.GONE);
        int max = 1;
        for (ManagerStatistics.Workload entry : workload) max = Math.max(max, entry.count);
        for (ManagerStatistics.Workload entry : workload) {
            View row = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_stats_share_row, workloadContainer, false);
            ((TextView) row.findViewById(R.id.tv_share_label)).setText(entry.name);
            ((TextView) row.findViewById(R.id.tv_share_value))
                    .setText(getString(R.string.stats_workload_value, entry.count));
            ((ShareBarView) row.findViewById(R.id.share_bar)).setShare(entry.count / (float) max,
                    ContextCompat.getColor(requireContext(), R.color.f7_assigned_fg));
            // Tapping a name opens that handler's profile (same normalized key as the team tab).
            android.util.TypedValue ripple = new android.util.TypedValue();
            requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground,
                    ripple, true);
            row.setBackgroundResource(ripple.resourceId);
            row.setMinimumHeight(Math.round(48 * getResources().getDisplayMetrics().density));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ManagerHandlerActivity.class);
                intent.putExtra(ManagerHandlerActivity.EXTRA_KEY,
                        HandlerDirectory.normalizeKey(entry.name));
                startActivity(intent);
            });
            workloadContainer.addView(row);
        }
    }

    private String formatDuration(long millis) {
        long hours = Math.max(0, millis) / HOUR;
        if (hours < 48) return getString(R.string.stats_hours, hours);
        return getString(R.string.stats_days, hours / 24);
    }
}
