package com.example.baocaosuco.manager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public class HandlerSuggestionStoreTest {
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String assignee, IncidentStatus status, long updated) {
        return new IncidentSnapshot(id, "resident",
                new NewIncidentInput("Secret title " + id, "Secret description", "Secret room", "NORMAL"),
                status, assignee, CREATED, updated, 1, "event-" + id);
    }

    private static List<HandlerDirectory.Handler> handlers(int people) {
        List<IncidentSnapshot> rows = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            rows.add(item("i" + i, "Person " + i, IncidentStatus.ASSIGNED, CREATED + i));
        }
        return HandlerDirectory.build(rows, CREATED);
    }

    @Test public void keepsAtMostSixMostRecentWithHeldCounts() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(9));
        List<HandlerSuggestionStore.Suggestion> suggestions = store.suggestionsFor("uid-1");
        assertEquals(6, suggestions.size());
        // Most recently assigned first.
        assertEquals("Person 8", suggestions.get(0).name);
        assertEquals("Person 3", suggestions.get(5).name);
        assertEquals(1, suggestions.get(0).holding);
    }

    @Test public void clearEmptiesTheStore() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(3));
        assertEquals(3, store.suggestionsFor("uid-1").size());
        store.clear();
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
    }

    @Test public void readingForAnotherUidReturnsNothingAndClears() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(3));
        assertTrue(store.suggestionsFor("uid-2").isEmpty());
        // The first user's data is gone for good, not just hidden.
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
    }

    @Test public void signedOutReadsAreEmptyAndClear() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(2));
        assertTrue(store.suggestionsFor(null).isEmpty());
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
        assertTrue(store.suggestionsFor("").isEmpty());
    }

    @Test public void updateForADifferentUidReplacesTheOwner() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(2));
        store.update("uid-2", handlers(4));
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
        // uid-1's read cleared everything, including uid-2's summary.
        assertTrue(store.suggestionsFor("uid-2").isEmpty());
        store.update("uid-2", handlers(4));
        assertEquals(4, store.suggestionsFor("uid-2").size());
    }

    @Test public void updateWithoutOwnerOrDataClears() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", handlers(2));
        store.update(null, handlers(2));
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
        store.update("uid-1", handlers(2));
        store.update("uid-1", null);
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
    }

    @Test public void emptyHandlersGiveAnEmptyList() {
        HandlerSuggestionStore store = new HandlerSuggestionStore();
        store.update("uid-1", new ArrayList<>());
        assertTrue(store.suggestionsFor("uid-1").isEmpty());
    }

    @Test public void onlyNameAndCountAreKept() throws Exception {
        // The summary must never hold an incident, a title, a description or a location.
        Field[] fields = HandlerSuggestionStore.Suggestion.class.getDeclaredFields();
        assertEquals(2, fields.length);
        for (Field field : fields) {
            assertTrue(field.getName().equals("name") || field.getName().equals("holding"));
            assertTrue(field.getType() == String.class || field.getType() == int.class);
        }
        for (Field field : HandlerSuggestionStore.class.getDeclaredFields()) {
            assertTrue(field.getName(), !IncidentSnapshot.class.isAssignableFrom(field.getType())
                    && !android.content.Context.class.isAssignableFrom(field.getType())
                    && !android.app.Activity.class.isAssignableFrom(field.getType()));
        }
    }
}
