package com.example.baocaosuco.integration.ui;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

/**
 * Hours allowed per priority, read from the source of truth ({@link IncidentSnapshot} derives
 * dueAt from createdAt + its SLA table). A throwaway snapshot created at time 0 exposes the
 * duration, so the numbers are not repeated anywhere else.
 */
public final class SlaHours {
    private static final long HOUR_MILLIS = 60L * 60 * 1000;

    private SlaHours() { }

    /** Hours for "URGENT", "NORMAL" or "LOW"; -1 for an unknown priority. */
    public static int forPriority(String priority) {
        try {
            IncidentSnapshot sample = new IncidentSnapshot("sla", "sla",
                    new NewIncidentInput("sla", "sla", "sla", priority), IncidentStatus.NEW, null,
                    0, 0, 0, "sla");
            return (int) (sample.getDueAtMillis() / HOUR_MILLIS);
        } catch (IllegalArgumentException unknownPriority) {
            return -1;
        }
    }
}
