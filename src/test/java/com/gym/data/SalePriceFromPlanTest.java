package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The price of a sale comes from the plan, not from the last agreement sold on it.
 *
 * <p>A comped month or a discounted row is a fact about one sale. Reading it back as the price of
 * the next one gave the plan away to everybody who came after it.
 */
class SalePriceFromPlanTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-sale-price-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("price-test", StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    @BeforeEach
    void clearAgreements() throws Exception {
        // Through SQL rather than PaymentDao.delete / MembershipDao.delete: both are operator
        // actions that ask the signed-in role first, and the old loop swallowed the refusal, so a
        // cleanup that did nothing looked like a cleanup that worked. The cleanup prepares a
        // database; it is not the desk deleting rows.
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement("DELETE FROM payments")) {
            statement.executeUpdate();
        }
        try (Connection connection = DatabaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement("DELETE FROM memberships")) {
            statement.executeUpdate();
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

    @Test
    void aCompedRowDoesNotSetThePriceOfTheNextSale() throws Exception {
        int comped = member("Comped Member", "01000008801");
        new MembershipDao().insert(new Membership(0, comped, PlanType.QUARTERLY, BigDecimal.ZERO,
                LocalDate.now().minusDays(10).toString(),
                LocalDate.now().plusDays(80).toString(), MembershipStatus.ACTIVE, 0));

        int buyer = member("Paying Member", "01000008802");
        MembershipSales.Sale sale = MembershipSales.sellForReceipt(buyer, PlanType.QUARTERLY);

        assertEquals(0, new BigDecimal("150.00").compareTo(sale.membership().getPrice()),
                "a free row on the plan must not become the price of the next sale");
        Payment paid = new PaymentDao().findByReceiptNo(sale.receiptNo());
        assertEquals(0, new BigDecimal("150.00").compareTo(paid.getAmount()),
                "the money taken has to match the plan's price");
    }

    @Test
    void aPlanSellsWithoutAnyHistoryToCopyItsPriceFrom() throws Exception {
        int buyer = member("First Buyer", "01000008803");
        MembershipSales.Sale sale = MembershipSales.sellForReceipt(buyer, PlanType.MONTHLY);

        assertEquals(0, new BigDecimal("60.00").compareTo(sale.membership().getPrice()),
                "a plan the gym has never sold still has a price of its own");
        assertEquals(PlanType.MONTHLY, sale.membership().getPlan());
    }

    @Test
    void everyPlanChargesItsOwnPrice() throws Exception {
        int buyer = member("Yearly Buyer", "01000008804");
        MembershipSales.Sale yearly = MembershipSales.sellForReceipt(buyer, PlanType.YEARLY);
        assertEquals(0, new BigDecimal("500.00").compareTo(yearly.membership().getPrice()));

        int other = member("Quarterly Buyer", "01000008805");
        MembershipSales.Sale quarterly = MembershipSales.sellForReceipt(other, PlanType.QUARTERLY);
        assertEquals(0, new BigDecimal("150.00").compareTo(quarterly.membership().getPrice()),
                "the yearly sale must not move the quarterly price");
    }
}
