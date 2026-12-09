package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SuspendLapsedAgreementTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-suspend-lapsed-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static int member(String name, String phone) throws Exception {
        Customer customer = new Customer();
        customer.setFullName(name);
        customer.setPhone(phone);
        customer.setEmergencyName("Emergency " + name);
        customer.setEmergencyPhone(phone);
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setJoinDate(LocalDate.now().toString());
        return new CustomerDao().insert(customer).getId();
    }

    private static Membership agreement(int customerId, int startsDaysAgo, int endsInDays)
            throws Exception {
        return new MembershipDao().insert(new Membership(0, customerId, PlanType.MONTHLY,
                new BigDecimal("500.00"), LocalDate.now().minusDays(startsDaysAgo).toString(),
                LocalDate.now().plusDays(endsInDays).toString(), MembershipStatus.ACTIVE, 0));
    }

    @Test
    void suspendingAMemberWithALapsedActiveRowStillFreezesTheLiveOne() throws Exception {
        int customerId = member("Lapsed Plus Live", "01000000811");
        Membership live = agreement(customerId, 10, 20);
        Membership lapsed = agreement(customerId, 90, -3);

        MemberLifecycle.suspend(customerId);

        assertEquals(CustomerStatus.SUSPENDED, new CustomerDao().findById(customerId).getStatus());
        assertEquals(MembershipStatus.FROZEN,
                new MembershipDao().findById(live.getId()).getStatus());
        assertEquals(MembershipStatus.ACTIVE,
                new MembershipDao().findById(lapsed.getId()).getStatus());
    }
}
