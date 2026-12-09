package com.gym.support;

import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Runs every test as a signed-in admin unless the test says otherwise.
 *
 * <p>The DAO writes now ask the permission matrix before touching a row, and a process with no
 * operator is refused by design. Without this, every test that writes a row would fail for a reason
 * that has nothing to do with what it checks. A test that is about permissions calls
 * {@code SessionContext.signedOut()} or signs in as another role inside the test body, which runs
 * after this and therefore wins.
 *
 * <p>Registered through {@code META-INF/services} and JUnit's extension autodetection, so a test
 * class needs no annotation to get it.
 */
public class AdminOperator implements BeforeEachCallback {

    @Override
    public void beforeEach(ExtensionContext context) {
        if (context.getTestMethod().map(m -> m.isAnnotationPresent(NoOperator.class))
                .orElse(false)
                || context.getTestClass().map(c -> c.isAnnotationPresent(NoOperator.class))
                        .orElse(false)) {
            // Nobody signed in means nobody, including whoever the previous test left signed in:
            // the session is one per JVM, so signing out here is what makes the default real.
            SessionContext.signedOut();
            return;
        }
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
    }
}
