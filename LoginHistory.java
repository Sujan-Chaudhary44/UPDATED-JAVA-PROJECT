package assignment;

import java.io.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class LoginHistory {
    // ==== File storage ====
    private final String filePath;
    private final List<String[]> rows = new ArrayList<>();
    private static final String[] HEADER = {"username","timestamp","result"};

    // ==== MySQL settings (edit if needed) ====
    private String DB_URL  = "jdbc:mysql://localhost:3306/assignment_db?useSSL=false&allowPublicKeyRetrieval=true";
    private String DB_USER = "root";
    private String DB_PASS = "Test@123";

    public LoginHistory(String filePath) {
        this.filePath = filePath;
        init();
    }
    public LoginHistory(String filePath, String url, String user, String pass) {
        this.filePath = filePath;
        if (url != null)  this.DB_URL = url;
        if (user != null) this.DB_USER = user;
        if (pass != null) this.DB_PASS = pass;
        init();
    }

    private void init() {
        // Auto-create DB if missing
        createDatabaseIfMissing();

        // Load file first
        loadFromFile();

        // Then DB (merge)
        try {
            ensureTable();
            loadFromMySQL();
        } catch (Exception e) {
            System.out.println("MySQL not ready for history (file only): " + e.getMessage());
        }

        // Re-save to file to keep a single source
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

    // ---------- FILE ----------
    private void loadFromFile() {
        File f = new File(filePath);
        if (!f.exists()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                if (first && line.toLowerCase().startsWith("username,")) { first = false; continue; }
                first = false;
                String[] p = line.split(",", -1);
                if (p.length >= 3) rows.add(new String[]{p[0], p[1], p[2]});
            }
        } catch (IOException e) {
            System.out.println("Error loading history file: " + e.getMessage());
        }
    }

    private void saveAllToFile() {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(filePath))) {
            bw.write(String.join(",", HEADER));
            bw.newLine();
            for (String[] r : rows) {
                bw.write(String.join(",", r));
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Error saving history file: " + e.getMessage());
        }
    }

    // ---------- MySQL ----------
    private void ensureTable() throws SQLException {
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS login_history (
                  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
                  username  VARCHAR(50),
                  ts        DATETIME,
                  result    VARCHAR(10)
                )
            """);
        }
    }

    private void loadFromMySQL() {
        String sql = "SELECT username, ts, result FROM login_history ORDER BY id ASC";
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String u = rs.getString("username");
                Timestamp ts = rs.getTimestamp("ts");
                String res = rs.getString("result");
                rows.add(new String[]{u, (ts != null ? ts.toLocalDateTime().toString() : ""), res});
            }
        } catch (SQLException e) {
            System.out.println("Error loading history from MySQL: " + e.getMessage());
        }
    }

    private void insertToMySQL(String username, boolean success, LocalDateTime when) {
        String sql = "INSERT INTO login_history (username, ts, result) VALUES (?, ?, ?)";
        try (Connection c = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setTimestamp(2, java.sql.Timestamp.valueOf(when));
            ps.setString(3, success ? "SUCCESS" : "FAIL");
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("MySQL history insert failed (continuing with file): " + e.getMessage());
        }
    }

    // ---------- PUBLIC API ----------
    public void recordLogin(String username, boolean success) {
        LocalDateTime now = LocalDateTime.now();
        rows.add(new String[]{username, now.toString(), success ? "SUCCESS" : "FAIL"});
        saveAllToFile();
        insertToMySQL(username, success, now);
    }

    public void exportHistory(String exportPath) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(exportPath))) {
            bw.write(String.join(",", HEADER));
            bw.newLine();
            for (String[] r : rows) {
                bw.write(String.join(",", r));
                bw.newLine();
            }
            System.out.println("Login history exported to: " + exportPath);
        } catch (IOException e) {
            System.out.println("Error exporting history: " + e.getMessage());
        }
    }

    public void printHistory() {
        if (rows.isEmpty()) {
            System.out.println("No login attempts yet.");
            return;
        }
        System.out.printf("%-15s | %-23s | %-7s%n", "Username", "Timestamp", "Result");
        System.out.println("-----------------+-------------------------+---------");
        for (String[] r : rows) {
            String user = r.length > 0 ? r[0] : "";
            String ts   = r.length > 1 ? r[1] : "";
            String res  = r.length > 2 ? r[2] : "";
            System.out.printf("%-15s | %-23s | %-7s%n", user, ts, res);
        }
    }
}
