package com.gym.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.util.DatabaseConnection;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The seeder is the database every capture runs against, so "it compiles and the suite is green"
 * says nothing about it: the seed can write a row the app's own rules forbid, or write nothing at
 * all, and both only show up when a run tries to photograph the screens.
 *
 * <p>This runs the real seeder against a database of its own and asserts the two things a capture
 * job depends on: the run completes, and it leaves members in every standing the seed claims to
 * provide. The frozen standing is the one that broke: the seed paused an agreement whose term had
 * already run out, rule 7 refuses that row, and the seed died on it.
 */
class SeedGymDbTest {

    @TempDir
    Path temp;

    /**
     * Two seeds in one JVM, the way two capture runs happen: the second must not inherit the
     * first one's rows, and every member it writes must point at a coach that exists in its own
     * database. The seed used to take the trainer id as {@code 1 + index} and keep its collected
     * rows in static lists, so the second run in a process pointed members at ids that only the
     * first database had ("Assigned trainer does not exist with id: 7").
     */
    @Test
    void aSecondSeedInTheSameJvmStillPointsMembersAtItsOwnTrainers() throws Exception {
        Path first = temp.resolve("first.db");
        SeedGymDb.main(new String[] {first.toString()});
        assertEveryMemberHasARealCoach("the first run");

        Path second = temp.resolve("second.db");
        SeedGymDb.main(new String[] {second.toString()});
        assertEveryMemberHasARealCoach("a second run in the same JVM");
    }

    /** Every member's assigned coach is a row in this database, and there is at least one. */
    private static void assertEveryMemberHasARealCoach(String what) throws Exception {
        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement orphans = conn.prepareStatement(
                    "SELECT id FROM customers WHERE trainer_id IS NOT NULL"
                            + " AND trainer_id NOT IN (SELECT id FROM trainers)");
                    ResultSet row = orphans.executeQuery()) {
                assertFalse(row.next(), what + " left a member pointing at a coach that does not"
                        + " exist: customer #" + (row.next() ? row.getInt(1) : 0));
            }
            try (Statement count = conn.createStatement();
                    ResultSet coaches = count.executeQuery("SELECT COUNT(*) FROM trainers")) {
                coaches.next();
                assertTrue(coaches.getInt(1) > 0, what + " wrote no coaches at all");
            }
        }
    }

    @Test
    void theSeedRunsAndLeavesMembersInEveryStandingItClaims() throws Exception {
        Path db = temp.resolve("gym.db");
        try {
            SeedGymDb.main(new String[] {db.toString()});

            List<Customer> customers = new CustomerDao().findAll();
            List<Membership> agreements = new MembershipDao().findAll();
            assertFalse(customers.isEmpty(), "the seed left no members at all");
            assertFalse(agreements.isEmpty(), "the seed left no agreements at all");

            Map<CustomerStatus, Long> members = customers.stream()
                    .collect(Collectors.groupingBy(Customer::getStatus, Collectors.counting()));
            for (CustomerStatus standing : new CustomerStatus[] {CustomerStatus.ACTIVE,
                    CustomerStatus.INACTIVE}) {
                assertTrue(members.getOrDefault(standing, 0L) > 0,
                        "the seed claims a " + standing + " member and left none: " + members);
            }

            Map<MembershipStatus, Long> standings = agreements.stream()
                    .collect(Collectors.groupingBy(Membership::getStatus, Collectors.counting()));
            for (MembershipStatus standing : new MembershipStatus[] {MembershipStatus.ACTIVE,
                    MembershipStatus.FROZEN, MembershipStatus.EXPIRED}) {
                assertTrue(standings.getOrDefault(standing, 0L) > 0,
                        "the seed claims a " + standing + " agreement and left none: " + standings);
            }
        } finally {
            // The URL is global: leaving it pointed at the temp file would make every later test
            // read a database this test owns and deletes.
            DatabaseConnection.resetDbUrl();
        }
    }
}
