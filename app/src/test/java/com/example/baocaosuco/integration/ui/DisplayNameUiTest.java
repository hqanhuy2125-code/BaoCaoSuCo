package com.example.baocaosuco.integration.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DisplayNameUiTest {
    @Test public void aReadableNameIsKept() {
        assertEquals("Resident A", DisplayNameUi.friendly("  Resident A ", "a@b.c", "Cư dân"));
        assertEquals("Trần Văn Minh", DisplayNameUi.friendly("Trần Văn Minh", null, "Quản lý"));
    }

    @Test public void emptyNameFallsBackToTheEmailPartThenTheRole() {
        assertEquals("Nguyen Van An", DisplayNameUi.friendly("", "nguyen.van-an@mail.com", "Cư dân"));
        assertEquals("Cư dân", DisplayNameUi.friendly(null, null, "Cư dân"));
        assertEquals("Quản lý", DisplayNameUi.friendly("   ", "", "Quản lý"));
    }

    @Test public void technicalNamesAreNotShown() {
        assertEquals("Cư dân", DisplayNameUi.friendly("a1B2c3D4e5F6g7H8i9J0kLmN", null, "Cư dân"));
        assertEquals("Cư dân", DisplayNameUi.friendly("12345678", null, "Cư dân"));
        assertEquals("Mark", DisplayNameUi.friendly("user@mail.com", "mark123@mail.com", "Cư dân"));
    }

    @Test public void anUnreadableEmailPartGivesTheRole() {
        assertEquals("Cư dân", DisplayNameUi.friendly("", "12345678@mail.com", "Cư dân"));
        assertEquals("Cư dân", DisplayNameUi.friendly("", "x@mail.com", "Cư dân"));
    }
}
