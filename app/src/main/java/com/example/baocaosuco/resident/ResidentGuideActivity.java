package com.example.baocaosuco.resident;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.baocaosuco.R;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.example.baocaosuco.integration.ui.SlaHours;

/**
 * Resident-only help screen: the five-step process, the time limit per priority (read from
 * {@link SlaHours}, never typed here) and the frequently asked questions. Read-only; it touches
 * no data and no session.
 */
public class ResidentGuideActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_resident_guide);
        IncidentUiText.applyInsets(this, findViewById(R.id.main));
        findViewById(R.id.btn_guide_back).setOnClickListener(
                v -> getOnBackPressedDispatcher().onBackPressed());

        LayoutInflater inflater = LayoutInflater.from(this);
        LinearLayout steps = findViewById(R.id.acc_workflow_container);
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

        LinearLayout sla = findViewById(R.id.acc_sla_container);
        addSla(sla, R.string.stats_priority_urgent, "URGENT");
        addSla(sla, R.string.stats_priority_normal, "NORMAL");
        addSla(sla, R.string.stats_priority_low, "LOW");

        LinearLayout faq = findViewById(R.id.acc_faq_container);
        addFaq(inflater, faq, R.string.faq_q1, getString(R.string.faq_a1,
                SlaHours.forPriority("URGENT"), SlaHours.forPriority("NORMAL"),
                SlaHours.forPriority("LOW")));
        addFaq(inflater, faq, R.string.faq_q2, getString(R.string.faq_a2));
        addFaq(inflater, faq, R.string.faq_q3, getString(R.string.faq_a3));
        addFaq(inflater, faq, R.string.faq_q4, getString(R.string.faq_a4));
    }

    private void addStep(LayoutInflater inflater, LinearLayout parent, int number, int titleRes,
                         int bodyRes, int actorRes) {
        View step = inflater.inflate(R.layout.item_account_step_resident, parent, false);
        ((TextView) step.findViewById(R.id.tv_step_number)).setText(String.valueOf(number));
        if (number == 5) step.findViewById(R.id.step_connector).setVisibility(View.INVISIBLE);
        ((TextView) step.findViewById(R.id.tv_step_title)).setText(titleRes);
        ((TextView) step.findViewById(R.id.tv_step_body)).setText(bodyRes);
        ((TextView) step.findViewById(R.id.tv_step_role)).setText(
                getString(R.string.account_step_role, getString(actorRes)));
        parent.addView(step);
    }

    private void addSla(LinearLayout parent, int labelRes, String priority) {
        TextView line = new TextView(this);
        line.setText(getString(R.string.account_sla_line, getString(labelRes),
                SlaHours.forPriority(priority)));
        line.setTextSize(13);
        line.setMinHeight(Math.round(32 * getResources().getDisplayMetrics().density));
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.setTextColor(ContextCompat.getColor(this, R.color.f7_nav_active));
        parent.addView(line);
    }

    private void addFaq(LayoutInflater inflater, LinearLayout parent, int questionRes, String answer) {
        View item = inflater.inflate(R.layout.item_account_faq, parent, false);
        View row = item.findViewById(R.id.faq_question_row);
        TextView question = item.findViewById(R.id.tv_faq_question);
        TextView body = item.findViewById(R.id.tv_faq_answer);
        View chevron = item.findViewById(R.id.iv_faq_chevron);
        question.setText(questionRes);
        body.setText(answer);
        androidx.core.view.ViewCompat.setStateDescription(row, getString(R.string.faq_collapsed));
        row.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            chevron.setRotation(open ? 180f : 0f);
            androidx.core.view.ViewCompat.setStateDescription(row, getString(
                    open ? R.string.faq_expanded : R.string.faq_collapsed));
        });
        parent.addView(item);
    }
}
