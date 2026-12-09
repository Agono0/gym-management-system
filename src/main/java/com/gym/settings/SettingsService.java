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

public final class SettingsService {

    private static final SettingsService INSTANCE = new SettingsService();

    private final Map<String, String> stored = new HashMap<>();

    private boolean loaded;

    private SettingsService() {
    }

    public static SettingsService get() {
        return INSTANCE;
    }

    public synchronized String value(String key) {
        SettingDefinition definition = SettingsRegistry.require(key);
        ensureLoaded();
        return stored.getOrDefault(key, definition.defaultValue());
    }

    public String gymName() {
        return value(SettingsRegistry.GYM_NAME);
    }

    public String currencyCode() {
        return value(SettingsRegistry.CURRENCY_CODE);
    }

    public String receiptPrefix() {
        return value(SettingsRegistry.RECEIPT_PREFIX);
    }

    public synchronized void set(String key, String raw, StaffRole actor)
            throws ValidationException, DatabaseException {
        SettingDefinition definition = SettingsRegistry.require(key);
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

    public synchronized void reload() {
        stored.clear();
        loaded = false;
    }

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
