package com.gym.settings;

import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.security.Permissions;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * The one place the app reads a stored setting.
 *
 * <p>An empty table is not a missing configuration: every key answers with the value the app used
 * before the table existed ({@link SettingDefinition#defaultValue()}), so a fresh database and a
 * fully configured one behave identically until an admin changes something.
 *
 * <p>Values are cached after the first read because the money format asks for the currency marker
 * on every amount it draws. {@link #reload()} is what makes a write visible: the settings screen
 * calls it after saving, and {@link DatabaseConnection#initializeDatabase()} calls it once the
 * table exists, so a value can never be missed because it was read a moment before the table was
 * created.
 *
 * <p>Writing needs an {@link StaffRole#ADMIN}: a manager reads these rows and cannot change them,
 * which is the difference between a setting and a suggestion.
 */
public final class SettingsService {

    private static final SettingsService INSTANCE = new SettingsService();

    /** What is actually stored, keyed by setting key. */
    private final Map<String, String> stored = new HashMap<>();

    /** Whether {@link #stored} has been filled from the table at least once. */
    private boolean loaded;

    private SettingsService() {
    }

    /** The service the app uses. */
    public static SettingsService get() {
        return INSTANCE;
    }

    /**
     * The value in force for a setting: what is stored, or its default when nothing is.
     *
     * @param key the setting key
     * @return the value in force
     * @throws IllegalArgumentException when the key is not a setting
     */
    public synchronized String value(String key) {
        SettingDefinition definition = SettingsRegistry.require(key);
        ensureLoaded();
        return stored.getOrDefault(key, definition.defaultValue());
    }

    /** The gym's own name, as it appears on its documents. */
    public String gymName() {
        return value(SettingsRegistry.GYM_NAME);
    }

    /** The marker in front of every amount. */
    public String currencyCode() {
        return value(SettingsRegistry.CURRENCY_CODE);
    }

    /** The prefix of every receipt number the register issues. */
    public String receiptPrefix() {
        return value(SettingsRegistry.RECEIPT_PREFIX);
    }

    /**
     * Stores a value, if the operator may set it and the value passes the setting's own rules.
     *
     * @param key the setting key
     * @param raw what the admin typed
     * @param actor the signed-in operator's role
     * @throws ValidationException when the role may not write, or the value is not acceptable
     * @throws DatabaseException when the value cannot be written to the database
     */
    public synchronized void set(String key, String raw, StaffRole actor)
            throws ValidationException, DatabaseException {
        SettingDefinition definition = SettingsRegistry.require(key);
        // Who may change a setting is the matrix's answer, not a comparison written here. Both the
        // role the caller names and the operator actually signed in must hold SETTINGS_WRITE, so a
        // caller cannot widen its own claim and a screen cannot drift from the service.
        if (!Permissions.allows(actor, Permission.SETTINGS_WRITE)
                || !Permissions.allows(Permission.SETTINGS_WRITE)) {
            throw new ValidationException("settings.error.readOnly");
        }
        String clean;
        try {
            clean = definition.normalize(raw);
        } catch (IllegalArgumentException refusal) {
            throw new ValidationException(refusal.getMessage());
        }
        String operator = SessionContext.name() == null ? "unknown" : SessionContext.name();
        try (Connection conn = DatabaseConnection.getConnection();
                PreparedStatement upsert = conn.prepareStatement(
                        "INSERT INTO app_setting (key, value, updated_by, updated_at) VALUES (?, ?, ?, ?)"
                                + " ON CONFLICT(key) DO UPDATE SET value = excluded.value,"
                                + " updated_by = excluded.updated_by, updated_at = excluded.updated_at")) {
            upsert.setString(1, key);
            upsert.setString(2, clean);
            upsert.setString(3, operator);
            upsert.setString(4, LocalDateTime.now().toString());
            upsert.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Failed to save setting " + key, e);
        }
        stored.put(key, clean);
    }

    /** Forgets what was read, so the next read goes back to the table. */
    public synchronized void reload() {
        stored.clear();
        loaded = false;
    }

    /**
     * Fills the cache once. A database that is not ready yet (no file, no table) leaves the
     * defaults in force and marks the read done: {@link #reload()} after
     * {@link DatabaseConnection#initializeDatabase()} is what picks the stored values up, and
     * retrying a missing database on every amount drawn would cost a connection each time.
     */
    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        try (Connection conn = DatabaseConnection.getConnection();
                PreparedStatement select = conn.prepareStatement("SELECT key, value FROM app_setting");
                ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                stored.put(rows.getString("key"), rows.getString("value"));
            }
        } catch (DatabaseException | SQLException notReadyYet) {
            stored.clear();
        }
        loaded = true;
    }
}
