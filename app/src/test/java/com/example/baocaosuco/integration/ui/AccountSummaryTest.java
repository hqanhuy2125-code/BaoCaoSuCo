package com.example.baocaosuco.integration.ui;

import static org.junit.Assert.assertEquals;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AccountSummaryTest {
    private static final long HOUR = 60L * 60 * 1000;
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String priority, IncidentStatus status) {
        return new IncidentSnapshot(id, "resident",
                new NewIncidentInput("Title", "Description", "Room A", priority), status,
                status == IncidentStatus.NEW ? null : "Team A", CREATED, CREATED + 1,
                status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    @Test public void emptyAndNullCountZero() {
        for (AccountSummary s : new AccountSummary[]{
                AccountSummary.count(Collections.emptyList(), CREATED),
                AccountSummary.count(null, CREATED)}) {
            assertEquals(0, s.reported());
            assertEquals(0, s.open());
            assertEquals(0, s.overdue());
            assertEquals(0, s.unassigned());
            assertEquals(0, s.inProgress());
            assertEquals(0, s.awaitingConfirmation());
            assertEquals(0, s.closed());
        }
    }

    @Test public void countsEachStatusForBothRoles() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("n1", "NORMAL", IncidentStatus.NEW));
        rows.add(item("n2", "NORMAL", IncidentStatus.NEW));
        rows.add(item("a", "NORMAL", IncidentStatus.ASSIGNED));
        rows.add(item("p", "NORMAL", IncidentStatus.IN_PROGRESS));
        rows.add(item("c1", "NORMAL", IncidentStatus.COMPLETED));
        rows.add(item("c2", "NORMAL", IncidentStatus.COMPLETED));
        rows.add(item("c3", "NORMAL", IncidentStatus.COMPLETED));
        rows.add(item("x", "NORMAL", IncidentStatus.CLOSED));

        AccountSummary s = AccountSummary.count(rows, CREATED);
        assertEquals(8, s.reported());
        assertEquals(2, s.unassigned());
        assertEquals(2, s.inProgress());            // Đã phân công + Đang xử lý
        assertEquals(3, s.awaitingConfirmation());  // Hoàn tất
        assertEquals(1, s.closed());
        assertEquals(7, s.open());                  // everything except Đã đóng
        assertEquals(8, s.unassigned() + s.inProgress() + s.awaitingConfirmation() + s.closed());
    }

    @Test public void overdueFollowsPriorityAndIgnoresFinishedWork() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("urgent", "URGENT", IncidentStatus.ASSIGNED));
        rows.add(item("normal", "NORMAL", IncidentStatus.NEW));
        rows.add(item("low", "LOW", IncidentStatus.IN_PROGRESS));
        rows.add(item("done", "URGENT", IncidentStatus.COMPLETED));
        rows.add(item("closed", "URGENT", IncidentStatus.CLOSED));

        assertEquals(0, AccountSummary.count(rows, CREATED + 3 * HOUR).overdue());
        assertEquals(1, AccountSummary.count(rows, CREATED + 5 * HOUR).overdue());     // 4h
        assertEquals(2, AccountSummary.count(rows, CREATED + 73 * HOUR).overdue());    // 72h
        assertEquals(3, AccountSummary.count(rows, CREATED + 169 * HOUR).overdue());   // 168h
        // Hoàn tất and Đã đóng stay out of the count however late it is.
        assertEquals(3, AccountSummary.count(rows, CREATED + 1000 * HOUR).overdue());
    }
}
