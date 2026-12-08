package com.gym.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.AdministratorDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerDao;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Scanner;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The console reports a value the model refuses; it does not end the session.
 *
 * A model refuses a bad field with {@link com.gym.exception.InvalidFieldException}, which is not a
 * {@link com.gym.exception.ValidationException}. Every CLI menu loop caught the second and not the
 * first, so a blank member name, a malformed phone number or a negative price escaped the loop and
 * the operator lost the session they were in the middle of. These cases drive the real menus with
 * a scripted {@link Scanner} and assert the refusal is printed and nothing is stored.
 *
 * The last case pins rule 10's notice split to the one implementation in {@link SessionDao}:
 * {@code GymRulesHelper.cancelSession} used to compute the two-hour window itself.
 */
class CliValidationRefusalTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        tempDir = Files.createTempDirectory("gym-cli-refusal-test");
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

    @Test
    void aBlankMemberNameIsReportedAndNoMemberIsStored() throws Exception {
        int before = new CustomerDao().findAll().size();
        // 4 = Register, then name (blank), phone, email, address, dob, gender, emergency name,
        // emergency phone, trainer ("-" = none), the pause, and 0 to leave the menu.
        String output = runWithScript(
                (input, session) -> new MemberCliMenu(input, session).openMenu(),
                "4", "", "01012345678", "someone@mail.com", "", "", "", "", "01098765432", "-", "", "0");

        assertTrue(output.contains("VALIDATION ERROR"), output);
        assertEquals(before, new CustomerDao().findAll().size(),
                "a refused registration must not store a member");
    }

    @Test
    void aMalformedCoachPhoneIsReportedAndNoCoachIsStored() throws Exception {
        int before = new TrainerDao().findAll().size();
        // 3 = Add New Coach, then name, phone, email, specialization, experience, certifications,
        // hire date, hourly rate, the pause, and 0 to leave the menu.
        String output = runWithScript(
                (input, session) -> new TrainerCliMenu(input, session).openMenu(),
                "3", "Bad Phone Coach", "123", "coach@mail.com", "", "", "", "", "", "", "0");

        assertTrue(output.contains("VALIDATION ERROR"), output);
        assertEquals(before, new TrainerDao().findAll().size(),
                "a refused coach must not be stored");
    }

    @Test
    void aPlanChoiceOutsideOneToThreeSellsNothing() throws Exception {
        int before = new MembershipDao().findAll().size();
        // 1 = Sell New Membership, member 1, plan "9" (the prompt offers 1-3 only), the pause
        // after the menu item, and 0 to leave. A stray digit used to fall through to MONTHLY.
        String output = runWithScript(
                (input, session) -> new MembershipBillingCliMenu(input, session).openMembershipsMenu(),
                "1", "1", "9", "", "0");

        assertTrue(output.contains("Plan type must be 1, 2 or 3"), output);
        assertEquals(before, new MembershipDao().findAll().size(),
                "an unknown plan must not sell a membership");
    }

    @Test
    void aNegativePriceIsReportedAndNoMembershipIsStored() throws Exception {
        int before = new MembershipDao().findAll().size();
        // 1 = Sell New Membership, member 1, MONTHLY, price -5, start (today), end (suggested),
        // the pause after the menu item, and 0 to leave.
        String output = runWithScript(
                (input, session) -> new MembershipBillingCliMenu(input, session).openMembershipsMenu(),
                "1", "1", "1", "-5", "", "", "", "0");

        assertTrue(output.contains("VALIDATION ERROR"), output);
        assertEquals(before, new MembershipDao().findAll().size(),
                "a membership the model refuses must not be stored");
    }

    @Test
    void cancellingReportsTheNoticeSessionDaoMeasures() throws Exception {
        SessionDao dao = new SessionDao();
        Session confirmed = null;
        for (Session candidate : dao.findAll()) {
            if (candidate.getStatus() == SessionStatus.CONFIRMED) {
                confirmed = candidate;
                break;
            }
        }
        assertNotNull(confirmed, "the seeded database carries a confirmed session to cancel");

        String message = new GymRulesHelper().cancelSession(confirmed.getId(), "member called ahead");
        boolean free = dao.isFreeCancellation(confirmed, LocalDateTime.now());

        assertEquals(free, message.contains("Free cancellation"),
                "the console must report the notice SessionDao measures: " + message);
        assertEquals(SessionStatus.CANCELLED, dao.findById(confirmed.getId()).getStatus());
    }

    /** Drives a real menu with a scripted scanner and returns everything it printed. */
    private static String runWithScript(MenuFlow flow, String... lines) throws Exception {
        String script = String.join("\n", lines) + "\n";
        CliInput input = new CliInput(
                new Scanner(new ByteArrayInputStream(script.getBytes(StandardCharsets.UTF_8))));
        CliSession session = new CliSession();
        session.setCurrentUser(new AdministratorDao().findByUsername("admin"));
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            flow.run(input, session);
        } finally {
            System.setOut(original);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }

    @FunctionalInterface
    private interface MenuFlow {
        void run(CliInput input, CliSession session) throws Exception;
    }
}
