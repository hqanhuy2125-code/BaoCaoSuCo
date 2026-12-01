package com.example.baocaosuco.resident;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.manager.ManagerIncidentCoordinator;

import com.example.baocaosuco.integration.ui.IncidentUiText;
import java.util.ArrayList;
import java.util.List;

public class IncidentAdapter extends RecyclerView.Adapter<IncidentAdapter.ViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(IncidentSnapshot incident);
    }

    private final List<IncidentSnapshot> items = new ArrayList<>();
    private final OnItemClickListener listener;
    private final boolean isManager;

    public IncidentAdapter(boolean isManager, OnItemClickListener listener) {
        this.isManager = isManager;
        this.listener = listener;
    }

    public void setItems(List<IncidentSnapshot> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(isManager ? R.layout.item_incident_manager : R.layout.item_incident, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        IncidentSnapshot item = items.get(position);
        holder.bind(item, isManager, listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvPriorityBadge;
        private final TextView tvOverdueBadge;
        private final TextView tvDeadlinePill;
        private final TextView tvStatusBadge;
        private final TextView tvTitle;
        private final TextView tvLocation;
        private final TextView tvTimestamp;
        private final TextView tvHandler;
        private final android.widget.ImageView ivStatusIcon;
        private final android.widget.Button btnAction;
        private final android.widget.LinearLayout progressBox;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvPriorityBadge = itemView.findViewById(R.id.tv_priority_badge);
            tvOverdueBadge = itemView.findViewById(R.id.tv_overdue_badge);
            tvDeadlinePill = itemView.findViewById(R.id.tv_deadline_pill);
            tvStatusBadge = itemView.findViewById(R.id.tv_status_badge);
            tvTitle = itemView.findViewById(R.id.tv_title);
            tvLocation = itemView.findViewById(R.id.tv_location);
            tvTimestamp = itemView.findViewById(R.id.tv_timestamp);
            tvHandler = itemView.findViewById(R.id.tv_handler);
            ivStatusIcon = itemView.findViewById(R.id.iv_status_icon);
            btnAction = itemView.findViewById(R.id.btn_incident_action);
            progressBox = itemView.findViewById(R.id.layout_card_progress);
        }

        public void bind(IncidentSnapshot item, boolean isManager, OnItemClickListener listener) {
            tvTitle.setText(item.getTitle());
            tvLocation.setText(item.getLocation() != null ? item.getLocation() : "");

            String priority = item.getPriority();
            tvPriorityBadge.setText(IncidentUiText.priority(priority));
            IncidentUiText.applyPriorityBadge(tvPriorityBadge, priority);

            tvStatusBadge.setText(IncidentUiText.status(item.getStatus()));
            IncidentUiText.applyStatusBadge(tvStatusBadge, item.getStatus());

            long now = System.currentTimeMillis();
            boolean overdue = ManagerIncidentCoordinator.isOverdue(item, now);
            // Open incidents show the coloured deadline pill instead of the plain "Quá hạn" badge.
            boolean pill = DeadlineUi.shows(item);
            if (pill) DeadlineUi.applyPill(tvDeadlinePill, item, now);
            tvDeadlinePill.setVisibility(pill ? View.VISIBLE : View.GONE);
            if (overdue && !pill) {
                tvOverdueBadge.setVisibility(View.VISIBLE);
            } else {
                tvOverdueBadge.setVisibility(View.GONE);
            }

            if (isManager) {
                tvTimestamp.setText("Hạn xử lý: " + IncidentUiText.time(item.getDueAtMillis()));
            } else {
                tvTimestamp.setText("Đã gửi: " + IncidentUiText.time(item.getCreatedAtMillis()));
            }

            String handler = item.getAssignedTo();
            boolean hasHandler = handler != null && !handler.trim().isEmpty();
            if (hasHandler) {
                tvHandler.setText("Phụ trách: " + handler);
                tvHandler.setVisibility(View.VISIBLE);
            } else if (isManager && item.getStatus() == com.example.baocaosuco.logic.IncidentStatus.NEW) {
                tvHandler.setText(R.string.manager_card_unassigned);
                tvHandler.setVisibility(View.VISIBLE);
            } else {
                tvHandler.setVisibility(View.GONE);
            }

            bindExtras(item, isManager, overdue || pill && TrackedIncidents.urgencyOf(
                    item.getDueAtMillis(), now) == TrackedIncidents.Urgency.OVERDUE, listener);

            com.example.baocaosuco.integration.ui.UiMotion.press(itemView, false);
            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemClick(item);
                }
            });
        }

        /** Status icon; the manager card also gets an action button, the resident card the 4-step progress. */
        private void bindExtras(IncidentSnapshot item, boolean manager, boolean late, OnItemClickListener listener) {
            com.example.baocaosuco.logic.IncidentStatus status = item.getStatus();
            com.example.baocaosuco.integration.ui.DTag.Tone tone;
            int icon;
            int label;
            switch (status) {
                case COMPLETED:
                case CLOSED:
                    tone = com.example.baocaosuco.integration.ui.DTag.Tone.OK; icon = R.drawable.ic_check_circle;
                    label = R.string.manager_action_view; break;
                case IN_PROGRESS:
                    tone = com.example.baocaosuco.integration.ui.DTag.Tone.WARN; icon = R.drawable.ic_wrench;
                    label = R.string.manager_action_update; break;
                case ASSIGNED:
                    tone = com.example.baocaosuco.integration.ui.DTag.Tone.INFO; icon = R.drawable.ic_person;
                    label = R.string.manager_action_update; break;
                default:
                    tone = com.example.baocaosuco.integration.ui.DTag.Tone.INFO; icon = R.drawable.ic_incident;
                    label = R.string.manager_action_assign;
            }
            if (late && status != com.example.baocaosuco.logic.IncidentStatus.COMPLETED
                    && status != com.example.baocaosuco.logic.IncidentStatus.CLOSED) {
                tone = com.example.baocaosuco.integration.ui.DTag.Tone.DANGER; icon = R.drawable.ic_urgent;
            }
            com.example.baocaosuco.integration.ui.DTag.circle(ivStatusIcon, icon, tone);
            if (btnAction != null) {
                btnAction.setText(label);
                btnAction.setOnClickListener(v -> { if (listener != null) listener.onItemClick(item); });
            }
            if (progressBox != null) {
                progressBox.removeAllViews();
                progressBox.addView(DeadlineUi.progressSteps(progressBox.getContext(), status));
            }
        }
    }
}
