package com.example.baocaosuco.integration.ui;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.logic.IncidentStatus;
import com.example.baocaosuco.manager.ManagerIncidentCoordinator;

import java.util.List;

/**
 * Small counts for the account screen, taken from the incidents already loaded. They are not
 * global totals. Overdue reuses {@link ManagerIncidentCoordinator#isOverdue}, so incidents that
 * are Hoàn tất or Đã đóng never count. Pure Java.
 */
public final class AccountSummary {
    private final int reported;
    private final int unassigned;
    private final int inProgress;
    private final int awaitingConfirmation;
    private final int closed;
    private final int open;
    private final int overdue;

    private AccountSummary(int[] c) {
        reported = c[0]; unassigned = c[1]; inProgress = c[2]; awaitingConfirmation = c[3];
        closed = c[4]; open = c[5]; overdue = c[6];
    }

    public static AccountSummary count(List<IncidentSnapshot> rows, long nowMillis) {
        int[] c = new int[7];
        if (rows != null) {
            for (IncidentSnapshot row : rows) {
                if (row == null) continue;
                c[0]++;
                IncidentStatus status = row.getStatus();
                if (status == IncidentStatus.NEW) c[1]++;
                if (status == IncidentStatus.ASSIGNED || status == IncidentStatus.IN_PROGRESS) c[2]++;
                if (status == IncidentStatus.COMPLETED) c[3]++;
                if (status == IncidentStatus.CLOSED) c[4]++;
                if (status != IncidentStatus.CLOSED) c[5]++;
                if (ManagerIncidentCoordinator.isOverdue(row, nowMillis)) c[6]++;
            }
        }
        return new AccountSummary(c);
    }

    /** Resident: every incident reported. */
    public int reported() { return reported; }
    /** Manager: incidents still in Mới (nobody assigned). */
    public int unassigned() { return unassigned; }
    /** Resident: Đã phân công + Đang xử lý. */
    public int inProgress() { return inProgress; }
    /** Resident: Hoàn tất, waiting for the resident to confirm or reject. */
    public int awaitingConfirmation() { return awaitingConfirmation; }
    public int closed() { return closed; }
    /** Manager: everything not yet Đã đóng. */
    public int open() { return open; }
    public int overdue() { return overdue; }
}
