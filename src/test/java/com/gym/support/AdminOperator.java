package com.gym.support;

import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public class AdminOperator implements BeforeEachCallback {

    @Override
    public void beforeEach(ExtensionContext context) {
        if (context.getTestMethod().map(m -> m.isAnnotationPresent(NoOperator.class))
                .orElse(false)
                || context.getTestClass().map(c -> c.isAnnotationPresent(NoOperator.class))
                        .orElse(false)) {
            SessionContext.signedOut();
            return;
        }
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
    }
}
