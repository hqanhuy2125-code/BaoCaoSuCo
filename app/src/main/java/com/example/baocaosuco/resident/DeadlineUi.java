package com.example.baocaosuco.resident;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;

/**
 * Display helpers shared by the Resident screens: the coloured deadline pill and the five-step
 * bar. The wording and the thresholds come from {@link TrackedIncidents}; nothing is computed here.
 */
public final class DeadlineUi {
    private DeadlineUi() { }

    /** The pill is shown for incidents that are still open (Mới, Đã phân công, Đang xử lý). */
    public static boolean shows(IncidentSnapshot incident) {
        return incident != null && TrackedIncidents.isTracked(incident.getStatus());
    }

    public static String label(Context context, IncidentSnapshot incident, long now) {
        long due = incident.getDueAtMillis();
        int amount = TrackedIncidents.amountOf(due, now);
        switch (TrackedIncidents.kindOf(due, now)) {
            case LEFT_UNDER_HOUR: return context.getString(R.string.tracking_left_under_hour);
            case LEFT_HOURS: return context.getString(R.string.tracking_left_hours, amount);
            case LEFT_DAYS: return context.getString(R.string.tracking_left_days, amount);
            case OVERDUE_JUST: return context.getString(R.string.tracking_overdue_just);
            case OVERDUE_HOURS: return context.getString(R.string.tracking_overdue_hours, amount);
            default: return context.getString(R.string.tracking_overdue_days, amount);
        }
    }

    /** Text and colours of the pill; the words carry the meaning, the colour only helps. */
    public static void applyPill(TextView pill, IncidentSnapshot incident, long now) {
        Context context = pill.getContext();
        int fg;
        int bg;
        switch (TrackedIncidents.urgencyOf(incident.getDueAtMillis(), now)) {
            case OVERDUE: fg = R.color.f7_warning; bg = R.color.f7_new_bg; break;
            case SOON: fg = R.color.f7_progress_fg; bg = R.color.f7_progress_bg; break;
            default: fg = R.color.f7_completed_fg; bg = R.color.f7_completed_bg; break;
        }
        pill.setText(label(context, incident, now));
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(ContextCompat.getColor(context, fg));
        pill.setBackgroundResource(R.drawable.bg_tracking_pill);
        pill.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, bg)));
    }

    public static TextView newPill(Context context, IncidentSnapshot incident, long now) {
        TextView pill = new TextView(context);
        pill.setTextSize(13);
        pill.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        applyPill(pill, incident, now);
        return pill;
    }

    /** Five dots joined by lines; done steps filled, the current one bigger and bold. */
    public static View stepTracker(Context context, int step) {
        int[] labels = {R.string.tracking_step_new, R.string.tracking_step_assigned,
                R.string.tracking_step_progress, R.string.tracking_step_done,
                R.string.tracking_step_closed};
        int on = ContextCompat.getColor(context, R.color.pink_primary);
        int off = ContextCompat.getColor(context, R.color.f7_outline);
        LinearLayout tracker = new LinearLayout(context);
        tracker.setOrientation(LinearLayout.HORIZONTAL);
        tracker.setPadding(0, dp(context, 4), 0, 0);
        tracker.setContentDescription(context.getString(R.string.tracking_step_description, step,
                TrackedIncidents.STEPS));
        for (int i = 0; i < TrackedIncidents.STEPS; i++) {
            boolean reached = i < step;
            boolean current = i == step - 1;
            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

            LinearLayout line = new LinearLayout(context);
            line.setGravity(Gravity.CENTER_VERTICAL);
            View left = new View(context);
            left.setBackgroundColor(i == 0 ? Color.TRANSPARENT : (reached ? on : off));
            line.addView(left, new LinearLayout.LayoutParams(0, dp(context, 2), 1f));
            View dot = new View(context);
            dot.setBackgroundResource(R.drawable.bg_tracking_dot);
            dot.setBackgroundTintList(ColorStateList.valueOf(reached ? on : off));
            int size = dp(context, current ? 18 : 12);
            line.addView(dot, new LinearLayout.LayoutParams(size, size));
            View right = new View(context);
            right.setBackgroundColor(i == TrackedIncidents.STEPS - 1
                    ? Color.TRANSPARENT : (i + 1 < step ? on : off));
            line.addView(right, new LinearLayout.LayoutParams(0, dp(context, 2), 1f));
            column.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 18)));

            TextView label = new TextView(context);
            label.setText(labels[i]);
            label.setTextSize(10.5f);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            label.setPadding(dp(context, 3), 0, dp(context, 3), 0);
            label.setTextColor(current ? on : onSurfaceVariant(context));
            if (current) label.setTypeface(label.getTypeface(), Typeface.BOLD);
            column.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tracker.addView(column, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return tracker;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static int onSurfaceVariant(Context context) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOnSurfaceVariant, value, true);
        return value.data;
    }
}
