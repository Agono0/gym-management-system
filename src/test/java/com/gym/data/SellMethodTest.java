package com.gym.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gym.dao.CustomerDao;
import com.gym.dao.PaymentDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.Data;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SellMethodTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-sell-method-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();
        SessionContext.signedIn("sell-method-test", StaffRole.ADMIN);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        SessionContext.signedOut();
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

    private static PaymentMethod recordedMethod(String name, String phone, PaymentMethod method)
            throws Exception {
        MembershipSales.Sale sale = MembershipSales.sellForReceipt(member(name, phone),
                PlanType.QUARTERLY, method);
        Payment paid = new PaymentDao().findByReceiptNo(sale.receiptNo());
        return paid.getMethod();
    }

    @Test
    void aCardSaleRecordsCard() throws Exception {
        assertEquals(PaymentMethod.CARD, recordedMethod("Card Buyer", "01000007701",
                PaymentMethod.CARD));
    }

    @Test
    void aCashSaleStillRecordsCash() throws Exception {
        assertEquals(PaymentMethod.CASH, recordedMethod("Cash Buyer", "01000007702",
                PaymentMethod.CASH));
    }

    @Test
    void aTransferSaleRecordsTransfer() throws Exception {
        assertEquals(PaymentMethod.TRANSFER, recordedMethod("Transfer Buyer", "01000007703",
                PaymentMethod.TRANSFER));
    }
}
