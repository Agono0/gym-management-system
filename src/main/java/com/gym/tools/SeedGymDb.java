package com.gym.tools;

import com.gym.dao.AdministratorDao;
import com.gym.dao.AttendanceDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.EquipmentDao;
import com.gym.dao.MedicalProfileDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.dao.ProgressRecordDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.dao.TrainerSubscriptionDao;
import com.gym.dao.WorkoutProgramDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Administrator;
import com.gym.model.Attendance;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Equipment;
import com.gym.model.EquipmentCondition;
import com.gym.model.EquipmentStatus;
import com.gym.model.MedicalProfile;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.model.ProgressRecord;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.SubscriptionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.model.TrainerSubscription;
import com.gym.model.WorkoutProgram;
import com.gym.util.DatabaseConnection;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Dev-only database seeder for the QA lane: writes a realistic, populated {@code gym.db} so the
 * screen matrix renders with data instead of empty states.
 *
 * <p>Every screen in the app queries the real database through the DAOs (DECISIONS 77/78), so a
 * screenshot run against an empty database can only show empty states. This tool fills all
 * thirteen tables with a month of plausible activity around today: a roster with active, inactive
 * and expiring members, a week of confirmed and completed sessions, a live attendance day,
 * equipment in both states, paid and voided payments, eight weeks of progress records, medical
 * profiles with allergies, trainer subscriptions and next week's availability.
 *
 * <p><strong>Every row is written through its DAO.</strong> The seeder used to insert with raw
 * JDBC, which let the fixture hold states the application forbids: a plan value the enum does not
 * know ({@code ANNUAL}), a session priced while a subscription covers it, {@code 0} where the
 * column means "no link" and the app reads NULL, two confirmed sessions in a slot that holds one.
 * Each of those made a screen show a number that was arithmetically correct for data that could
 * never exist. Going through the DAO layer means the fixture cannot be wrong in a way the app
 * would not also be wrong in, and any row a DAO refuses is printed at the end of the run rather
 * than written anyway.
 *
 * <p>Run it with {@code ./gradlew seedScreens} (registered by the QA init script) or directly:
 * {@code java -cp ... com.gym.tools.SeedGymDb build/screens-seed/gym.db}. The target file is
 * deleted first, so a run always starts from the same state.
 *
 * <p>Not for production: passwords are written with a plain SHA-256 so the staff screen shows
 * real rows, and this tool is never called from the app.
 */
public final class SeedGymDb {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Random RANDOM = new Random(20261202L);

    /** Rows a DAO refused, printed at the end. A refusal is evidence about the old fixture. */
    private static final List<String> REFUSALS = new ArrayList<>();

    private static final List<Trainer> TRAINERS = new ArrayList<>();
    private static final List<Customer> CUSTOMERS = new ArrayList<>();
    private static final List<Membership> MEMBERSHIPS = new ArrayList<>();
    private static final List<TrainerSubscription> SUBSCRIPTIONS = new ArrayList<>();
    private static final List<TrainerAvailability> SLOTS = new ArrayList<>();
    private static final List<Session> SESSIONS = new ArrayList<>();

    private SeedGymDb() {
    }

    public static void main(String[] args) throws Exception {
        // Seeding writes rows before any sign-in exists, so it declares itself an admin here
        // rather than letting the permission matrix refuse every insert.
        // More than one test seeds in the same JVM (SeedGymDbTest and SeededAccountsSignInTest), so
        // the lists have to start empty: a second run used to inherit the first run's trainers and
        // then hand out a positional trainer id past the rows this run had inserted.
        TRAINERS.clear();
        CUSTOMERS.clear();
        MEMBERSHIPS.clear();
        SUBSCRIPTIONS.clear();
        SLOTS.clear();
        SESSIONS.clear();
        REFUSALS.clear();
        com.gym.ui.SessionContext.signedIn("seed", com.gym.model.StaffRole.ADMIN);
        Path db = Path.of(args.length > 0 ? args[0] : "gym.db");
        if (db.toAbsolutePath().getParent() != null) {
            Files.createDirectories(db.toAbsolutePath().getParent());
        }
        Files.deleteIfExists(db);
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + db.toAbsolutePath());
        DatabaseConnection.initializeDatabase();

