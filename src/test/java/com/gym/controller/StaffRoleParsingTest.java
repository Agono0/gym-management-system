package com.gym.controller;

import com.gym.model.StaffRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Add Staff dialog opens with no role chosen (rule 16: the role is the account's permission
 * level), so {@link StaffController#parseRole(String)} must answer {@code null} for text that names
 * no role instead of falling back to a role the person never picked.
 */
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
