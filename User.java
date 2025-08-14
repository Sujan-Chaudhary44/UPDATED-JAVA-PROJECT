package assignment;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.time.LocalDateTime;

public class User {
    private String username;
    private String passwordHash;
    private boolean locked;
    private int failedAttempts;
    private LocalDateTime createdAt;

    // Create from plain password (used when registering from UI)
    public User(String username, String plainPassword) {
        this.username = username;
        this.passwordHash = hashPassword(plainPassword);
        this.locked = false;
        this.failedAttempts = 0;
        this.createdAt = LocalDateTime.now();
    }

    // Factory for loading from storage (CSV or DB)
    public static User fromStored(String username, String passwordHash,
                                  boolean locked, int failedAttempts,
                                  LocalDateTime createdAt) {
        User u = new User(username, "temp");
        u.passwordHash = passwordHash;
        u.locked = locked;
        u.failedAttempts = failedAttempts;
        u.createdAt = createdAt != null ? createdAt : LocalDateTime.now();
        return u;
    }

    public String getUsername() { return username; }
    public boolean isLocked() { return locked; }
    public int getFailedAttempts() { return failedAttempts; }
    public String getPasswordHash() { return passwordHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public boolean checkPassword(String plainPassword) {
        if (locked) return false;
        String hashed = hashPassword(plainPassword);
        boolean ok = passwordHash.equals(hashed);
        if (ok) {
            resetFailedAttempts();
        } else {
            incrementFailedAttempts();
        }
        return ok;
    }

    private void incrementFailedAttempts() {
        failedAttempts++;
        if (failedAttempts >= 3) {
            lockAccount();
        }
    }

    public void resetFailedAttempts() {
        failedAttempts = 0;
    }

    public void lockAccount() {
        locked = true;
    }

    // Simple SHA-256 + Base64 (good enough for assignment demo)
    public static String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Hashing algorithm not available", e);
        }
    }

    // CSV serialization
    public String toCSV() {
        return username + "," + passwordHash + "," + locked + "," + failedAttempts + "," + createdAt;
    }

    // CSV parsing helper
    public static User fromCSV(String line) {
        if (line == null || line.trim().isEmpty()) return null;
        String[] p = line.split(",", -1);
        if (p.length < 5) return null;
        String u = p[0];
        String hash = p[1];
        boolean locked = Boolean.parseBoolean(p[2]);
        int attempts = Integer.parseInt(p[3]);
        LocalDateTime ts = LocalDateTime.parse(p[4]);
        return fromStored(u, hash, locked, attempts, ts);
    }
}
