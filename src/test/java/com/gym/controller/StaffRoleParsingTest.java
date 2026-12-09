package com.gym.controller;

import com.gym.model.StaffRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StaffRoleParsingTest {

    @Test
    void acceptsEveryRoleNameWhateverTheCaseAndSpacing() {
        assertEquals(StaffRole.ADMIN, StaffController.parseRole("ADMIN"));
        assertEquals(StaffRole.MANAGER, StaffController.parseRole("manager"));
        assertEquals(StaffRole.STAFF, StaffController.parseRole("  Staff  "));
    }

    @Test
    void answersNullWhenTheTextNamesNoRole() {
        assertNull(StaffController.parseRole(null));
        assertNull(StaffController.parseRole(""));
        assertNull(StaffController.parseRole("   "));
        assertNull(StaffController.parseRole("MANGER"));
        assertNull(StaffController.parseRole("owner"));
    }
}
