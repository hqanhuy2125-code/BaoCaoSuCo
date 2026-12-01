package com.example.baocaosuco.resident;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.ScriptedIncidentPages;
import com.example.baocaosuco.integration.ui.ScriptedIncidentPages.Cursor;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.util.List;

import static com.example.baocaosuco.integration.ui.ScriptedIncidentPages.incident;
import static org.junit.Assert.*;

public class ResidentPendingPagingTest {
    @Test public void completeLoadKeepsAllOwnNotificationsAndCountsOnlyConfirmations() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        f.reply(null, incident("done", "A", IncidentStatus.COMPLETED, "Handler"),
                incident("open", "A", IncidentStatus.NEW, null));

        List<IncidentSnapshot> visible = PendingConfirmations.notificationRows(f.rows, "A");
        assertEquals(2, visible.size());
        assertEquals("done", visible.get(0).getId());
        assertEquals(1, PendingConfirmations.count(visible, "A"));
        assertEquals(R.string.stats_loaded_note, status(f));
    }

    @Test public void boundedBatchIndicatesMoreRowsInsteadOfAnExhaustedResult() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        assertEquals(R.string.stats_loading_more, status(f));
        Cursor last = null;
        for (int i = 0; i < 10; i++) {
            last = new Cursor();
            f.reply(last, incident("open-" + i, "A", IncidentStatus.NEW, null));
        }

        assertEquals(10, PendingConfirmations.notificationRows(f.rows, "A").size());
        assertEquals(0, PendingConfirmations.count(f.rows, "A"));
        assertEquals(R.string.stats_loaded_more, status(f));
        f.loader.openMoreOrStop();
        assertSame(last, f.requestedCursor);
        assertEquals(R.string.stats_loading_more, status(f));
        f.reply(null);
        assertEquals(R.string.stats_loaded_note, status(f));
    }

    @Test public void laterErrorKeepsRowsAndPartialWarningThroughRetry() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        Cursor next = new Cursor();
        f.reply(next, incident("done", "A", IncidentStatus.COMPLETED, "Handler"));
        f.fail(IncidentRepository.Error.NETWORK);

        assertEquals(R.string.stats_loaded_partial, status(f));
        assertEquals(1, PendingConfirmations.notificationRows(f.rows, "A").size());
        f.loader.openMoreOrStop();
        assertSame(next, f.requestedCursor);
        assertEquals(R.string.stats_loading_more, status(f));
        f.reply(null, incident("second", "A", IncidentStatus.COMPLETED, "Handler"));
        assertEquals(2, PendingConfirmations.count(f.rows, "A"));
        assertEquals(R.string.stats_loaded_note, status(f));
    }

    @Test public void accountSwitchDropsOldRowsAndBadgeAndRejectsLateCallback() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        PendingCountStore badges = new PendingCountStore();
        f.loader.restart();
        f.reply(new Cursor(), incident("a", "A", IncidentStatus.COMPLETED, "Handler"));
        badges.update("A", PendingConfirmations.count(f.rows, "A"));
        assertEquals(1, badges.countFor("A"));
        assertTrue(PendingConfirmations.notificationRows(f.rows, "B").isEmpty());
        assertEquals(0, badges.countFor("B"));

        f.loader.restart();
        f.reply(null, incident("a-late", "A", IncidentStatus.COMPLETED, "Handler"));
        assertTrue(f.rows.isEmpty());
        f.reply(null, incident("b", "B", IncidentStatus.COMPLETED, "Handler"),
                incident("a-unexpected", "A", IncidentStatus.NEW, null));
        List<IncidentSnapshot> visible = PendingConfirmations.notificationRows(f.rows, "B");
        assertEquals(1, visible.size());
        assertEquals("b", visible.get(0).getId());
        badges.update("B", PendingConfirmations.count(visible, "B"));
        assertEquals(1, badges.countFor("B"));
        assertEquals(0, badges.countFor("A"));
    }

    private static int status(ScriptedIncidentPages f) {
        return ResidentPendingFragment.pageStatus(f.hasMore, f.loading, f.error != null);
    }
}
