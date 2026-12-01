package com.example.baocaosuco.manager;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.ScriptedIncidentPages;
import com.example.baocaosuco.integration.ui.ScriptedIncidentPages.Cursor;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import static com.example.baocaosuco.integration.ui.ScriptedIncidentPages.incident;
import static org.junit.Assert.*;

public class ManagerHandlerPagingTest {
    private static final String TARGET = "Người xử lý đích";
    private static final String KEY = HandlerDirectory.normalizeKey(TARGET);

    @Test public void handlerInNextBatchIsPendingUntilUserContinues() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        assertEquals(0, ManagerHandlerActivity.missingHandlerMessage(f.hasMore, f.loading));
        Cursor cursor = firstBatch(f);

        assertNull(findHandler(f));
        assertEquals(R.string.handler_pending_pages,
                ManagerHandlerActivity.missingHandlerMessage(f.hasMore, f.loading));
        assertEquals(0, f.requestCount());

        f.loader.openMoreOrStop();
        assertSame(cursor, f.requestedCursor);
        f.reply(null, incident("target", "resident", IncidentStatus.ASSIGNED, TARGET));

        assertFalse(f.hasMore);
        assertEquals(TARGET, findHandler(f).displayName());
    }

    @Test public void missingHandlerIsConfirmedOnlyAfterExhaustion() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        f.reply(null, incident("other", "resident", IncidentStatus.ASSIGNED, "Someone else"));

        assertNull(findHandler(f));
        assertEquals(R.string.handler_not_found,
                ManagerHandlerActivity.missingHandlerMessage(f.hasMore, f.loading));
        assertEquals(0, f.requestCount());
    }

    @Test public void laterNetworkErrorRetriesSameCursorAndRetainsLoadedRows() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        Cursor cursor = firstBatch(f);
        f.loader.openMoreOrStop();
        f.fail(IncidentRepository.Error.NETWORK);

        assertEquals(IncidentRepository.Error.NETWORK, f.error);
        assertEquals(10, f.rows.size());
        assertNull(findHandler(f));
        f.loader.openMoreOrStop();
        assertSame(cursor, f.requestedCursor);
        f.reply(null, incident("target", "resident", IncidentStatus.ASSIGNED, TARGET));
        assertEquals(TARGET, findHandler(f).displayName());
    }

    @Test public void permissionLossDiscardsPreviouslyLoadedHandler() {
        ScriptedIncidentPages f = new ScriptedIncidentPages();
        f.loader.restart();
        f.reply(new Cursor(), incident("target", "resident", IncidentStatus.ASSIGNED, TARGET));
        assertNotNull(findHandler(f));

        f.fail(IncidentRepository.Error.PERMISSION_DENIED);
        assertEquals(IncidentRepository.Error.PERMISSION_DENIED, f.error);
        assertTrue(f.rows.isEmpty());
        assertNull(findHandler(f));
    }

    private static Cursor firstBatch(ScriptedIncidentPages f) {
        Cursor last = null;
        for (int i = 0; i < 10; i++) {
            last = new Cursor();
            f.reply(last, incident("other-" + i, "resident", IncidentStatus.ASSIGNED, "Someone else"));
        }
        return last;
    }

    private static HandlerDirectory.Handler findHandler(ScriptedIncidentPages f) {
        return HandlerDirectory.find(HandlerDirectory.build(f.rows, 300), KEY);
    }
}
