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
import java.util.Collections;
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
    private View more;
    private TextView listEmpty;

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
        more = findViewById(R.id.btn_handler_more);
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
        retry.setOnClickListener(v -> pages.openMoreOrStop());
        more.setOnClickListener(v -> pages.openMoreOrStop());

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
        hideHandler();
        progress.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) {
            showLoadingOnly();
            return;
        }
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        long now = System.currentTimeMillis();
        HandlerDirectory.Handler handler = HandlerDirectory.find(HandlerDirectory.build(rows, now), key);
        status.setText(getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
        if (handler == null) {
            hideHandler();
            int message = missingHandlerMessage(hasMore, loading);
            state.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
            if (message != 0) state.setText(message);
            return;
        }
        state.setVisibility(View.GONE);
        status.append(" · " + getString(R.string.stats_updated_at,
                new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now))));
        bind(handler, HandlerDirectory.incidentsOf(rows, key));
    }

    static int missingHandlerMessage(boolean hasMore, boolean loading) {
        if (loading) return 0;
        return hasMore ? R.string.handler_pending_pages : R.string.handler_not_found;
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
        state.setVisibility(View.VISIBLE);

        // PageLoader drops its cursor and rows on access errors; clear the bound cards too.
        if (error == IncidentRepository.Error.AUTH_REQUIRED
                || error == IncidentRepository.Error.PERMISSION_DENIED) {
            hideHandler();
            status.setText("");
            return;
        }
        status.setText(rows.isEmpty() ? "" : getString(R.string.stats_loaded_partial, rows.size()));
        HandlerDirectory.Handler handler = HandlerDirectory.find(
                HandlerDirectory.build(rows, System.currentTimeMillis()), key);
        if (handler == null) hideHandler();
        else bind(handler, HandlerDirectory.incidentsOf(rows, key));
    }

    private void hideHandler() {
        mine = Collections.emptyList();
        adapter.setItems(mine);
        incidentContainer.removeAllViews();
        LinearLayout statusRows = findViewById(R.id.handler_status_container);
        statusRows.removeAllViews();
        content.setVisibility(View.GONE);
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
        addShareRow(container, R.string.stats_status_new, handler.created(), handler.total(), R.color.d_info);
        addShareRow(container, R.string.stats_status_assigned, handler.assigned(), handler.total(),
                R.color.d_info);
        addShareRow(container, R.string.stats_status_in_progress, handler.inProgress(), handler.total(),
                R.color.d_warn);
        addShareRow(container, R.string.stats_status_completed, handler.completed(), handler.total(),
                R.color.d_ok);
        addShareRow(container, R.string.stats_status_closed, handler.closed(), handler.total(),
                R.color.d_ok);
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
