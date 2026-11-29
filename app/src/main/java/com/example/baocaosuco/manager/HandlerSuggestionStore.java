package com.example.baocaosuco.manager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * In-memory summary used only to pre-fill the Phân công dialog: display name and the number of
 * incidents held, for at most {@link #MAX_SUGGESTIONS} recent handlers. It deliberately keeps no
 * incident (no title, description, location), no Activity and no Context. It belongs to one user:
 * it is emptied on sign-out and whenever it is read or written for a different uid.
 */
public final class HandlerSuggestionStore {
    public static final int MAX_SUGGESTIONS = 6;

    /** A name and how many incidents that name currently holds. */
    public static final class Suggestion {
        public final String name;
        public final int holding;

        Suggestion(String name, int holding) {
            this.name = name;
            this.holding = holding;
        }
    }

    private static final HandlerSuggestionStore SHARED = new HandlerSuggestionStore();

    private String ownerUid;
    private List<Suggestion> suggestions = Collections.emptyList();

    /** The process-wide instance the screens share. */
    public static HandlerSuggestionStore shared() { return SHARED; }

    /**
     * Replaces the summary from freshly derived handlers (most recently assigned first). An
     * empty or unknown owner clears the store instead of storing anything.
     */
    public synchronized void update(String uid, List<HandlerDirectory.Handler> handlers) {
        if (uid == null || uid.isEmpty() || handlers == null) {
            clear();
            return;
        }
        List<HandlerDirectory.Handler> ordered = new ArrayList<>(handlers);
        Collections.sort(ordered, (a, b) -> Long.compare(b.lastUpdatedAtMillis(), a.lastUpdatedAtMillis()));
        List<Suggestion> next = new ArrayList<>();
        for (HandlerDirectory.Handler handler : ordered) {
            if (next.size() == MAX_SUGGESTIONS) break;
            next.add(new Suggestion(handler.displayName(), handler.holding()));
        }
        ownerUid = uid;
        suggestions = Collections.unmodifiableList(next);
    }

    /** The summary for the signed-in user; empty (and cleared) when it belongs to someone else. */
    public synchronized List<Suggestion> suggestionsFor(String currentUid) {
        if (currentUid == null || currentUid.isEmpty() || !currentUid.equals(ownerUid)) {
            clear();
            return Collections.emptyList();
        }
        return suggestions;
    }

    /** Forgets everything; called on every sign-out. */
    public synchronized void clear() {
        ownerUid = null;
        suggestions = Collections.emptyList();
    }
}
