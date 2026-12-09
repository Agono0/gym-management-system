package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.gym.dao.CustomerDao;
import com.gym.data.MemberLifecycle;
import com.gym.data.MemberStanding;
import com.gym.model.CustomerStatus;
import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CustomerProfileUnfreezeTest {

    private static final int MEMBER = 1;

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @AfterEach
    void signOut() {
        SessionContext.signedOut();
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    @Test
    void unfreezingFromTheProfileBringsTheMemberBack() throws Exception {
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
        MemberLifecycle.suspend(MEMBER);
        assertEquals(CustomerStatus.SUSPENDED,
                new CustomerDao().findById(MEMBER).getStatus(), "the member starts suspended");

        ScreenController controller = fx(() -> Screen.byKey("customer-profile").create());
        Parent root = controller.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1010, 820));
            window.show();
            return window;
        });
        try {
            fx(() -> {
                ((CustomerProfileController) controller).showMember("Mona Adel", "M-" + MEMBER);
                return null;
            });
            for (int pulse = 0; pulse < 40; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
            fx(() -> {
                ((CustomerProfileController) controller).onUnfreezeMembership();
                return null;
            });
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            CustomerStatus status = CustomerStatus.SUSPENDED;
            while (System.nanoTime() < deadline) {
                Thread.sleep(100);
                status = new CustomerDao().findById(MEMBER).getStatus();
                if (status == CustomerStatus.ACTIVE) {
                    break;
                }
            }
            assertEquals(CustomerStatus.ACTIVE, status,
                    "unfreezing from the athlete profile clears the suspension it came from");
            assertNotEquals(MemberStanding.SUSPENDED, MemberLifecycle.standingOf(MEMBER),
                    "the member no longer reads as suspended");
        } finally {
            fx(() -> {
                stage.hide();
                return null;
            });
        }
    }
}
