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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeedGymDbTest {

    @TempDir
    Path temp;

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
            DatabaseConnection.resetDbUrl();
        }
    }
}
