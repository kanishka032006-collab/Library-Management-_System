package com.example.library;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;

final class Database {
    private static final String URL = "jdbc:sqlite:data/library.db";
    private static final int HASH_ITERATIONS = 120_000;

    private Database() {
    }

    static Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(URL);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    static void initialize() throws Exception {
        java.nio.file.Files.createDirectories(java.nio.file.Path.of("data"));
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS admins (
                        username TEXT PRIMARY KEY,
                        salt TEXT NOT NULL,
                        password_hash TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL COLLATE NOCASE UNIQUE
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS books (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        isbn TEXT NOT NULL UNIQUE,
                        title TEXT NOT NULL,
                        author TEXT NOT NULL,
                        category_id INTEGER NOT NULL REFERENCES categories(id),
                        total_copies INTEGER NOT NULL CHECK (total_copies >= 0)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS loans (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        book_id INTEGER NOT NULL REFERENCES books(id),
                        student_id TEXT NOT NULL,
                        student_name TEXT NOT NULL,
                        issue_date TEXT NOT NULL,
                        due_date TEXT NOT NULL,
                        return_date TEXT,
                        fine REAL NOT NULL DEFAULT 0 CHECK (fine >= 0)
                    )
                    """);
            statement.execute("CREATE INDEX IF NOT EXISTS loans_active_book ON loans(book_id, return_date)");
            statement.execute("CREATE INDEX IF NOT EXISTS loans_history ON loans(issue_date, return_date)");
        }
        seedAdmin();
    }

    static boolean authenticate(String username, char[] password) throws Exception {
        try (Connection connection = connect();
             var query = connection.prepareStatement("SELECT salt, password_hash FROM admins WHERE username = ?")) {
            query.setString(1, username.trim());
            try (var result = query.executeQuery()) {
                if (!result.next()) {
                    return false;
                }
                byte[] salt = Base64.getDecoder().decode(result.getString("salt"));
                byte[] expected = Base64.getDecoder().decode(result.getString("password_hash"));
                byte[] actual = hash(password, salt);
                return MessageDigest.isEqual(expected, actual);
            }
        }
    }

    static void changePassword(String username, char[] currentPassword, char[] newPassword) throws Exception {
        if (newPassword.length < 8) {
            throw new IllegalArgumentException("New password must contain at least 8 characters.");
        }
        if (!authenticate(username, currentPassword)) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] passwordHash = hash(newPassword, salt);
        try (Connection connection = connect();
             var update = connection.prepareStatement(
                     "UPDATE admins SET salt = ?, password_hash = ? WHERE username = ?")) {
            update.setString(1, Base64.getEncoder().encodeToString(salt));
            update.setString(2, Base64.getEncoder().encodeToString(passwordHash));
            update.setString(3, username);
            if (update.executeUpdate() != 1) {
                throw new SQLException("Administrator account no longer exists.");
            }
        }
    }

    private static void seedAdmin() throws Exception {
        try (Connection connection = connect();
             var query = connection.prepareStatement("SELECT 1 FROM admins WHERE username = 'admin'");
             var result = query.executeQuery()) {
            if (result.next()) {
                return;
            }
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = hash("admin123".toCharArray(), salt);
        try (Connection connection = connect();
             var insert = connection.prepareStatement(
                     "INSERT OR IGNORE INTO admins(username, salt, password_hash) VALUES('admin', ?, ?)")) {
            insert.setString(1, Base64.getEncoder().encodeToString(salt));
            insert.setString(2, Base64.getEncoder().encodeToString(hash));
            insert.executeUpdate();
        }
    }

    private static byte[] hash(char[] password, byte[] salt) throws Exception {
        var spec = new javax.crypto.spec.PBEKeySpec(password, salt, HASH_ITERATIONS, 256);
        try {
            return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
