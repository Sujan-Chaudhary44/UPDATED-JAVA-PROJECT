package assignment;

import java.io.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

public class UserDatabase {
    // ==== File storage ====
    private final String filePath;
    private final Map<String, User> users = new HashMap<>();

    // ==== MySQL settings (edit if needed) ====
    private String DB_URL  = "jdbc:mysql://localhost:3306/assignment_db?useSSL=false&allowPublicKeyRetrieval=true";
    private String DB_USER = "root";
    private String DB_PASS = "Test@123";

    // Constructors
    public UserDatabase(String filePath) {
        this.filePath = filePath;
        init();
    }
    public UserDatabase(String filePath, String url, String user, String pass) {
        this.filePath = filePath;
        if (url != null)  this.DB_URL = url;
        if (user != null) this.DB_USER = user;
        if (pass != null) this.DB_PASS = pass;
        init();
    }

    private void init() {
        // Auto-create DB if missing
        createDatabaseIfMissing();

        // File first (so we have something even if DB is down)
        loadFromFile();

        // Then DB (override duplicates with DB values)
        try {
            ensureUsersTable();
            loadFromMySQL();
        } catch (Exception e) {
            System.out.println("MySQL not ready (continuing with file only): " + e.getMessage());
        }

        // Persist the merged view back to file so both stay in sync
        saveAllToFile();
    }

    // Auto-create DB if not exists
    private void createDatabaseIfMissing() {
        String baseUrl = DB_URL.replace("/assignment_db", "/"); // remove DB name
        try (Connection c = DriverManager.getConnection(baseUrl, DB_USER, DB_PASS);
             Statement st = c.createStatement()) {
            st.execute("CREATE DATABASE IF NOT EXISTS assignment_db");
        } catch (SQLException e) {
            System.out.println("Could not create database: " + e.getMessage());
        }
    }

    // ---------- FILE I/O ----------
    private void loadFromFile() {
        File file = new File(filePath);
        if (!file.exists()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                if (first && line.toLowerCase().startsWith("username,")) { first = false; continue; }
                first = false;
                User u = User.fromCSV(line);
                if (u != null) users.put(u.getUsername(), u);
            }
        } catch (IOException e) {
            System.out.println("Error loading users from file: " + e.getMessage());
        }
    }

    private void saveAllToFile() {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(filePath))) {
            bw.write("username,passwordHash,locked,failedAttempts,createdAt");
            bw.newLine();
            for (User u : users.values()) {
                bw.write(u.toCSV());
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Error saving users to file: " + e.getMessage());
        }
    }

    // ---------- MySQL ----------
    private void ensureUsersTable() throws SQLException {
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS users (
                  username       VARCHAR(50) PRIMARY KEY,
                  password_hash  VARCHAR(88) NOT NULL,
                  failed_attempts INT DEFAULT 0,
                  locked          BOOLEAN DEFAULT FALSE,
                  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP
                )
            """);
        }
    }

    private void loadFromMySQL() {
        String sql = "SELECT username, password_hash, failed_attempts, locked, created_at FROM users";
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String u = rs.getString("username");
                String hash = rs.getString("password_hash");
                int attempts = rs.getInt("failed_attempts");
                boolean locked = rs.getBoolean("locked");
                Timestamp ts = rs.getTimestamp("created_at");
                LocalDateTime created = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
                users.put(u, User.fromStored(u, hash, locked, attempts, created));
            }
        } catch (SQLException e) {
            System.out.println("Error loading users from MySQL: " + e.getMessage());
        }
    }

    private void upsertToMySQL(User u) {
        String sql = """
            INSERT INTO users (username, password_hash, failed_attempts, locked, created_at)
            VALUES (?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
              password_hash = VALUES(password_hash),
              failed_attempts = VALUES(failed_attempts),
              locked = VALUES(locked)
        """;
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, u.getUsername());
            ps.setString(2, u.getPasswordHash());
            ps.setInt(3, u.getFailedAttempts());
            ps.setBoolean(4, u.isLocked());
            ps.setTimestamp(5, java.sql.Timestamp.valueOf(u.getCreatedAt()));
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("MySQL upsert failed (continuing with file): " + e.getMessage());
        }
    }

    // ---------- PUBLIC API ----------
    public boolean isRegistered(String username) {
        return users.containsKey(username);
    }

    public void registerUser(String username, String plainPassword) {
        if (isRegistered(username)) return;
        User u = new User(username, plainPassword);
        users.put(username, u);
        saveAllToFile();
        upsertToMySQL(u);
    }

    public User getUser(String username) {
        return users.get(username);
    }

    public void updateUser(User user) {
        users.put(user.getUsername(), user);
        saveAllToFile();
        upsertToMySQL(user);
    }
}
