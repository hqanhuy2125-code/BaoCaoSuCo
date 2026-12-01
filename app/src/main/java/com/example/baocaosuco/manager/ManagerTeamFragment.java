package com.example.baocaosuco.manager;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.example.baocaosuco.integration.ui.StackedBarView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * "Đội xử lý": handlers inferred from the free-text assignee of the incidents already loaded
 * through the same pager as the list. Read-only; no query of its own.
 */
public class ManagerTeamFragment extends Fragment {
    private IncidentListUi.PageLoader pages;
    private List<IncidentSnapshot> rows = java.util.Collections.emptyList();
    private View content;
    private View progress;
    private TextView status;
    private TextView updated;
    private TextView state;
    private View retry;
    private View more;
    private TextView summary;
    private View viewUnassigned;
    private EditText search;
    private LinearLayout list;
    private TextView empty;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_manager_team, container, false);
        content = view.findViewById(R.id.team_content);
        progress = view.findViewById(R.id.team_progress);
        status = view.findViewById(R.id.tv_team_status);
        updated = view.findViewById(R.id.tv_team_updated);
        state = view.findViewById(R.id.tv_team_state);
        retry = view.findViewById(R.id.btn_team_retry);
        more = view.findViewById(R.id.btn_team_more);
        summary = view.findViewById(R.id.tv_team_summary);
        viewUnassigned = view.findViewById(R.id.btn_team_view_unassigned);
        search = view.findViewById(R.id.et_team_search);
        list = view.findViewById(R.id.team_list_container);
        empty = view.findViewById(R.id.tv_team_empty);

        pages = new IncidentListUi.PageLoader(new FirebaseIncidentRepository().managerPages(),
                new IncidentListUi.PageLoader.Listener() {
                    @Override public void onPage(List<IncidentSnapshot> loaded, boolean hasMore,
                                                 boolean loading) {
                        showPage(loaded, hasMore, loading);
                    }

                    @Override public void onError(List<IncidentSnapshot> loaded,
                                                  IncidentRepository.Error error) {
                        showError(loaded, error);
                    }
                });
        view.findViewById(R.id.btn_team_refresh).setOnClickListener(v -> {
            if (pages != null) pages.restart();
        });
        retry.setOnClickListener(v -> pages.restart());
        more.setOnClickListener(v -> pages.openMoreOrStop());
        viewUnassigned.setOnClickListener(v -> {
            if (getActivity() instanceof ManagerMainActivity) {
                ((ManagerMainActivity) getActivity()).openIncidents(R.id.chip_mgr_pending);
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                render();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        showLoadingOnly();
        return view;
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

    private void showPage(List<IncidentSnapshot> loaded, boolean hasMore, boolean loading) {
        rows = loaded;
        if (loaded.isEmpty()) {
            if (loading) { showLoadingOnly(); return; }
            content.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            more.setVisibility(View.GONE);
            status.setText("");
            updated.setText("");
            state.setText(R.string.team_empty);
            state.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        status.setText(getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, loaded.size()));
        render();
    }

    private void showError(List<IncidentSnapshot> loaded, IncidentRepository.Error error) {
        rows = loaded;
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        if (loaded.isEmpty()) {
            content.setVisibility(View.GONE);
            status.setText("");
            updated.setText("");
            state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
            state.setVisibility(View.VISIBLE);
            return;
        }
        state.setVisibility(View.GONE);
        status.setText(getString(R.string.stats_loaded_partial, loaded.size()));
        render();
    }

    private void render() {
        if (rows.isEmpty() || list == null) return;
        long now = System.currentTimeMillis();
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, now);
        feedSuggestions(handlers);
        int unassigned = HandlerDirectory.unassignedCount(rows);
        summary.setText(getString(R.string.team_summary, handlers.size(), unassigned));
        viewUnassigned.setVisibility(unassigned > 0 ? View.VISIBLE : View.GONE);
        updated.setText(getString(R.string.stats_updated_at,
                new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now))));

        List<HandlerDirectory.Handler> shown = HandlerDirectory.filter(handlers,
                search.getText() == null ? "" : search.getText().toString());
        list.removeAllViews();
        for (HandlerDirectory.Handler handler : shown) list.addView(rowFor(handler));
        if (shown.isEmpty()) {
            empty.setText(handlers.isEmpty() ? R.string.team_empty : R.string.team_no_match);
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
        content.setVisibility(View.VISIBLE);
    }

    private void feedSuggestions(List<HandlerDirectory.Handler> handlers) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        HandlerSuggestionStore.shared().update(user == null ? null : user.getUid(), handlers);
    }

    private View rowFor(HandlerDirectory.Handler handler) {
        View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_handler_row, list, false);
        ((TextView) row.findViewById(R.id.tv_handler_initial)).setText(initialOf(handler.displayName()));
        ((TextView) row.findViewById(R.id.tv_handler_name)).setText(handler.displayName());
        ((TextView) row.findViewById(R.id.tv_handler_holding))
                .setText(getString(R.string.team_holding, handler.holding()));
        TextView badge = row.findViewById(R.id.tv_handler_overdue);
        if (handler.overdue() > 0) {
            badge.setText(getString(R.string.team_overdue_badge, handler.overdue()));
            badge.setVisibility(View.VISIBLE);
        }
        StackedBarView bar = row.findViewById(R.id.bar_handler_status);
        bar.setSegments(statusCounts(handler), statusColors());
        // A bar made only of closed incidents would suggest work in hand: hide it at "Đang giữ 0".
        bar.setVisibility(handler.holding() > 0 ? View.VISIBLE : View.GONE);
        ((TextView) row.findViewById(R.id.tv_handler_statuses)).setText(getString(
                R.string.team_row_statuses, handler.created(), handler.assigned(), handler.inProgress(),
                handler.completed(), handler.closed()));
        row.setContentDescription(getString(R.string.team_row_description, handler.displayName(),
                handler.holding(), handler.overdue()));
        row.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), ManagerHandlerActivity.class);
            intent.putExtra(ManagerHandlerActivity.EXTRA_KEY, handler.key());
            startActivity(intent);
        });
        return row;
    }

    static int[] statusCounts(HandlerDirectory.Handler handler) {
        return new int[]{handler.created(), handler.assigned(), handler.inProgress(),
                handler.completed(), handler.closed()};
    }

    int[] statusColors() {
        return new int[]{
                ContextCompat.getColor(requireContext(), R.color.f7_new_fg),
                ContextCompat.getColor(requireContext(), R.color.f7_assigned_fg),
                ContextCompat.getColor(requireContext(), R.color.f7_progress_fg),
                ContextCompat.getColor(requireContext(), R.color.f7_completed_fg),
                ContextCompat.getColor(requireContext(), R.color.f7_closed_fg)};
    }

    static String initialOf(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String trimmed = name.trim();
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }
}
