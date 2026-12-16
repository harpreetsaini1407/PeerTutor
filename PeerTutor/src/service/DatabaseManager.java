package service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Creates and opens the local SQLite database used by PeerTutor. */
public final class DatabaseManager {
    private static final String URL = "jdbc:sqlite:peertutor.db";

    private DatabaseManager() { }

    public static Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(URL);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    public static void initialize() throws SQLException {
        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    student_id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    department TEXT NOT NULL,
                    availability TEXT NOT NULL,
                    karma_balance INTEGER NOT NULL DEFAULT 50
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS user_skills (
                    student_id TEXT NOT NULL,
                    skill TEXT NOT NULL,
                    PRIMARY KEY (student_id, skill),
                    FOREIGN KEY (student_id) REFERENCES users(student_id) ON DELETE CASCADE
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS user_ratings (
                    rating_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    student_id TEXT NOT NULL,
                    rating REAL NOT NULL CHECK(rating >= 1 AND rating <= 5),
                    FOREIGN KEY (student_id) REFERENCES users(student_id) ON DELETE CASCADE
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS sessions (
                    session_id TEXT PRIMARY KEY,
                    tutor_id TEXT NOT NULL,
                    skill TEXT NOT NULL,
                    session_date TEXT NOT NULL,
                    session_time TEXT NOT NULL,
                    status TEXT NOT NULL,
                    rating_given REAL NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (tutor_id) REFERENCES users(student_id)
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS session_learners (
                    session_id TEXT NOT NULL,
                    learner_id TEXT NOT NULL,
                    PRIMARY KEY (session_id, learner_id),
                    FOREIGN KEY (session_id) REFERENCES sessions(session_id) ON DELETE CASCADE,
                    FOREIGN KEY (learner_id) REFERENCES users(student_id)
                )
                """);
            statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_schedule ON sessions(session_date, session_time, status)");
        }
    }
}
