package com.example.baocaosuco.resident;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;

/**
 * "Theo dõi sự cố": the resident's own Mới / Đã phân công / Đang xử lý incidents, overdue first.
 * Read-only: tapping a card opens the existing {@link ResidentDetailActivity}. The cards are the
 * shared {@link IncidentAdapter} cards, unchanged; the countdown and the step bar sit in views
 * built here, above each card. Nothing about the incidents is kept outside this fragment.
 */
public class ResidentTrackingFragment extends Fragment {
    private IncidentListUi.PageLoader pages;
    private IncidentAdapter adapter;
    private View progress;
    private TextView status;
    private TextView state;
    private View retry;
    private View more;
    private LinearLayout list;
    private View empty;
    private TextView summary;
    private View chips;
    private boolean overdueOnly;
    private List<IncidentSnapshot> lastRows = java.util.Collections.emptyList();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_resident_tracking, container, false);
        progress = view.findViewById(R.id.tracking_progress);
        status = view.findViewById(R.id.tv_tracking_status);
        state = view.findViewById(R.id.tv_tracking_state);
        retry = view.findViewById(R.id.btn_tracking_retry);
        more = view.findViewById(R.id.btn_tracking_more);
        list = view.findViewById(R.id.tracking_list_container);
        empty = view.findViewById(R.id.tracking_empty);
        summary = view.findViewById(R.id.tv_tracking_summary);
        chips = view.findViewById(R.id.chip_group_tracking);
        view.findViewById(R.id.chip_tracking_all).setOnClickListener(v -> setFilter(false));
        view.findViewById(R.id.chip_tracking_overdue).setOnClickListener(v -> setFilter(true));

        adapter = new IncidentAdapter(false, incident -> {
            Intent intent = new Intent(requireContext(), ResidentDetailActivity.class);
            intent.putExtra("incident_id", incident.getId());
            startActivity(intent);
        });
        pages = new IncidentListUi.PageLoader(new FirebaseIncidentRepository().residentPages(),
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
        view.findViewById(R.id.btn_tracking_refresh).setOnClickListener(v -> {
            if (pages != null) pages.restart();
        });
        retry.setOnClickListener(v -> pages.restart());
        more.setOnClickListener(v -> pages.openMoreOrStop());
        view.findViewById(R.id.btn_tracking_report_new).setOnClickListener(v -> {
            if (getActivity() instanceof ResidentMainActivity) {
                ((ResidentMainActivity) getActivity()).switchToCreateIncident();
            }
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

    private void setFilter(boolean onlyOverdue) {
        if (overdueOnly == onlyOverdue) return;
        overdueOnly = onlyOverdue;
        if (pages != null) bind(lastRows, false);
    }

    private void showLoadingOnly() {
        list.removeAllViews();
        summary.setVisibility(View.GONE);
        chips.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) { showLoadingOnly(); return; }
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        status.setText(rows.isEmpty() ? "" : getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
        bind(rows, loading);
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        if (rows.isEmpty()) {
            list.removeAllViews();
            summary.setVisibility(View.GONE);
            chips.setVisibility(View.GONE);
            empty.setVisibility(View.GONE);
            status.setText("");
            state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
            state.setVisibility(View.VISIBLE);
            return;
        }
        state.setVisibility(View.GONE);
        status.setText(getString(R.string.stats_loaded_partial, rows.size()));
        bind(rows, false);
    }

    private void bind(List<IncidentSnapshot> rows, boolean loading) {
        lastRows = rows;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        long now = System.currentTimeMillis();
        List<IncidentSnapshot> all = TrackedIncidents.select(rows,
                user == null ? null : user.getUid(), now);
        int overdueCount = TrackedIncidents.overdueCount(all, now);
        List<IncidentSnapshot> tracked = TrackedIncidents.filter(all, overdueOnly, now);

        summary.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        chips.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        summary.setText(getString(R.string.tracking_summary, all.size(), overdueCount));

        list.removeAllViews();
        empty.setVisibility(all.isEmpty() && !loading ? View.VISIBLE : View.GONE);
        if (!all.isEmpty() && tracked.isEmpty() && !loading) {
            list.addView(plainText(getString(R.string.tracking_filter_empty)));
        }
        adapter.setItems(tracked);
        @SuppressWarnings({"unchecked", "rawtypes"})
        RecyclerView.Adapter generic = adapter;
        for (int i = 0; i < tracked.size(); i++) {
            IncidentSnapshot incident = tracked.get(i);
            RecyclerView.ViewHolder holder = generic.createViewHolder(list, 0);
            generic.bindViewHolder(holder, i);

            // One joined block: deadline pill, step bar and the unchanged incident card.
            com.google.android.material.card.MaterialCardView block =
                    new com.google.android.material.card.MaterialCardView(requireContext());
            block.setRadius(getResources().getDimension(R.dimen.radius_l));
            block.setCardElevation(dp(2));
            block.setStrokeWidth(dp(1));
            block.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.f7_card_stroke));
            block.setCardBackgroundColor(onSurfaceColor(com.google.android.material.R.attr.colorSurface));
            LinearLayout.LayoutParams blockParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blockParams.bottomMargin = dp(12);
            block.setLayoutParams(blockParams);

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), 0);

            LinearLayout top = new LinearLayout(requireContext());
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(android.view.Gravity.CENTER_VERTICAL);
            top.setPadding(dp(8), dp(4), dp(8), dp(4));
            top.addView(pill(incident, now));
            // The person in charge is already shown by the card itself.
            row.addView(top);
            row.addView(stepTracker(TrackedIncidents.stepOf(incident.getStatus())));

            // The card keeps its content and click; only its own frame and badge go, because the
            // block draws the frame and the pill already says "Quá hạn".
            if (holder.itemView instanceof com.google.android.material.card.MaterialCardView) {
                com.google.android.material.card.MaterialCardView card =
                        (com.google.android.material.card.MaterialCardView) holder.itemView;
                card.setStrokeWidth(0);
                card.setCardElevation(0f);
                card.setCardBackgroundColor(android.graphics.Color.TRANSPARENT);
            }
            View overdueBadge = holder.itemView.findViewById(R.id.tv_overdue_badge);
            if (overdueBadge != null) overdueBadge.setVisibility(View.GONE);
            ViewGroup.LayoutParams own = holder.itemView.getLayoutParams();
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (own instanceof ViewGroup.MarginLayoutParams) cardParams.bottomMargin = 0;
            row.addView(holder.itemView, cardParams);
            block.addView(row);
            list.addView(block);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int onSurfaceVariant() {
        android.util.TypedValue value = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOnSurfaceVariant, value, true);
        return value.data;
    }

    private int onSurfaceColor(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private TextView plainText(String text) {
        TextView view = new TextView(requireContext());
        view.setText(text);
        view.setGravity(android.view.Gravity.CENTER);
        view.setPadding(0, dp(24), 0, dp(24));
        view.setTextSize(15);
        view.setTextColor(onSurfaceVariant());
        return view;
    }

    /** Coloured pill; the words carry the meaning, the colour only helps. */
    private TextView pill(IncidentSnapshot incident, long now) {
        TrackedIncidents.Urgency urgency = TrackedIncidents.urgencyOf(incident.getDueAtMillis(), now);
        int fg;
        int bg;
        switch (urgency) {
            case OVERDUE: fg = R.color.f7_warning; bg = R.color.f7_new_bg; break;
            case SOON: fg = R.color.f7_progress_fg; bg = R.color.f7_progress_bg; break;
            default: fg = R.color.f7_completed_fg; bg = R.color.f7_completed_bg; break;
        }
        TextView pill = new TextView(requireContext());
        pill.setText(countdownText(incident, now));
        pill.setTextSize(13);
        pill.setTypeface(pill.getTypeface(), android.graphics.Typeface.BOLD);
        pill.setTextColor(ContextCompat.getColor(requireContext(), fg));
        pill.setBackgroundResource(R.drawable.bg_tracking_pill);
        pill.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), bg)));
        pill.setPadding(dp(12), dp(6), dp(12), dp(6));
        return pill;
    }

    /** Five dots joined by lines; done steps filled, the current one bigger and bold. */
    private View stepTracker(int step) {
        int[] labels = {R.string.tracking_step_new, R.string.tracking_step_assigned,
                R.string.tracking_step_progress, R.string.tracking_step_done,
                R.string.tracking_step_closed};
        int on = ContextCompat.getColor(requireContext(), R.color.pink_primary);
        int off = ContextCompat.getColor(requireContext(), R.color.f7_outline);
        LinearLayout tracker = new LinearLayout(requireContext());
        tracker.setOrientation(LinearLayout.HORIZONTAL);
        tracker.setPadding(0, dp(4), 0, 0);
        tracker.setContentDescription(getString(R.string.tracking_step_description, step,
                TrackedIncidents.STEPS));
        for (int i = 0; i < TrackedIncidents.STEPS; i++) {
            boolean reached = i < step;
            boolean current = i == step - 1;
            LinearLayout column = new LinearLayout(requireContext());
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            column.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

            LinearLayout line = new LinearLayout(requireContext());
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            View left = new View(requireContext());
            left.setBackgroundColor(i == 0 ? android.graphics.Color.TRANSPARENT
                    : (reached ? on : off));
            line.addView(left, new LinearLayout.LayoutParams(0, dp(2), 1f));
            View dot = new View(requireContext());
            dot.setBackgroundResource(R.drawable.bg_tracking_dot);
            dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(reached ? on : off));
            int size = dp(current ? 18 : 12);
            line.addView(dot, new LinearLayout.LayoutParams(size, size));
            View right = new View(requireContext());
            right.setBackgroundColor(i == TrackedIncidents.STEPS - 1
                    ? android.graphics.Color.TRANSPARENT : (i + 1 < step ? on : off));
            line.addView(right, new LinearLayout.LayoutParams(0, dp(2), 1f));
            column.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(18)));

            TextView label = new TextView(requireContext());
            label.setText(labels[i]);
            label.setTextSize(10.5f);
            label.setGravity(android.view.Gravity.CENTER);
            label.setMaxLines(2);
            label.setPadding(dp(3), 0, dp(3), 0);
            label.setTextColor(current ? on : onSurfaceVariant());
            if (current) label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
            column.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tracker.addView(column, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return tracker;
    }

    private String countdownText(IncidentSnapshot incident, long now) {
        long due = incident.getDueAtMillis();
        int amount = TrackedIncidents.amountOf(due, now);
        switch (TrackedIncidents.kindOf(due, now)) {
            case LEFT_UNDER_HOUR: return getString(R.string.tracking_left_under_hour);
            case LEFT_HOURS: return getString(R.string.tracking_left_hours, amount);
            case LEFT_DAYS: return getString(R.string.tracking_left_days, amount);
            case OVERDUE_JUST: return getString(R.string.tracking_overdue_just);
            case OVERDUE_HOURS: return getString(R.string.tracking_overdue_hours, amount);
            default: return getString(R.string.tracking_overdue_days, amount);
        }
    }
}
