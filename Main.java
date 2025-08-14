package assignment;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        // You can also pass custom DB creds here using the 4-arg constructors if needed.
        UserDatabase db = new UserDatabase("users.csv");
        LoginHistory history = new LoginHistory("login_history.csv");

        Scanner sc = new Scanner(System.in);

        while (true) {
            System.out.println("\n==== User System ====");
            System.out.println("1. Register");
            System.out.println("2. Login");
            System.out.println("3. Show Login History");
            System.out.println("4. Export Login History");
            System.out.println("5. Exit");
            System.out.print("Choose option: ");
            String choice = sc.nextLine().trim();

            if (choice.equals("1")) {
                System.out.print("Enter username: ");
                String username = sc.nextLine().trim();
                if (username.isEmpty()) {
                    System.out.println("Username cannot be empty.");
                    continue;
                }
                if (db.isRegistered(username)) {
                    System.out.println("User already registered. Try login.");
                } else {
                    System.out.print("Enter password: ");
                    String password = sc.nextLine();
                    if (password.isEmpty()) {
                        System.out.println("Password cannot be empty.");
                        continue;
                    }
                    db.registerUser(username, password);
                    System.out.println("Registration successful!");
                }

            } else if (choice.equals("2")) {
                System.out.print("Enter username: ");
                String username = sc.nextLine().trim();
                User u = db.getUser(username);

                if (u == null) {
                    System.out.println("No such user. Please register first.");
                    history.recordLogin(username, false);
                } else {
                    if (u.isLocked()) {
                        System.out.println("Account is locked due to too many failed attempts.");
                        history.recordLogin(username, false);
                        continue;
                    }
                    System.out.print("Enter password: ");
                    String password = sc.nextLine();
                    if (u.checkPassword(password)) {
                        db.updateUser(u); // resets attempts in storage(s)
                        System.out.println("Welcome, " + u.getUsername() + "!");
                        history.recordLogin(username, true);
                    } else {
                        db.updateUser(u); // persists attempts/lock
                        history.recordLogin(username, false);
                        if (u.isLocked()) {
                            System.out.println("Too many wrong attempts. Account locked.");
                        } else {
                            System.out.println("Wrong password. Attempts so far: " + u.getFailedAttempts());
                        }
                    }
                }

            } else if (choice.equals("3")) {
                history.printHistory();

            } else if (choice.equals("4")) {
                System.out.print("Enter file path to export (e.g., export.csv): ");
                String exportPath = sc.nextLine().trim();
                if (exportPath.isEmpty()) {
                    System.out.println("Path cannot be empty.");
                } else {
                    history.exportHistory(exportPath);
                }

            } else if (choice.equals("5")) {
                System.out.println("Exiting...");
                break;

            } else {
                System.out.println("Invalid option.");
            }
        }

        sc.close();
    }
}
