package ats.persistence;

import ats.registry.ActivityLog;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maps activity log entries to and from SQLite rows. */
public final class ActivityLogMapper {
    private final Database database;

    public ActivityLogMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public List<ActivityLog.Entry> findAll() {
        String sql = """
                SELECT timestamp, operation, outcome, detail
                FROM activity_log
                ORDER BY entry_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<ActivityLog.Entry> entries = new ArrayList<>();
            while (rows.next()) {
                entries.add(new ActivityLog.Entry(
                        LocalDateTime.parse(rows.getString("timestamp")),
                        rows.getString("operation"),
                        rows.getString("outcome"),
                        rows.getString("detail")));
            }
            return entries;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load activity log from SQLite", e);
        }
    }

    public void insert(ActivityLog.Entry entry) {
        String sql = "INSERT INTO activity_log(timestamp, operation, outcome, detail) VALUES(?, ?, ?, ?)";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, entry.timestamp().toString());
            statement.setString(2, entry.operation());
            statement.setString(3, entry.outcome());
            statement.setString(4, entry.detail());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save activity log entry to SQLite", e);
        }
    }
}
