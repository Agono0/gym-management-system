package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MemberStandingCountsTest {

    private static Path tempDir;
    private static int lapsedId;
    private static int storedActiveBefore;
    private static int derivedActiveBefore;

    @BeforeAll
    static void bootstrap() throws Exception {
        tempDir = Files.createTempDirectory("gym-standing-counts-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("standing counts", StaffRole.ADMIN);
        storedActiveBefore = new CustomerDao().countActive();
        derivedActiveBefore = derivedActive(LocalDate.now());
        Customer customer = new Customer();
        customer.setFullName("Lapsed Member");
        customer.setPhone("01000008888");
        customer.setEmergencyName("Emergency");
        customer.setEmergencyPhone("01000000000");
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setJoinDate(LocalDate.now().minusMonths(3).toString());
        lapsedId = new CustomerDao().insert(customer).getId();
        new MembershipDao().insert(new Membership(0, lapsedId, PlanType.MONTHLY,
                new BigDecimal("500.00"), LocalDate.now().minusMonths(3).toString(),
                LocalDate.now().minusDays(1).toString(), MembershipStatus.ACTIVE, 0));
    }

    @AfterAll
    static void release() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    private static int derivedActive(LocalDate today) throws Exception {
        List<Customer> customers = new CustomerDao().findAll();
        List<Membership> memberships = new MembershipDao().findAll();
        int rosterFigure = 0;
        for (Customer customer : customers) {
            MemberStanding standing = MemberStanding.of(customer.getStatus(),
                    agreementsOf(memberships, customer.getId()), today);
            if (standing == MemberStanding.ACTIVE || standing == MemberStanding.EXPIRING) {
                rosterFigure++;
            }
        }
        return rosterFigure;
    }

    private static List<Membership> agreementsOf(List<Membership> all, int customerId) {
        List<Membership> mine = new ArrayList<>();
        for (Membership agreement : all) {
            if (agreement.getCustomerId() == customerId) {
                mine.add(agreement);
            }
        }
        return mine;
    }

    @Test
    void theStoredStatusAloneWouldDisagree() throws Exception {
        assertEquals(storedActiveBefore + 1, new CustomerDao().countActive(),
                "the member row still says ACTIVE, which is what the old dashboard figure counted");
    }

    @Test
    void dashboardAndRosterReportTheSameActiveFigure() throws Exception {
        LocalDate today = LocalDate.now();
        List<Customer> customers = new CustomerDao().findAll();
        List<Membership> memberships = new MembershipDao().findAll();

        int dashboardFigure = MemberLifecycle.standingCounts(customers, memberships, today).active();
        int rosterFigure = derivedActive(today);

        assertEquals(MemberStanding.EXPIRED, MemberStanding.of(CustomerStatus.ACTIVE,
                        agreementsOf(memberships, lapsedId), today),
                "a stored ACTIVE whose only agreement ended yesterday stands EXPIRED");
        assertEquals(derivedActiveBefore, dashboardFigure,
                "the lapsed member must not raise the active figure");
        assertEquals(rosterFigure, dashboardFigure,
                "the dashboard and the roster must report the same number for ACTIVE");
    }
}
