package com.gym.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.model.StaffRole;
import com.gym.ui.Data;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeededAccountsSignInTest {

    @TempDir
    Path temp;

    @Test
    void theSeededAccountsSignInThroughTheGate() throws Exception {
        Path db = temp.resolve("gate.db");
        SeedGymDb.main(new String[] {db.toString()});

        Data.AuthResult admin = Data.authenticate("admin", "admin123");
        assertEquals(Data.AuthResult.Status.OK, admin.kind(),
                "the seeder's own admin cannot sign in, so every capture runs against a database "
                        + "nobody can use: " + admin.error());
        assertEquals(StaffRole.ADMIN, admin.role());

        assertEquals(Data.AuthResult.Status.OK, Data.authenticate("manager", "mgr123").kind());
        assertEquals(Data.AuthResult.Status.OK, Data.authenticate("staff", "staff123").kind());

        assertEquals(Data.AuthResult.Status.INVALID_CREDENTIALS,
                Data.authenticate("admin", "wrong-password").kind());
    }
}
