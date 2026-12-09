package com.gym.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gym.dao.PaymentDao;
import com.gym.exception.ValidationException;
import com.gym.model.StaffRole;
import com.gym.ui.Money;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The settings table has to be invisible until somebody uses it.
 *
 * <p>The first test is the whole safety of the change: with an empty table every accessor, the
 * money format and the receipt numbering must answer exactly what the app's hard-coded constants
 * answered before this table existed. If that test fails, a gym that never opens the settings
 * screen is running on different values than it did yesterday, which is the one outcome this
 * feature must never have.
 */
class SettingsServiceTest {

    private Path databaseFile;

    @BeforeEach
    void freshDatabase() throws Exception {
        databaseFile = Files.createTempFile("settings-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SettingsService.get().reload();
    }

    @AfterEach
    void dropDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        SettingsService.get().reload();
        Files.deleteIfExists(databaseFile);
    }

    @Test
    void emptyTableAnswersWithTheValuesTheAppShippedWith() {
        assertEquals(SettingsRegistry.DEFAULT_GYM_NAME, SettingsService.get().gymName());
        assertEquals(SettingsRegistry.DEFAULT_CURRENCY, SettingsService.get().currencyCode());
        assertEquals(SettingsRegistry.DEFAULT_RECEIPT_PREFIX, SettingsService.get().receiptPrefix());

        // The two readers that make the setting real, not just stored.
        assertEquals("EGP", Money.currency());
        assertEquals("EGP 1,234.50", Money.format(1234.5));
        assertEquals("REC-1001", PaymentDao.nextReceiptNumber(List.of()));
    }

    @Test
    void aStoredValueIsWhatTheAppActuallyReads() throws Exception {
        SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "SAR", StaffRole.ADMIN);
        SettingsService.get().set(SettingsRegistry.RECEIPT_PREFIX, "INV", StaffRole.ADMIN);
        SettingsService.get().set(SettingsRegistry.GYM_NAME, "Iron Yard", StaffRole.ADMIN);

        assertEquals("SAR", Money.currency());
        assertEquals("SAR 1,234.50", Money.format(1234.5));
        assertEquals("INV-1001", PaymentDao.nextReceiptNumber(List.of()));
        assertEquals("Iron Yard", SettingsService.get().gymName());
    }

    @Test
    void aStoredValueSurvivesAReload() throws Exception {
        SettingsService.get().set(SettingsRegistry.GYM_NAME, "Iron Yard", StaffRole.ADMIN);
        SettingsService.get().reload();
        assertEquals("Iron Yard", SettingsService.get().gymName());
    }

    @Test
    void aManagerReadsButCannotWrite() {
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "SAR", StaffRole.MANAGER));
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "SAR", StaffRole.STAFF));
        assertEquals(SettingsRegistry.DEFAULT_CURRENCY, SettingsService.get().currencyCode());
    }

    @Test
    void aValueOutsideTheSettingsOwnRulesIsRefused() {
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "egp", StaffRole.ADMIN));
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.CURRENCY_CODE, "EURO", StaffRole.ADMIN));
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.RECEIPT_PREFIX, "rec", StaffRole.ADMIN));
        assertThrows(ValidationException.class,
                () -> SettingsService.get().set(SettingsRegistry.GYM_NAME, "   ", StaffRole.ADMIN));
        assertEquals(SettingsRegistry.DEFAULT_CURRENCY, SettingsService.get().currencyCode());
    }

    @Test
    void aKeyThatIsNotASettingIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> SettingsRegistry.require("gym.made.up"));
        assertThrows(IllegalArgumentException.class, () -> SettingsService.get().value("gym.made.up"));
    }
}
