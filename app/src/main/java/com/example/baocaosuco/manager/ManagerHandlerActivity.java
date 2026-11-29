package com.example.baocaosuco.manager;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.example.baocaosuco.integration.ui.ShareBarView;
import com.example.baocaosuco.logic.IncidentStatus;
import com.example.baocaosuco.resident.IncidentAdapter;
import com.google.android.material.chip.ChipGroup;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * One inferred handler: figures, status split and the incidents assigned to that typed name.
 * Read-only; the incident detail and its actions are the existing {@link ManagerDetailActivity}.
 */
public class ManagerHandlerActivity extends AppCompatActivity {
    public static final String EXTRA_KEY = "handler_key";
    private static final long HOUR = 60L * 60 * 1000;

    private String key;
    private IncidentListUi.PageLoader pages;
    private List<IncidentSnapshot> mine = new ArrayList<>();
    private IncidentAdapter adapter;
    private LinearLayout incidentContainer;
    private ChipGroup filters;
    private View content;
    private View progress;
    private TextView status;
    private TextView state;
    private View retry;
    private TextView listEmpty;
    private boolean everLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manager_handler);
        IncidentUiText.applyInsets(this, findViewById(R.id.main));
        key = getIntent().getStringExtra(EXTRA_KEY);
        content = findViewById(R.id.handler_content);
        progress = findViewById(R.id.handler_progress);
        status = findViewById(R.id.tv_handler_status);
        state = findViewById(R.id.tv_handler_state);
        retry = findViewById(R.id.btn_handler_retry);
        listEmpty = findViewById(R.id.tv_handler_list_empty);
        filters = findViewById(R.id.chip_group_handler);

        incidentContainer = findViewById(R.id.handler_incident_container);
        adapter = new IncidentAdapter(true, incident -> {
            Intent intent = new Intent(this, ManagerDetailActivity.class);
            intent.putExtra("incident_id", incident.getId());
            startActivity(intent);
        });
        filters.setOnCheckedStateChangeListener((group, ids) -> renderList());

        findViewById(R.id.btn_handler_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_handler_refresh).setOnClickListener(v -> pages.restart());
        retry.setOnClickListener(v -> pages.restart());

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
        showLoadingOnly();
    }

    @Override
    protected void onResume() {
        super.onResume();
        pages.restart();
    }

    @Override
    protected void onPause() {
        pages.clear();
        super.onPause();
    }

    private void showLoadingOnly() {
        content.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading && !everLoaded) { showLoadingOnly(); return; }
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        long now = System.currentTimeMillis();
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, now);
        HandlerDirectory.Handler handler = HandlerDirectory.find(handlers, key);
        if (handler == null) {
            if (loading) return; // keep waiting: later pages may contain this name
            content.setVisibility(View.GONE);
            status.setText("");
            state.setText(R.string.handler_not_found);
            state.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }
        everLoaded = true;
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        status.setText(getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size())
                + " · " + getString(R.string.stats_updated_at,
                new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now))));
        bind(handler, HandlerDirectory.incidentsOf(rows, key));
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        progress.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        HandlerDirectory.Handler handler = HandlerDirectory.find(
                HandlerDirectory.build(rows, System.currentTimeMillis()), key);
        if (handler == null) {
            content.setVisibility(View.GONE);
            status.setText("");
            state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
            state.setVisibility(View.VISIBLE);
            return;
        }
        state.setVisibility(View.GONE);
        status.setText(getString(R.string.stats_loaded_partial, rows.size()));
        bind(handler, HandlerDirectory.incidentsOf(rows, key));
    }

    private void bind(HandlerDirectory.Handler handler, List<IncidentSnapshot> incidents) {
        mine = incidents;
        ((TextView) findViewById(R.id.tv_handler_profile_initial))
                .setText(ManagerTeamFragment.initialOf(handler.displayName()));
        ((TextView) findViewById(R.id.tv_handler_profile_name)).setText(handler.displayName());
        ((TextView) findViewById(R.id.tv_handler_holding_value)).setText(String.valueOf(handler.holding()));
        ((TextView) findViewById(R.id.tv_handler_overdue_value)).setText(String.valueOf(handler.overdue()));
        ((TextView) findViewById(R.id.tv_handler_finished_value)).setText(String.valueOf(handler.finished()));
        long age = handler.averageHoldingAgeMillis();
        ((TextView) findViewById(R.id.tv_handler_age_value)).setText(age < 0
                ? getString(R.string.handler_age_none) : formatDuration(age));

        LinearLayout container = findViewById(R.id.handler_status_container);
        container.removeAllViews();
        addShareRow(container, R.string.stats_status_new, handler.created(), handler.total(), R.color.f7_new_fg);
        addShareRow(container, R.string.stats_status_assigned, handler.assigned(), handler.total(),
                R.color.f7_assigned_fg);
        addShareRow(container, R.string.stats_status_in_progress, handler.inProgress(), handler.total(),
                R.color.f7_progress_fg);
        addShareRow(container, R.string.stats_status_completed, handler.completed(), handler.total(),
                R.color.f7_completed_fg);
        addShareRow(container, R.string.stats_status_closed, handler.closed(), handler.total(),
                R.color.f7_closed_fg);
        content.setVisibility(View.VISIBLE);
        renderList();
    }

    private void addShareRow(LinearLayout parent, int labelRes, int count, int whole, int colorRes) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_stats_share_row, parent, false);
        ((TextView) row.findViewById(R.id.tv_share_label)).setText(labelRes);
        ((TextView) row.findViewById(R.id.tv_share_value)).setText(getString(R.string.stats_row_value,
                count, ManagerStatistics.percent(count, whole)));
        ((ShareBarView) row.findViewById(R.id.share_bar)).setShare(
                whole <= 0 ? 0f : count / (float) whole, ContextCompat.getColor(this, colorRes));
        parent.addView(row);
    }

    private void renderList() {
        long now = System.currentTimeMillis();
        int checked = filters.getCheckedChipId();
        List<IncidentSnapshot> shown = new ArrayList<>();
        for (IncidentSnapshot incident : mine) {
            boolean closed = incident.getStatus() == IncidentStatus.CLOSED;
            boolean keep;
            if (checked == R.id.chip_h_holding) keep = !closed;
            else if (checked == R.id.chip_h_overdue) keep = ManagerIncidentCoordinator.isOverdue(incident, now);
            else if (checked == R.id.chip_h_closed) keep = closed;
            else keep = true;
            if (keep) shown.add(incident);
        }
        adapter.setItems(shown);
        // Cards are built from the existing adapter into a plain list so that every card is
        // measured inside the page scroll (a RecyclerView nested in a ScrollView showed one).
        incidentContainer.removeAllViews();
        @SuppressWarnings({"unchecked", "rawtypes"})
        androidx.recyclerview.widget.RecyclerView.Adapter generic = adapter;
        for (int i = 0; i < shown.size(); i++) {
            androidx.recyclerview.widget.RecyclerView.ViewHolder holder =
                    generic.createViewHolder(incidentContainer, 0);
            generic.bindViewHolder(holder, i);
            incidentContainer.addView(holder.itemView);
        }
        listEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String formatDuration(long millis) {
        long hours = Math.max(0, millis) / HOUR;
        if (hours < 48) return getString(R.string.stats_hours, hours);
        return getString(R.string.stats_days, hours / 24);
    }
}
