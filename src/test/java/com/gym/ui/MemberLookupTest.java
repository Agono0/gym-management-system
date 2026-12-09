package com.gym.ui;

import com.gym.model.Customer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemberLookupTest {

    private static Customer member(int id, String name, String phone) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setFullName(name);
        customer.setPhone(phone);
        return customer;
    }

    private static final List<Customer> DIRECTORY = List.of(
            member(1, "Ahmed Mostafa", "01005551001"),
            member(2, "منة الله سامي", "01005551002"),
            member(21, "دعاء إبراهيم", "01005551021"),
            member(25, "Ahmed Fathy", "01005551025"));

    private static int resolved(String query) {
        return MemberLookup.resolve(query, DIRECTORY).map(Customer::getId).orElse(-1);
    }

    @Test
    void memberIdWithPrefixResolves() {
        assertEquals(21, resolved("M-0021"));
        assertEquals(21, resolved("m0021"));
        assertEquals(21, resolved(" M-21 "));
    }

    @Test
    void bareIdResolves() {
        assertEquals(21, resolved("0021"));
        assertEquals(21, resolved("21"));
    }

    @Test
    void phoneResolvesAsStored() {
        assertEquals(2, resolved("01005551002"));
    }

    @Test
    void phoneResolvesWithACountryCodeOrSpacing() {
        assertEquals(2, resolved("+20 100 555 1002"));
        assertEquals(2, resolved("+201005551002"));
    }

    @Test
    void phoneFragmentResolves() {
        assertEquals(2, resolved("5551002"));
    }

    @Test
    void anUnambiguousNameResolves() {
        assertEquals(2, resolved("منة"));
        assertEquals(21, resolved("دعاء"));
    }

    @Test
    void aNameSharedByTwoMembersResolvesToNeither() {
        assertEquals(-1, resolved("Ahmed"));
        assertEquals(List.of(1, 25), MemberLookup.resolveAll("Ahmed", DIRECTORY).stream()
                .map(Customer::getId).toList());
    }

    @Test
    void aSharedPhoneResolvesToNeither() {
        List<Customer> twins = List.of(
                member(1, "Ahmed Mostafa", "01005551001"),
                member(2, "Ahmed Fathy", "01005551001"));
        assertTrue(MemberLookup.resolve("01005551001", twins).isEmpty());
        assertEquals(2, MemberLookup.resolveAll("01005551001", twins).size());
    }

    @Test
    void nothingMatchesAnUnknownQuery() {
        assertEquals(-1, resolved("M-0099"));
        assertEquals(-1, resolved("01005559999"));
        assertEquals(-1, resolved("nobody"));
        assertEquals(-1, resolved(""));
        assertEquals(-1, resolved("   "));
    }

    @Test
    void anEmptyDirectoryResolvesNothing() {
        assertTrue(MemberLookup.resolve("M-0021", List.of()).isEmpty());
        assertTrue(MemberLookup.resolve("M-0021", null).isEmpty());
    }

    @Test
    void theListMatchesAFormattedMemberId() {
        Customer twentyOne = DIRECTORY.get(2);
        assertTrue(MemberLookup.idMatches(twentyOne, "0021", "m-0021"));
        assertTrue(MemberLookup.idMatches(twentyOne, "21", "21"));
        assertTrue(!MemberLookup.idMatches(DIRECTORY.get(0), "0021", "m-0021"));
    }
}
