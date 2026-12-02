package com.gym.tools;

import com.gym.util.DatabaseConnection;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Random;

/**
 * Dev-only database seeder for the QA lane: writes a realistic, populated {@code gym.db} so the
 * screen matrix renders with data instead of empty states.
 *
 * <p>Every screen in the app queries the real database through the DAOs (DECISIONS 77/78), so a
 * screenshot run against an empty database can only show empty states. This tool fills all
 * thirteen tables with a month of plausible activity around today: a roster with active,
 * inactive and expiring members, a week of confirmed and completed sessions, a live attendance
 * day, equipment in both states, paid and voided payments, eight weeks of progress records,
 * medical profiles with allergies, trainer subscriptions and next week's availability.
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

    private SeedGymDb() {
    }

    public static void main(String[] args) throws Exception {
        Path db = Path.of(args.length > 0 ? args[0] : "gym.db");
        if (db.toAbsolutePath().getParent() != null) {
            Files.createDirectories(db.toAbsolutePath().getParent());
        }
        Files.deleteIfExists(db);
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + db.toAbsolutePath());

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            DatabaseConnection.initializeDatabase();
            administrators(conn);
            trainers(conn);
            customers(conn);
            memberships(conn);
            programs(conn);
            availability(conn);
            subscriptions(conn);
            sessions(conn);
            attendance(conn);
            payments(conn);
            progress(conn);
            medical(conn);
            equipment(conn);
            conn.commit();
        }
        System.out.println("seeded " + db.toAbsolutePath());
    }

    private static String sha256(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static void administrators(Connection conn) throws Exception {
        String[][] rows = {
            {"Nour El-Sayed", "admin", "admin123", "ADMIN", "0100 111 2233", "nour@gym.example"},
            {"Hala Fathy", "manager", "mgr123", "MANAGER", "0100 222 3344", "hala@gym.example"},
            {"Omar Adel", "staff", "staff123", "STAFF", "0100 333 4455", "omar@gym.example"},
            {"Yara Sami", "oldstaff", "old123", "STAFF", "0100 444 5566", "yara@gym.example"},
        };
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO administrators (full_name, username, password_hash, role, phone, email,"
                        + " active, created_date) VALUES (?,?,?,?,?,?,?,?)")) {
            for (int i = 0; i < rows.length; i++) {
                String[] r = rows[i];
                ps.setString(1, r[0]);
                ps.setString(2, r[1]);
                ps.setString(3, sha256(r[2]));
                ps.setString(4, r[3]);
                ps.setString(5, r[4]);
                ps.setString(6, r[5]);
                ps.setInt(7, i == 3 ? 0 : 1);
                ps.setString(8, LocalDate.now().minusMonths(10 + i).format(DATE));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void trainers(Connection conn) throws Exception {
        String[][] rows = {
            {"Rami Nassar", "0101 200 1001", "rami@gym.example", "Strength and Conditioning", "9", "CSCS, CPT", "285"},
            {"Salma Hegazy", "0101 200 1002", "salma@gym.example", "HIIT and Conditioning", "6", "ACE-CPT", "240"},
            {"Karim Fouad", "0101 200 1003", "karim@gym.example", "Rehab and Mobility", "11", "FRC, CSCS", "310"},
            {"Dina Moustafa", "0101 200 1004", "dina@gym.example", "Yoga and Pilates", "7", "RYT-500", "220"},
            {"Youssef Amin", "0101 200 1005", "youssef@gym.example", "Boxing", "5", "USA Boxing L1", "205"},
            {"Mariam Adel", "0101 200 1006", "mariam@gym.example", "CrossFit", "4", "CF-L2", "215"},
        };
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO trainers (full_name, phone, email, specialization, experience_years,"
                        + " certifications, hire_date, hourly_rate) VALUES (?,?,?,?,?,?,?,?)")) {
            for (int i = 0; i < rows.length; i++) {
                String[] r = rows[i];
                ps.setString(1, r[0]);
                ps.setString(2, r[1]);
                ps.setString(3, r[2]);
                ps.setString(4, r[3]);
                ps.setInt(5, Integer.parseInt(r[4]));
                ps.setString(6, r[5]);
                ps.setString(7, LocalDate.now().minusMonths(14L - i * 2).format(DATE));
                ps.setDouble(8, Double.parseDouble(r[6]));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Names are the gym's own roster: mostly Arabic, a few Latin, as a Cairo front desk sees them. */
    private static final String[][] CUSTOMERS = {
        {"Ahmed Mostafa", "0100 555 1001", "ahmed.m@example.com", "MALE", "ACTIVE", "0"},
        {"منة الله سامي", "0100 555 1002", "menna.s@example.com", "FEMALE", "ACTIVE", "1"},
        {"يوسف عبد الرحمن", "0100 555 1003", "youssef.a@example.com", "MALE", "ACTIVE", "0"},
        {"Sara Ibrahim", "0100 555 1004", "sara.i@example.com", "FEMALE", "ACTIVE", "3"},
        {"محمد الشريف", "0100 555 1005", "mohamed.sh@example.com", "MALE", "ACTIVE", "1"},
        {"نور الدين حسن", "0100 555 1006", "nour.h@example.com", "MALE", "ACTIVE", "2"},
        {"Laila Fahmy", "0100 555 1007", "laila.f@example.com", "FEMALE", "ACTIVE", "3"},
        {"عمر خالد", "0100 555 1008", "omar.k@example.com", "MALE", "ACTIVE", "0"},
        {"هبة الله رمضان", "0100 555 1009", "heba.r@example.com", "FEMALE", "ACTIVE", "5"},
        {"Karim Nabil", "0100 555 1010", "karim.n@example.com", "MALE", "ACTIVE", "4"},
        {"أميرة فؤاد", "0100 555 1011", "amira.f@example.com", "FEMALE", "ACTIVE", "1"},
        {"Mostafa Adel", "0100 555 1012", "mostafa.a@example.com", "MALE", "ACTIVE", "2"},
        {"سلمى مجدي", "0100 555 1013", "salma.m@example.com", "FEMALE", "ACTIVE", "3"},
        {"حسام الدين علي", "0100 555 1014", "hossam.a@example.com", "MALE", "ACTIVE", "5"},
        {"Nada Sherif", "0100 555 1015", "nada.sh@example.com", "FEMALE", "ACTIVE", "4"},
        {"إسلام طارق", "0100 555 1016", "islam.t@example.com", "MALE", "ACTIVE", "0"},
        {"Rana Wagih", "0100 555 1017", "rana.w@example.com", "FEMALE", "ACTIVE", "2"},
        {"طارق سعيد", "0100 555 1018", "tarek.s@example.com", "MALE", "ACTIVE", "1"},
        {"منى عبد الله", "0100 555 1019", "mona.a@example.com", "FEMALE", "INACTIVE", "3"},
        {"Hazem Younis", "0100 555 1020", "hazem.y@example.com", "MALE", "INACTIVE", "0"},
        {"دعاء إبراهيم", "0100 555 1021", "doaa.i@example.com", "FEMALE", "ACTIVE", "4"},
        {"Ali Zaki", "0100 555 1022", "ali.z@example.com", "MALE", "ACTIVE", "5"},
        {"شيماء عبد الفتاح", "0100 555 1023", "shaimaa.a@example.com", "FEMALE", "INACTIVE", "2"},
        {"Bassem Hanna", "0100 555 1024", "bassem.h@example.com", "MALE", "ACTIVE", "1"},
    };

    private static void customers(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO customers (full_name, phone, email, address, date_of_birth, gender,"
                        + " emergency_name, emergency_phone, status, join_date, trainer_id)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            for (int i = 0; i < CUSTOMERS.length; i++) {
                String[] r = CUSTOMERS[i];
                ps.setString(1, r[0]);
                ps.setString(2, r[1]);
                ps.setString(3, r[2]);
                ps.setString(4, "القاهرة، مدينة نصر");
                ps.setString(5, LocalDate.now().minusYears(19 + (i % 22)).format(DATE));
                ps.setString(6, r[3]);
                ps.setString(7, "أسرة " + r[0]);
                ps.setString(8, "0100 999 " + (1000 + i));
                ps.setString(9, r[4]);
                ps.setString(10, LocalDate.now().minusDays(20L + i * 9).format(DATE));
                ps.setInt(11, 1 + (i % 6));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void memberships(Connection conn) throws Exception {
        // PlanType.YEARLY, not "ANNUAL": the app stores PlanType.name(), and a value it does not
        // know used to be read as MONTHLY, which inflated the monthly bucket and emptied yearly.
        String[] plans = {"MONTHLY", "QUARTERLY", "YEARLY", "MONTHLY", "QUARTERLY"};
        double[] prices = {850, 2300, 7800, 850, 2300};
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO memberships (customer_id, plan, price, start_date, end_date, status,"
                        + " frozen_days) VALUES (?,?,?,?,?,?,?)")) {
            for (int i = 0; i < CUSTOMERS.length; i++) {
                int planIndex = i % plans.length;
                LocalDate start = LocalDate.now().minusDays(30L + (i % 7) * 15);
                LocalDate end = start.plusMonths(plans[planIndex].equals("YEARLY") ? 12 : planIndex == 1 ? 3 : 1);
                String status = "ACTIVE";
                int frozenDays = 0;
                if (i % 11 == 7) {
                    status = "EXPIRED";                                  // lapsed membership
                } else if (i % 9 == 4) {
                    end = LocalDate.now().plusDays(3);                   // expiring this week
                } else if (i % 13 == 5) {
                    status = "FROZEN";
                    frozenDays = 14;
                } else if (CUSTOMERS[i][4].equals("INACTIVE")) {
                    status = "EXPIRED";
                }
                ps.setInt(1, i + 1);
                ps.setString(2, plans[planIndex]);
                ps.setDouble(3, prices[planIndex]);
                ps.setString(4, start.format(DATE));
                ps.setString(5, end.format(DATE));
                ps.setString(6, status);
                ps.setInt(7, frozenDays);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void programs(Connection conn) throws Exception {
        String[][] rows = {
            {"Hypertrophy block A", "Bench 4x8 @ RIR 2; Row 4x8; Pull-up 3xAMRAP; Squat 4x8; RDL 3x10", "1"},
            {"Hypertrophy block A", "Bench 4x9 @ RIR 1; Row 4x9; Pull-up 3xAMRAP; Squat 4x9; RDL 3x8", "2"},
            {"VBT strength", "Back squat 5x3 @ 0.55 m/s; Bench 5x2 @ 0.45 m/s; Trap-bar jump 4x3", "1"},
            {"Conditioning base", "Row 5x500m; Bike 12min Z2; Sled push 6x20m", "1"},
            {"Rehab: shoulder", "Band ER 3x15; Face pull 3x15; Scap pull-up 3x10", "1"},
            {"Mobility reset", "90/90 flow 8min; Couch stretch 3x60s; Thoracic opener 3x10", "1"},
        };
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO workout_programs (customer_id, creator_trainer_id, name, exercises,"
                        + " version, created_date) VALUES (?,?,?,?,?,?)")) {
            for (int i = 0; i < rows.length; i++) {
                String[] r = rows[i];
                ps.setInt(1, 1 + (i * 3) % CUSTOMERS.length);
                ps.setInt(2, 1 + (i % 6));
                ps.setString(3, r[0]);
                ps.setString(4, r[1]);
                ps.setInt(5, Integer.parseInt(r[2]));
                ps.setString(6, LocalDate.now().minusDays(12L + i * 6).format(DATE));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void availability(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO trainer_availability (trainer_id, slot_date, start_time, end_time,"
                        + " max_customers, status) VALUES (?,?,?,?,?,?)")) {
            for (int t = 1; t <= 6; t++) {
                for (int d = 0; d < 7; d++) {
                    LocalDate day = LocalDate.now().plusDays(d);
                    for (int slot = 0; slot < 4; slot++) {
                        LocalTime start = LocalTime.of(8 + slot * 3, 0);
                        int max = 1 + (slot % 3);
                        String status = (d == 1 && slot == 2) ? "FULL" : "OPEN";
                        ps.setInt(1, t);
                        ps.setString(2, day.format(DATE));
                        ps.setString(3, start.toString());
                        ps.setString(4, start.plusHours(1).toString());
                        ps.setInt(5, max);
                        ps.setString(6, status);
                        ps.addBatch();
                    }
                }
            }
            ps.executeBatch();
        }
    }

    private static void subscriptions(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO trainer_subscriptions (customer_id, trainer_id, start_date, end_date,"
                        + " rate_per_period, status) VALUES (?,?,?,?,?,?)")) {
            for (int i = 0; i < 12; i++) {
                LocalDate start = LocalDate.now().minusDays(10L + i * 7);
                ps.setInt(1, 1 + i);
                ps.setInt(2, 1 + (i % 6));
                ps.setString(3, start.format(DATE));
                ps.setString(4, start.plusMonths(1).format(DATE));
                ps.setDouble(5, 1200 + (i % 4) * 150);
                ps.setString(6, i % 7 == 3 ? "EXPIRED" : "ACTIVE");
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void sessions(Connection conn) throws Exception {
        String[] statuses = {"CONFIRMED", "COMPLETED", "CONFIRMED", "CANCELLED", "COMPLETED", "NO_SHOW"};
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO sessions (customer_id, trainer_id, session_date, start_time, duration_min,"
                        + " status, availability_id, subscription_id, price, cancel_reason, session_notes)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            // Rule 17 is enforced by SessionDao on every write; the seeder bypassed it and could
            // create a slot holding 2 of 1. Track the room left per slot so the fixture cannot
            // represent a state the application forbids.
            // Room per slot, keyed by coach and date: a session may only take a slot belonging to
            // its own coach on its own day, or the agenda and the staff cards count it on the
            // wrong date.
            java.util.Map<String, java.util.List<Integer>> slotsByCoachDay = new java.util.LinkedHashMap<>();
            java.util.Map<Integer, Integer> slotRoom = new java.util.LinkedHashMap<>();
            try (java.sql.Statement st = conn.createStatement();
                 java.sql.ResultSet rs = st.executeQuery(
                         "SELECT id, trainer_id, slot_date, max_customers FROM trainer_availability"
                                 + " ORDER BY slot_date, id")) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    slotRoom.put(id, rs.getInt(4));
                    slotsByCoachDay
                            .computeIfAbsent(rs.getInt(2) + "|" + rs.getString(3),
                                    key -> new java.util.ArrayList<>())
                            .add(id);
                }
            }
            int n = 0;
            int ps1Trainer = 0;
            for (int dayOffset = -6; dayOffset <= 6; dayOffset++) {
                LocalDate day = LocalDate.now().plusDays(dayOffset);
                int perDay = dayOffset == 0 ? 8 : 4;
                for (int k = 0; k < perDay; k++) {
                    String status = dayOffset < 0 ? "COMPLETED" : statuses[n % statuses.length];
                    ps.setInt(1, 1 + (n * 5) % CUSTOMERS.length);
                    ps1Trainer = 1 + (n % 6);
                    ps.setInt(2, ps1Trainer);
                    ps.setString(3, day.format(DATE));
                    ps.setString(4, LocalTime.of(8 + (k % 8), (k % 2) * 30).toString());
                    ps.setInt(5, 60);
                    ps.setString(6, status);
                    ps.setObject(7, slotFor(status, ps1Trainer, day, slotRoom, slotsByCoachDay),
                            java.sql.Types.INTEGER);
                    if (status.equals("COMPLETED")) {
                        ps.setInt(8, 1 + (n % 12));
                    } else {
                        ps.setNull(8, java.sql.Types.INTEGER);
                    }
                    ps.setDouble(9, 200 + (n % 5) * 25);
                    ps.setString(10, status.equals("CANCELLED") ? "ألغى العميل قبل الموعد" : null);
                    ps.setString(11, status.equals("COMPLETED") ? "أداء جيد، زد الحمل 2.5 كجم" : null);
                    ps.addBatch();
                    n++;
                }
            }
            ps.executeBatch();
        }
    }

    /**
     * The slot a session belongs to: a CONFIRMED session takes the first slot with room left and
     * the room is consumed; anything else, or a day whose slots are all full, is left unattached
     * rather than overfilling a slot.
     */
    private static Integer slotFor(String status, int trainerId, LocalDate day,
                                   java.util.Map<Integer, Integer> slotRoom,
                                   java.util.Map<String, java.util.List<Integer>> slotsByCoachDay) {
        // A completed session held a slot too, so it carries one; only CONFIRMED consumes room,
        // because rule 17 counts CONFIRMED when it decides whether a slot is full.
        if (status.equals("COMPLETED")) {
            for (Integer slotId : slotsByCoachDay.getOrDefault(trainerId + "|" + day,
                    java.util.List.of())) {
                return slotId;
            }
            return null;
        }
        if (!status.equals("CONFIRMED")) {
            return null;
        }
        for (Integer slotId : slotsByCoachDay.getOrDefault(trainerId + "|" + day,
                java.util.List.of())) {
            if (slotRoom.getOrDefault(slotId, 0) > 0) {
                slotRoom.put(slotId, slotRoom.get(slotId) - 1);
                return slotId;
            }
        }
        return null;
    }

    private static void attendance(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO attendance (customer_id, attendance_date, check_in, check_out)"
                        + " VALUES (?,?,?,?)")) {
            LocalDate today = LocalDate.now();
            for (int i = 0; i < 11; i++) {
                ps.setInt(1, 1 + i);
                ps.setString(2, today.format(DATE));
                ps.setString(3, LocalTime.of(7 + (i % 9), (i * 7) % 60).toString());
                ps.setString(4, i < 7 ? LocalTime.of(9 + (i % 8), (i * 11) % 60).toString() : null);
                ps.addBatch();
            }
            for (int d = 1; d <= 6; d++) {
                for (int i = 0; i < 6; i++) {
                    ps.setInt(1, 1 + (i * 3 + d) % CUSTOMERS.length);
                    ps.setString(2, today.minusDays(d).format(DATE));
                    ps.setString(3, LocalTime.of(7 + (i % 10), 15).toString());
                    ps.setString(4, LocalTime.of(9 + (i % 9), 45).toString());
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private static void payments(Connection conn) throws Exception {
        String[] methods = {"CASH", "CARD"};
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO payments (customer_id, membership_id, subscription_id, session_id, amount,"
                        + " method, payment_date, receipt_no, voided, void_reason, voided_date,"
                        + " previous_amount) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)")) {
            for (int i = 0; i < 26; i++) {
                boolean voided = i % 9 == 5;
                ps.setInt(1, 1 + (i * 3) % CUSTOMERS.length);
                ps.setInt(2, 1 + (i % CUSTOMERS.length));
                ps.setInt(3, i % 4 == 0 ? 1 + (i % 12) : 0);
                ps.setInt(4, i % 6 == 0 ? 1 + i : 0);
                ps.setDouble(5, 200 + (i % 7) * 150);
                ps.setString(6, methods[i % 2]);
                ps.setString(7, LocalDate.now().minusDays(i % 30).format(DATE));
                ps.setString(8, String.format("REC-%04d", 1001 + i));
                ps.setInt(9, voided ? 1 : 0);
                ps.setString(10, voided ? "أُدخل المبلغ مرتين" : null);
                ps.setString(11, voided ? LocalDate.now().minusDays(2).format(DATE) : null);
                ps.setDouble(12, voided ? 200 + (i % 7) * 150 : 0);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void progress(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO progress_records (customer_id, record_date, weight_kg, body_fat_pct,"
                        + " measurements, target_weight_kg, notes) VALUES (?,?,?,?,?,?,?)")) {
            for (int c = 1; c <= 8; c++) {
                double weight = 68 + c * 3.5;
                double fat = 26 - c * 0.6;
                for (int week = 0; week < 8; week++) {
                    ps.setInt(1, c);
                    ps.setString(2, LocalDate.now().minusWeeks(7L - week).format(DATE));
                    ps.setDouble(3, Math.round((weight - week * 0.6) * 10) / 10.0);
                    ps.setDouble(4, Math.round((fat - week * 0.35) * 10) / 10.0);
                    ps.setString(5, "صدر " + (98 + c) + "، خصر " + (84 - week) + "، ذراع " + (34 + c % 3));
                    ps.setDouble(6, weight - 6);
                    ps.setString(7, week == 7 ? "أسبوع جيد، النوم أفضل" : null);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private static void medical(Connection conn) throws Exception {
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
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO medical_profiles (customer_id, blood_type, conditions, allergies,"
                        + " medications, injuries, doctor_name, doctor_phone, notes, updated_date)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?)")) {
            for (int i = 0; i < rows.length; i++) {
                String[] r = rows[i];
                ps.setInt(1, i + 1);
                ps.setString(2, r[0]);
                ps.setString(3, r[1]);
                ps.setString(4, r[2]);
                ps.setString(5, r[3]);
                ps.setString(6, r[4]);
                ps.setString(7, r[5]);
                ps.setString(8, r[5].isEmpty() ? "" : "0100 777 " + (2000 + i));
                ps.setString(9, "");
                ps.setString(10, LocalDate.now().minusDays(5L + i * 3).format(DATE));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void equipment(Connection conn) throws Exception {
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
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO equipment (name, category, purchase_date, condition, status,"
                        + " last_maintenance) VALUES (?,?,?,?,?,?)")) {
            for (int i = 0; i < rows.length; i++) {
                String[] r = rows[i];
                ps.setString(1, r[0]);
                ps.setString(2, r[1]);
                ps.setString(3, LocalDate.now().minusMonths(8 + i).format(DATE));
                ps.setString(4, r[2]);
                ps.setString(5, r[3]);
                ps.setString(6, LocalDate.now().minusDays(10L + i * 4).format(DATE));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
