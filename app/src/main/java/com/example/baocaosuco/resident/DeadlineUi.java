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
import com.example.baocaosuco.logic.IncidentStatus;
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
        pill.setText(label(context, incident, now));
        switch (TrackedIncidents.urgencyOf(incident.getDueAtMillis(), now)) {
            case OVERDUE: com.example.baocaosuco.integration.ui.DTag.apply(pill,
                    com.example.baocaosuco.integration.ui.DTag.Tone.DANGER); break;
            case SOON: com.example.baocaosuco.integration.ui.DTag.apply(pill,
                    com.example.baocaosuco.integration.ui.DTag.Tone.WARN); break;
            default: com.example.baocaosuco.integration.ui.DTag.apply(pill,
                    com.example.baocaosuco.integration.ui.DTag.Tone.OK); break;
        }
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

    /**
     * Hướng D 4-step progress: an outlined bar and the labels Đã gửi / Phân công / Xử lý / Xong.
     * The step comes from the existing status (Mới 1, Đã phân công 2, Đang xử lý 3, Hoàn tất and
     * Đã đóng 4); the words carry the meaning, the bar only shows it.
     */
    public static View progressSteps(Context context, IncidentStatus status) {
        int step = Math.min(4, Math.max(1, TrackedIncidents.stepOf(status)));
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setContentDescription(context.getString(R.string.d_step_description, step));
        com.example.baocaosuco.integration.ui.ShareBarView bar =
                new com.example.baocaosuco.integration.ui.ShareBarView(context);
        bar.setShare(step / 4f, ContextCompat.getColor(context, R.color.d_brand));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.topMargin = dp(context, 8);
        box.addView(bar, barParams);
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        int[] names = {R.string.d_step_sent, R.string.d_step_assigned, R.string.d_step_progress,
                R.string.d_step_done};
        int[] gravity = {Gravity.START, Gravity.CENTER_HORIZONTAL, Gravity.CENTER_HORIZONTAL, Gravity.END};
        for (int i = 0; i < names.length; i++) {
            TextView label = new TextView(context);
            label.setText(names[i]);
            label.setGravity(gravity[i]);
            label.setMaxLines(1);
            // Large text: the label shrinks to its quarter of the bar instead of being cut.
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    label, 7, 10, 1, TypedValue.COMPLEX_UNIT_SP);
            label.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context,
                    R.font.be_vietnam_pro_extrabold));
            label.setTextColor(ContextCompat.getColor(context,
                    i < step ? R.color.d_ink : R.color.d_muted));
            labels.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(context, 5);
        box.addView(labels, labelParams);
        return box;
    }
}
