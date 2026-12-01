package com.example.baocaosuco.resident;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;

public class PendingCountStoreTest {
    @Test public void badgeTextCapsAtNinePlus() {
        assertEquals("", PendingCountStore.badgeText(0));
        assertEquals("", PendingCountStore.badgeText(-3));
        assertEquals("1", PendingCountStore.badgeText(1));
        assertEquals("9", PendingCountStore.badgeText(9));
        assertEquals("9+", PendingCountStore.badgeText(10));
        assertEquals("9+", PendingCountStore.badgeText(250));
    }

    @Test public void storesTheCountForItsOwner() {
        PendingCountStore store = new PendingCountStore();
        store.update("uid-1", 4);
        assertEquals(4, store.countFor("uid-1"));
        store.update("uid-1", -2);
        assertEquals(0, store.countFor("uid-1"));
    }

    @Test public void clearEmptiesTheStore() {
        PendingCountStore store = new PendingCountStore();
        store.update("uid-1", 4);
        store.clear();
        assertEquals(0, store.countFor("uid-1"));
    }

    @Test public void readingForAnotherUidReturnsZeroAndClears() {
        PendingCountStore store = new PendingCountStore();
        store.update("uid-1", 4);
        assertEquals(0, store.countFor("uid-2"));
        // The first user's number is gone for good, not just hidden.
        assertEquals(0, store.countFor("uid-1"));
    }

    @Test public void signedOutReadsAreZeroAndClear() {
        PendingCountStore store = new PendingCountStore();
        store.update("uid-1", 4);
        assertEquals(0, store.countFor(null));
        assertEquals(0, store.countFor("uid-1"));
        store.update("uid-1", 4);
        assertEquals(0, store.countFor(""));
    }

    @Test public void updateWithoutOwnerClears() {
        PendingCountStore store = new PendingCountStore();
        store.update("uid-1", 4);
        store.update(null, 7);
        assertEquals(0, store.countFor("uid-1"));
    }

    @Test public void holdsOnlyAnIntegerAndAUid() {
        for (Field field : PendingCountStore.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            assertTrue(field.getName(), field.getType() == int.class || field.getType() == String.class);
        }
    }
}
