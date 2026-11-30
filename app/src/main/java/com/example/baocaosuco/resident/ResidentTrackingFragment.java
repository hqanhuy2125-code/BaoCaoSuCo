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
    private View skeleton;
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
        skeleton = view.findViewById(R.id.tracking_skeleton);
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
        progress.setVisibility(View.GONE);
        skeleton.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) { showLoadingOnly(); return; }
        skeleton.setVisibility(View.GONE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        status.setText(rows.isEmpty() ? "" : getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
        bind(rows, loading);
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        skeleton.setVisibility(View.GONE);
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
            View cardPill = holder.itemView.findViewById(R.id.tv_deadline_pill);
            if (cardPill != null) cardPill.setVisibility(View.GONE);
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

    private TextView pill(IncidentSnapshot incident, long now) {
        return DeadlineUi.newPill(requireContext(), incident, now);
    }

    private View stepTracker(int step) {
        return DeadlineUi.stepTracker(requireContext(), step);
    }
}
