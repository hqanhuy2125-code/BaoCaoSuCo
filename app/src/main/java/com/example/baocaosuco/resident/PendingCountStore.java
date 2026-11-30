package com.example.baocaosuco.resident;

/**
 * Keeps one integer (how many incidents wait for the resident's confirmation) and the uid it
 * belongs to, for the badge on the bottom bar. No incident, no text, no Activity/Context. It is
 * emptied on sign-out and whenever it is read or written for a different uid.
 */
public final class PendingCountStore {
    private static final PendingCountStore SHARED = new PendingCountStore();

    private String ownerUid;
    private int count;

    /** The process-wide instance the screens share. */
    public static PendingCountStore shared() { return SHARED; }

    /** Stores the count for this user; a missing uid clears the store instead. */
    public synchronized void update(String uid, int newCount) {
        if (uid == null || uid.isEmpty()) {
            clear();
            return;
        }
        ownerUid = uid;
        count = Math.max(0, newCount);
    }

    /** The count for the signed-in user; 0 (and cleared) when it belongs to someone else. */
    public synchronized int countFor(String currentUid) {
        if (currentUid == null || currentUid.isEmpty() || !currentUid.equals(ownerUid)) {
            clear();
            return 0;
        }
        return count;
    }

    /** Forgets everything; called on every sign-out. */
    public synchronized void clear() {
        ownerUid = null;
        count = 0;
    }

    /** "" for none, the number up to 9, then "9+". */
    public static String badgeText(int count) {
        if (count <= 0) return "";
        return count > 9 ? "9+" : String.valueOf(count);
    }
}