        administrators();
        trainers();
        customers();
        memberships();
        programs();
        availability();
        subscriptions();
        sessions();
        attendance();
        payments();
        progress();
        medical();
        equipment();

        // A seed that writes no members would let a capture job photograph empty states and call
        // them a pass, so it fails here instead of at the top of a still nobody questions.
        if (CUSTOMERS.isEmpty() || MEMBERSHIPS.isEmpty()) {
            throw new IllegalStateException("the seed wrote " + CUSTOMERS.size() + " members and "
                    + MEMBERSHIPS.size() + " agreements; an empty database cannot stand in for a "
                    + "populated gym");
        }

        System.out.println("seeded " + db.toAbsolutePath()
                + ": " + CUSTOMERS.size() + " customers, " + MEMBERSHIPS.size() + " memberships, "
                + SESSIONS.size() + " sessions, " + SLOTS.size() + " slots");
        if (REFUSALS.isEmpty()) {
            System.out.println("every row the seeder asked for was accepted by its DAO");
        } else {
            System.out.println(REFUSALS.size() + " row(s) refused by a DAO:");
            REFUSALS.forEach(r -> System.out.println("  " + r));
        }
    }

    /** Records a refused row instead of letting one bad row abort the whole fixture. */
    private static void refused(String what, Exception e) {
        REFUSALS.add(what + " -> " + e.getMessage());
    }

    private static void administrators() throws Exception {
        String[][] rows = {
            {"Nour El-Sayed", "admin", "admin123", "ADMIN", "01001112233", "nour@gym.example"},
            {"Hala Fathy", "manager", "mgr123", "MANAGER", "01002223344", "hala@gym.example"},
            {"Omar Adel", "staff", "staff123", "STAFF", "01003334455", "omar@gym.example"},
            {"Yara Sami", "oldstaff", "old123", "STAFF", "01004445566", "yara@gym.example"},
        };
        AdministratorDao dao = new AdministratorDao();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            Administrator a = new Administrator(0, r[0], r[1],
                    com.gym.util.Passwords.hash(r[2].toCharArray()), StaffRole.valueOf(r[3]),
                    r[4], r[5], i != 3, LocalDate.now().minusMonths(10L + i).format(DATE));
            dao.insert(a);
        }
    }

    private static void trainers() throws Exception {
        String[][] rows = {
            {"Rami Nassar", "01012001001", "rami@gym.example", "Strength and Conditioning", "9", "CSCS, CPT", "285"},
            {"Salma Hegazy", "01012001002", "salma@gym.example", "HIIT and Conditioning", "6", "ACE-CPT", "240"},
            {"Karim Fouad", "01012001003", "karim@gym.example", "Rehab and Mobility", "11", "FRC, CSCS", "310"},
            {"Dina Moustafa", "01012001004", "dina@gym.example", "Yoga and Pilates", "7", "RYT-500", "220"},
            {"Youssef Amin", "01012001005", "youssef@gym.example", "Boxing", "5", "USA Boxing L1", "205"},
            {"Mariam Adel", "01012001006", "mariam@gym.example", "CrossFit", "4", "CF-L2", "215"},
        };
        TrainerDao dao = new TrainerDao();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            TRAINERS.add(dao.insert(new Trainer(0, r[0], r[1], r[2], r[3],
                    Integer.parseInt(r[4]), r[5], LocalDate.now().minusMonths(14L - i * 2).format(DATE),
                    new BigDecimal(r[6]))));
        }
    }

    /** Names are the gym's own roster: mostly Arabic, a few Latin, as a Cairo front desk sees them. */
    private static final String[][] CUSTOMER_ROWS = {
        {"Ahmed Mostafa", "01005551001", "ahmed.m@example.com", "MALE", "ACTIVE"},
        {"منة الله سامي", "01005551002", "menna.s@example.com", "FEMALE", "ACTIVE"},
        {"يوسف عبد الرحمن", "01005551003", "youssef.a@example.com", "MALE", "ACTIVE"},
        {"Sara Ibrahim", "01005551004", "sara.i@example.com", "FEMALE", "ACTIVE"},
        {"محمد الشريف", "01005551005", "mohamed.sh@example.com", "MALE", "ACTIVE"},
        {"نور الدين حسن", "01005551006", "nour.h@example.com", "MALE", "ACTIVE"},
        {"Laila Fahmy", "01005551007", "laila.f@example.com", "FEMALE", "ACTIVE"},
        {"عمر خالد", "01005551008", "omar.k@example.com", "MALE", "ACTIVE"},
        {"هبة الله رمضان", "01005551009", "heba.r@example.com", "FEMALE", "ACTIVE"},
        {"Karim Nabil", "01005551010", "karim.n@example.com", "MALE", "ACTIVE"},
        {"أميرة فؤاد", "01005551011", "amira.f@example.com", "FEMALE", "ACTIVE"},
        {"Mostafa Adel", "01005551012", "mostafa.a@example.com", "MALE", "ACTIVE"},
        {"سلمى مجدي", "01005551013", "salma.m@example.com", "FEMALE", "ACTIVE"},
        {"حسام الدين علي", "01005551014", "hossam.a@example.com", "MALE", "ACTIVE"},
        {"Nada Sherif", "01005551015", "nada.sh@example.com", "FEMALE", "ACTIVE"},
        {"إسلام طارق", "01005551016", "islam.t@example.com", "MALE", "ACTIVE"},
        {"Rana Wagih", "01005551017", "rana.w@example.com", "FEMALE", "ACTIVE"},
        {"طارق سعيد", "01005551018", "tarek.s@example.com", "MALE", "ACTIVE"},
        {"منى عبد الله", "01005551019", "mona.a@example.com", "FEMALE", "INACTIVE"},
        {"Hazem Younis", "01005551020", "hazem.y@example.com", "MALE", "INACTIVE"},
        {"دعاء إبراهيم", "01005551021", "doaa.i@example.com", "FEMALE", "ACTIVE"},
        {"Ali Zaki", "01005551022", "ali.z@example.com", "MALE", "ACTIVE"},
        {"شيماء عبد الفتاح", "01005551023", "shaimaa.a@example.com", "FEMALE", "INACTIVE"},
        {"Bassem Hanna", "01005551024", "bassem.h@example.com", "MALE", "ACTIVE"},
    };

    private static void customers() throws Exception {
        CustomerDao dao = new CustomerDao();
        for (int i = 0; i < CUSTOMER_ROWS.length; i++) {
            String[] r = CUSTOMER_ROWS[i];
            Customer c = new Customer(0, r[0], r[1], r[2], "القاهرة، مدينة نصر",
                    LocalDate.now().minusYears(19 + (i % 22)).format(DATE), r[3],
                    "أسرة " + r[0], "0100999" + (1000 + i),
                    CustomerStatus.valueOf(r[4]),
                    LocalDate.now().minusDays(20L + i * 9).format(DATE),
                    TRAINERS.get(i % TRAINERS.size()).getId());
            CUSTOMERS.add(dao.insert(c));
        }
    }

    private static void memberships() throws Exception {
        // PlanType.YEARLY, not "ANNUAL": the app stores PlanType.name(), and a value it does not
        // know used to be read as MONTHLY, which inflated the monthly bucket and emptied yearly.
        PlanType[] plans = {PlanType.MONTHLY, PlanType.QUARTERLY, PlanType.YEARLY,
            PlanType.MONTHLY, PlanType.QUARTERLY};
        int[] prices = {850, 2300, 7800, 850, 2300};
        MembershipDao dao = new MembershipDao();
        for (int i = 0; i < CUSTOMERS.size(); i++) {
            int planIndex = i % plans.length;
            LocalDate start = LocalDate.now().minusDays(30L + (i % 7) * 15);
            LocalDate end = start.plusMonths(plans[planIndex] == PlanType.YEARLY ? 12
                    : planIndex == 1 ? 3 : 1);
            MembershipStatus status = MembershipStatus.ACTIVE;
            int frozenDays = 0;
            if (i % 11 == 7) {
                status = MembershipStatus.EXPIRED;                   // lapsed membership
            } else if (i % 9 == 4) {
                end = LocalDate.now().plusDays(3);                   // expiring this week
            } else if (i % 13 == 5) {
                // A pause is only meaningful while the term is still running: rule 7 refuses a
                // frozen agreement whose end date has passed, and the start date above is old
                // enough that a monthly term would already be over. Keep the variety, make the
                // row one the app's own rules allow.
                status = MembershipStatus.FROZEN;
                frozenDays = 14;
                end = LocalDate.now().plusDays(20);
            } else if (CUSTOMER_ROWS[i][4].equals("INACTIVE")) {
                status = MembershipStatus.EXPIRED;
            }
            Membership m = new Membership(0, CUSTOMERS.get(i).getId(), plans[planIndex],
                    new BigDecimal(prices[planIndex]), start.format(DATE), end.format(DATE),
                    status, frozenDays);
            MEMBERSHIPS.add(dao.insert(m));
        }
    }

    private static void programs() throws Exception {
        String[][] rows = {
            {"Hypertrophy block A", "Bench 4x8 @ RIR 2; Row 4x8; Pull-up 3xAMRAP; Squat 4x8; RDL 3x10", "1"},
            {"Hypertrophy block A", "Bench 4x9 @ RIR 1; Row 4x9; Pull-up 3xAMRAP; Squat 4x9; RDL 3x8", "2"},
            {"VBT strength", "Back squat 5x3 @ 0.55 m/s; Bench 5x2 @ 0.45 m/s; Trap-bar jump 4x3", "1"},
            {"Conditioning base", "Row 5x500m; Bike 12min Z2; Sled push 6x20m", "1"},
            {"Rehab: shoulder", "Band ER 3x15; Face pull 3x15; Scap pull-up 3x10", "1"},
            {"Mobility reset", "90/90 flow 8min; Couch stretch 3x60s; Thoracic opener 3x10", "1"},
        };
        WorkoutProgramDao dao = new WorkoutProgramDao();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            dao.insert(new WorkoutProgram(0,
                    CUSTOMERS.get((i * 3) % CUSTOMERS.size()).getId(),
                    TRAINERS.get(i % TRAINERS.size()).getId(),
                    r[0], r[1], Integer.parseInt(r[2]),
                    LocalDate.now().minusDays(12L + i * 6).format(DATE)));
        }
    }

    private static void availability() throws Exception {
        TrainerAvailabilityDao dao = new TrainerAvailabilityDao();
        for (Trainer trainer : TRAINERS) {
            for (int d = 0; d < 7; d++) {
                LocalDate day = LocalDate.now().plusDays(d);
                for (int slot = 0; slot < 4; slot++) {
                    LocalTime start = LocalTime.of(8 + slot * 3, 0);
                    // No slot is declared FULL here: a slot reads full when sessions fill it, and
                    // the old fixture set FULL on a slot holding nothing.
                    SLOTS.add(dao.insert(new TrainerAvailability(0, trainer.getId(),
                            day.format(DATE), start.toString(), start.plusHours(1).toString(),
                            1 + (slot % 3), AvailabilityStatus.OPEN)));
                }
            }
        }
    }

    private static void subscriptions() throws Exception {
        TrainerSubscriptionDao dao = new TrainerSubscriptionDao();
        for (int i = 0; i < 12; i++) {
            LocalDate start = LocalDate.now().minusDays(10L + i * 7);
            TrainerSubscription sub = new TrainerSubscription(0,
                    CUSTOMERS.get(i).getId(), TRAINERS.get(i % TRAINERS.size()).getId(),
                    start.format(DATE), start.plusMonths(1).format(DATE),
                    new BigDecimal(1200 + (i % 4) * 150),
                    i % 7 == 3 ? SubscriptionStatus.EXPIRED : SubscriptionStatus.ACTIVE);
            SUBSCRIPTIONS.add(dao.insert(sub));
        }
    }

    private static void sessions() throws Exception {
        SessionStatus[] statuses = {SessionStatus.CONFIRMED, SessionStatus.COMPLETED,
            SessionStatus.CONFIRMED, SessionStatus.CANCELLED, SessionStatus.COMPLETED,
            SessionStatus.NO_SHOW};
        // Rule 17 is enforced by SessionDao on every write; the seeder used to bypass it and could
        // create a slot holding 2 of 1. Room is tracked per slot, keyed by coach and date: a
        // session may only take a slot belonging to its own coach on its own day, or the agenda
        // and the staff cards count it on the wrong date.
        Map<Integer, Integer> slotRoom = new LinkedHashMap<>();
        Map<String, List<TrainerAvailability>> slotsByCoachDay = new LinkedHashMap<>();
        for (TrainerAvailability slot : SLOTS) {
            slotRoom.put(slot.getId(), slot.getMaxCustomers());
            slotsByCoachDay.computeIfAbsent(slot.getTrainerId() + "|" + slot.getDate(),
                    key -> new ArrayList<>()).add(slot);
        }

        // Rule 11: a session may only be covered by a subscription for the same member with the
        // same coach. The old fixture attached any subscription to any completed session, which
        // the DAO refuses and which made a covered session look like a paid one.
        Map<String, TrainerSubscription> coverage = new LinkedHashMap<>();
        for (TrainerSubscription sub : SUBSCRIPTIONS) {
            if (sub.getStatus() == SubscriptionStatus.ACTIVE) {
                coverage.putIfAbsent(sub.getCustomerId() + "|" + sub.getTrainerId(), sub);
            }
        }

        SessionDao dao = new SessionDao();
        int n = 0;
        for (int dayOffset = -6; dayOffset <= 6; dayOffset++) {
            LocalDate day = LocalDate.now().plusDays(dayOffset);
            int perDay = dayOffset == 0 ? 8 : 4;
            for (int k = 0; k < perDay; k++) {
                SessionStatus status = dayOffset < 0 ? SessionStatus.COMPLETED
                        : statuses[n % statuses.length];
                Trainer trainer = TRAINERS.get(n % TRAINERS.size());
                Customer customer = CUSTOMERS.get((n * 5) % CUSTOMERS.size());
                Integer slotId = slotFor(status, trainer.getId(), day, slotRoom, slotsByCoachDay);
                // Rule 11: a session a subscription covers carries no price of its own.
                TrainerSubscription cover = status == SessionStatus.COMPLETED
                        ? coverage.get(customer.getId() + "|" + trainer.getId()) : null;
                Integer subscriptionId = cover == null ? null : cover.getId();
                BigDecimal price = subscriptionId != null ? BigDecimal.ZERO
                        : new BigDecimal(200 + (n % 5) * 25);
                Session s = new Session(0,
                        customer.getId(), trainer.getId(),
                        day.format(DATE), LocalTime.of(8 + (k % 8), (k % 2) * 30).toString(),
                        60, status, slotId, subscriptionId, price,
                        status == SessionStatus.CANCELLED ? "ألغى العميل قبل الموعد" : null,
                        status == SessionStatus.COMPLETED ? "أداء جيد، زد الحمل 2.5 كجم" : null);
                try {
                    SESSIONS.add(dao.insert(s));
                } catch (ValidationException e) {
                    refused("session " + day + " " + status, e);
                }
                n++;
            }
        }
    }

    /**
     * The slot a session belongs to: a CONFIRMED session takes the first slot with room left and
     * the room is consumed; anything else, or a day whose slots are all full, is left unattached
     * rather than overfilling a slot.
     */
    private static Integer slotFor(SessionStatus status, int trainerId, LocalDate day,
                                   Map<Integer, Integer> slotRoom,
                                   Map<String, List<TrainerAvailability>> slotsByCoachDay) {
        // A completed session held a slot too, so it carries one; only CONFIRMED consumes room,
        // because rule 17 counts CONFIRMED when it decides whether a slot is full.
        List<TrainerAvailability> slots = slotsByCoachDay.getOrDefault(
                trainerId + "|" + day.format(DATE), List.of());
        if (status == SessionStatus.COMPLETED) {
            return slots.isEmpty() ? null : slots.get(0).getId();
        }
        if (status != SessionStatus.CONFIRMED) {
            return null;
        }
        for (TrainerAvailability slot : slots) {
            if (slotRoom.getOrDefault(slot.getId(), 0) > 0) {
                slotRoom.put(slot.getId(), slotRoom.get(slot.getId()) - 1);
                return slot.getId();
            }
        }
        return null;
    }

    private static void attendance() throws Exception {
        AttendanceDao dao = new AttendanceDao();
        LocalDate today = LocalDate.now();
        int i = 0;
        // Only a member whose membership is active and unexpired can check in (rule 5); the old
        // fixture checked in members whose membership had already lapsed.
        for (Customer customer : eligibleForCheckIn(today)) {
            if (i >= 11) {
                break;
            }
            final int idx = i;
            attempt("attendance " + customer.getFullName() + " " + today, () -> dao.insert(
                    new Attendance(0, customer.getId(), today.format(DATE),
                            LocalTime.of(7 + (idx % 9), (idx * 7) % 60).toString(),
                            idx < 7 ? LocalTime.of(9 + (idx % 8), (idx * 11) % 60).toString()
                                    : null)));
            i++;
        }
        for (int d = 1; d <= 6; d++) {
            LocalDate day = today.minusDays(d);
            List<Customer> eligible = eligibleForCheckIn(day);
            for (int k = 0; k < Math.min(6, eligible.size()); k++) {
                Customer customer = eligible.get(k);
                final int slotIndex = k;
                attempt("attendance " + customer.getFullName() + " " + day, () -> dao.insert(
                        new Attendance(0, customer.getId(), day.format(DATE),
                                LocalTime.of(7 + (slotIndex % 10), 15).toString(),
                                LocalTime.of(9 + (slotIndex % 9), 45).toString())));
            }
        }
    }

    /** Members the app would let through the door on that date: active, with an unexpired plan. */
    private static List<Customer> eligibleForCheckIn(LocalDate date) {
        List<Customer> eligible = new ArrayList<>();
        for (int i = 0; i < CUSTOMERS.size(); i++) {
            Membership m = MEMBERSHIPS.get(i);
            if (CUSTOMERS.get(i).getStatus() == CustomerStatus.ACTIVE
                    && m.getStatus() == MembershipStatus.ACTIVE
                    && !LocalDate.parse(m.getEndDate()).isBefore(date)) {
                eligible.add(CUSTOMERS.get(i));
            }
        }
        return eligible;
    }

    private interface Write {
        void run() throws DatabaseException, ValidationException;
    }

    private static void attempt(String what, Write write) {
        try {
            write.run();
        } catch (ValidationException | DatabaseException e) {
            refused(what, e);
        }
    }

    /** One payable target: exactly one of the three links is set (rule 12). */
    private record Target(int customerId, Integer membershipId, Integer subscriptionId,
                          Integer sessionId, BigDecimal amount) {
    }

    private static void payments() throws Exception {
        // Rule 12: a payment links to exactly one target, and the target has to be payable: the
        // old fixture gave a payment a membership *and* a session, priced a session that a
        // subscription already covered, paid for a cancelled session, and paid a subscription
        // twice. Each of those is refused by the DAO.
        List<Target> targets = new ArrayList<>();
        for (Membership m : MEMBERSHIPS) {
            targets.add(new Target(m.getCustomerId(), m.getId(), null, null, m.getPrice()));
        }
        for (TrainerSubscription sub : SUBSCRIPTIONS) {
            targets.add(new Target(sub.getCustomerId(), null, sub.getId(), null,
                    sub.getRatePerPeriod()));
        }
        for (Session s : SESSIONS) {
            if (s.getPrice() != null && s.getPrice().signum() > 0
                    && s.getStatus() != SessionStatus.CANCELLED) {
                targets.add(new Target(s.getCustomerId(), null, null, s.getId(), s.getPrice()));
            }
        }

        PaymentMethod[] methods = {PaymentMethod.CASH, PaymentMethod.CARD};
        PaymentDao dao = new PaymentDao();
        int wanted = Math.min(26, targets.size());
        for (int i = 0; i < wanted; i++) {
            Target t = targets.get(i);
            boolean voided = i % 9 == 5;
            Payment p = new Payment(0, t.customerId(), t.membershipId(), t.subscriptionId(),
                    t.sessionId(), t.amount(), methods[i % 2],
                    LocalDate.now().minusDays(i % 30).format(DATE),
                    String.format("REC-%04d", 1001 + i), voided);
            if (voided) {
                p.setVoidReason("أُدخل المبلغ مرتين");
                p.setVoidedDate(LocalDate.now().minusDays(2).format(DATE));
                p.setPreviousAmount(t.amount());
            }
            attempt("payment REC-" + (1001 + i), () -> dao.insert(p));
        }
    }

    private static void progress() throws Exception {
        ProgressRecordDao dao = new ProgressRecordDao();
        for (int c = 1; c <= 8; c++) {
            double weight = 68 + c * 3.5;
            double fat = 26 - c * 0.6;
            int customerId = CUSTOMERS.get(c - 1).getId();
            for (int w = 0; w < 8; w++) {
                final int week = w;
                ProgressRecord r = new ProgressRecord(0, customerId,
                        LocalDate.now().minusWeeks(7L - week).format(DATE),
                        Math.round((weight - week * 0.6) * 10) / 10.0,
                        Math.round((fat - week * 0.35) * 10) / 10.0,
                        "صدر " + (98 + c) + "، خصر " + (84 - week) + "، ذراع " + (34 + c % 3),
                        weight - 6,
                        week == 7 ? "أسبوع جيد، النوم أفضل" : null);
                attempt("progress " + customerId + " week " + week, () -> dao.insert(r));
            }
        }
    }

    private static void medical() throws Exception {
        String[][] rows = {
            {"O+", "ارتفاع ضغط خفيف", "بنسلين", "أملوديبين 5 مجم", "إصابة رباط الصليب 2023", "د. هالة سمير"},
            {"A-", "", "لا يوجد", "", "", "د. أحمد فتحي"},
            {"B+", "ربو", "غبار الطلع", "فنتولين عند الحاجة", "", "د. منى رشاد"},
            {"AB+", "", "مكسرات", "", "التواء كاحل متكرر", ""},
            {"O-", "سكري نوع 2", "", "ميتفورمين 500", "", "د. خالد عبد الله"},
            {"A+", "", "لا يوجد", "", "خشونة ركبة مبكرة", "د. سارة منير"},
            {"B-", "أنيميا", "حديد", "حديد 200 مجم", "", ""},
            {"O+", "", "", "", "", ""},
            {"AB-", "ارتجاع مريئي", "لا يوجد", "أوميبرازول", "", "د. هالة سمير"},
            {"A+", "", "لاتكس", "", "", ""},
        };
        MedicalProfileDao dao = new MedicalProfileDao();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            MedicalProfile mp = new MedicalProfile(0, CUSTOMERS.get(i).getId(), r[0], r[1], r[2],
                    r[3], r[4], r[5], r[5].isEmpty() ? "" : "0100777" + (2000 + i), "",
                    LocalDate.now().minusDays(5L + i * 3).format(DATE));
            attempt("medical profile " + CUSTOMERS.get(i).getFullName(),
                    () -> dao.insert(mp, StaffRole.ADMIN));
        }
    }

    private static void equipment() throws Exception {
        String[][] rows = {
            {"Treadmill T1", "Cardio", "GOOD", "AVAILABLE"},
            {"Treadmill T2", "Cardio", "FAIR", "IN_MAINTENANCE"},
            {"Rowing erg R1", "Cardio", "NEW", "AVAILABLE"},
            {"Assault bike A1", "Cardio", "GOOD", "AVAILABLE"},
            {"Power rack 1", "Strength", "GOOD", "AVAILABLE"},
            {"Power rack 2", "Strength", "GOOD", "AVAILABLE"},
            {"Cable crossover", "Strength", "FAIR", "AVAILABLE"},
            {"Leg press", "Strength", "GOOD", "IN_MAINTENANCE"},
            {"Dumbbell set 2-40", "Free weights", "GOOD", "AVAILABLE"},
            {"Trap bar", "Free weights", "NEW", "AVAILABLE"},
            {"Sled track", "Conditioning", "FAIR", "AVAILABLE"},
            {"Battle ropes", "Conditioning", "FAIR", "IN_MAINTENANCE"},
            {"Boxing bag B1", "Boxing", "GOOD", "AVAILABLE"},
            {"Boxing ring", "Boxing", "GOOD", "AVAILABLE"},
        };
        EquipmentDao dao = new EquipmentDao();
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i];
            Equipment e = new Equipment(0, r[0], r[1],
                    LocalDate.now().minusMonths(8L + i).format(DATE),
                    EquipmentCondition.valueOf(r[2]), EquipmentStatus.valueOf(r[3]),
                    LocalDate.now().minusDays(10L + i * 4).format(DATE));
            attempt("equipment " + r[0], () -> dao.insert(e));
        }
    }
}
