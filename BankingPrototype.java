import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * BankingPrototype.java
 *
 * Single-file prototype implementing:
 *  - User registration
 *  - Account management (view/update)
 *  - Deposit / Withdrawal
 *  - Fund transfer between accounts
 *  - Account statements (transaction history)
 *  - Password protected login (SHA-256 hashed)
 *  - Basic persistence via Java serialization (bank_data.ser)
 *
 * Usage:
 *   javac BankingPrototype.java
 *   java BankingPrototype
 *
 * Data file: bank_data.ser (created in working directory)
 *
 * Note: This is a simple prototype for demonstration / learning purposes.
 */
public class BankingPrototype {

    // ---------- Models ----------
    static class Transaction implements Serializable {
        enum Type { DEPOSIT, WITHDRAWAL, TRANSFER_OUT, TRANSFER_IN }
        private final Type type;
        private final double amount;
        private final LocalDateTime timestamp;
        private final String note; // optional - e.g., to/from account number
        private final double resultingBalance;

        Transaction(Type type, double amount, double resultingBalance, String note) {
            this.type = type;
            this.amount = amount;
            this.timestamp = LocalDateTime.now();
            this.note = note;
            this.resultingBalance = resultingBalance;
        }

        @Override
        public String toString() {
            DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            return String.format("%s | %-12s | Amount: %.2f | Balance: %.2f | %s",
                    timestamp.format(f), type, amount, resultingBalance, (note == null ? "" : note));
        }
    }

    static class Account implements Serializable {
        private final String accountNumber;
        private double balance;
        private final List<Transaction> transactions = new ArrayList<>();

        Account(String accountNumber, double initialDeposit) {
            this.accountNumber = accountNumber;
            this.balance = initialDeposit;
            // record initial deposit as transaction if > 0
            if (initialDeposit > 0) {
                transactions.add(new Transaction(Transaction.Type.DEPOSIT, initialDeposit, balance, "Initial deposit"));
            }
        }

        String getAccountNumber() { return accountNumber; }
        double getBalance() { return balance; }

        synchronized void deposit(double amt) {
            balance += amt;
            transactions.add(new Transaction(Transaction.Type.DEPOSIT, amt, balance, null));
        }

        synchronized void withdraw(double amt) {
            balance -= amt;
            transactions.add(new Transaction(Transaction.Type.WITHDRAWAL, amt, balance, null));
        }

        synchronized void addTransaction(Transaction t) {
            transactions.add(t);
        }

        List<Transaction> getTransactions() {
            return Collections.unmodifiableList(transactions);
        }
    }

    static class User implements Serializable {
        private String name;
        private String address;
        private String contact;
        private final String username;
        private final byte[] passwordHash; // SHA-256
        private final List<Account> accounts = new ArrayList<>();

        User(String name, String address, String contact, String username, byte[] passwordHash) {
            this.name = name;
            this.address = address;
            this.contact = contact;
            this.username = username;
            this.passwordHash = passwordHash;
        }

        String getName() { return name; }
        void setName(String name) { this.name = name; }
        String getAddress() { return address; }
        void setAddress(String address) { this.address = address; }
        String getContact() { return contact; }
        void setContact(String contact) { this.contact = contact; }
        String getUsername() { return username; }
        byte[] getPasswordHash() { return passwordHash; }

        List<Account> getAccounts() { return accounts; }

        Account createAccount(String accountNumber, double initialDeposit) {
            Account acc = new Account(accountNumber, initialDeposit);
            accounts.add(acc);
            return acc;
        }

        Account findAccount(String accountNumber) {
            for (Account a : accounts) if (a.getAccountNumber().equals(accountNumber)) return a;
            return null;
        }
    }

    // ---------- Data store ----------
    static class BankData implements Serializable {
        Map<String, User> usersByUsername = new HashMap<>();       // username -> user
        Map<String, User> usersByAccountNumber = new HashMap<>(); // accountNumber -> owner
        long nextAccountSequence = 1000000000L; // for generating account numbers
    }

    // ---------- Persistence ----------
    private static final String DATA_FILE = "bank_data.ser";
    private BankData data;
    private final Scanner scanner = new Scanner(System.in);

    public BankingPrototype() {
        loadData();
    }

    @SuppressWarnings("unchecked")
    private void loadData() {
        File f = new File(DATA_FILE);
        if (!f.exists()) {
            data = new BankData();
            return;
        }
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(f))) {
            data = (BankData) ois.readObject();
            System.out.println("Loaded saved data (" + DATA_FILE + ").");
        } catch (Exception e) {
            System.out.println("Warning: could not load saved data: " + e.getMessage());
            data = new BankData();
        }
    }

    private void saveData() {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(DATA_FILE))) {
            oos.writeObject(data);
        } catch (IOException e) {
            System.out.println("Error saving data: " + e.getMessage());
        }
    }

    // ---------- Utility ----------
    private static byte[] sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(s.getBytes());
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    private String newAccountNumber() {
        data.nextAccountSequence++;
        return Long.toString(data.nextAccountSequence);
    }

    private void pressEnterToContinue() {
        System.out.println("\nPress Enter to continue...");
        scanner.nextLine();
    }

    // ---------- UI & flows ----------
    public void run() {
        System.out.println("=== Banking Information System Prototype (Console) ===");
        boolean running = true;
        while (running) {
            System.out.println("\nMain Menu:");
            System.out.println("1) Register new user");
            System.out.println("2) Login");
            System.out.println("3) Exit");
            System.out.print("Choose: ");
            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1": registerUser(); break;
                case "2": loginFlow(); break;
                case "3":
                    System.out.println("Exiting and saving data...");
                    saveData();
                    running = false;
                    break;
                default: System.out.println("Invalid choice."); break;
            }
        }
    }

    private void registerUser() {
        System.out.println("\n-- User Registration --");
        System.out.print("Full name: ");
        String name = scanner.nextLine().trim();
        System.out.print("Address: ");
        String address = scanner.nextLine().trim();
        System.out.print("Contact (phone/email): ");
        String contact = scanner.nextLine().trim();
        String username;
        while (true) {
            System.out.print("Choose a username: ");
            username = scanner.nextLine().trim();
            if (username.isEmpty()) {
                System.out.println("Username cannot be empty.");
            } else if (data.usersByUsername.containsKey(username)) {
                System.out.println("Username already taken. Choose another.");
            } else break;
        }
        String password;
        while (true) {
            System.out.print("Choose a password: ");
            password = scanner.nextLine();
            System.out.print("Confirm password: ");
            String confirm = scanner.nextLine();
            if (!password.equals(confirm)) {
                System.out.println("Passwords do not match. Try again.");
            } else if (password.length() < 4) {
                System.out.println("Password too short. Use at least 4 chars for this demo.");
            } else break;
        }

        double initialDeposit = 0.0;
        while (true) {
            System.out.print("Initial deposit amount (>=0): ");
            String amtStr = scanner.nextLine().trim();
            if (amtStr.isEmpty()) {
                initialDeposit = 0.0;
                break;
            }
            try {
                initialDeposit = Double.parseDouble(amtStr);
                if (initialDeposit < 0) {
                    System.out.println("Must be zero or positive.");
                } else break;
            } catch (NumberFormatException e) {
                System.out.println("Invalid number format.");
            }
        }

        byte[] hash = sha256(password);
        User u = new User(name, address, contact, username, hash);
        String acctNum = newAccountNumber();
        Account a = u.createAccount(acctNum, initialDeposit);
        data.usersByUsername.put(username, u);
        data.usersByAccountNumber.put(acctNum, u);

        saveData(); // persist immediately
        System.out.println("\nRegistration successful!");
        System.out.println("Your username: " + username);
        System.out.println("Assigned account number: " + acctNum);
        System.out.printf("Balance: %.2f\n", a.getBalance());
    }

    private void loginFlow() {
        System.out.println("\n-- Login --");
        System.out.print("Username: ");
        String username = scanner.nextLine().trim();
        User u = data.usersByUsername.get(username);
        if (u == null) {
            System.out.println("No such user.");
            return;
        }
        System.out.print("Password: ");
        String password = scanner.nextLine();
        if (!Arrays.equals(sha256(password), u.getPasswordHash())) {
            System.out.println("Incorrect password.");
            return;
        }
        System.out.println("Login successful. Welcome, " + u.getName() + "!");
        userMenu(u);
    }

    private void userMenu(User u) {
        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\nUser Menu:");
            System.out.println("1) View accounts");
            System.out.println("2) Create new account");
            System.out.println("3) Account management (update details)");
            System.out.println("4) Deposit");
            System.out.println("5) Withdraw");
            System.out.println("6) Transfer funds");
            System.out.println("7) View account statement");
            System.out.println("8) Logout");
            System.out.print("Choose: ");
            String c = scanner.nextLine().trim();
            switch (c) {
                case "1": viewAccounts(u); break;
                case "2": createAccountForUser(u); break;
                case "3": updateUserDetails(u); break;
                case "4": depositFlow(u); break;
                case "5": withdrawFlow(u); break;
                case "6": transferFlow(u); break;
                case "7": statementFlow(u); break;
                case "8":
                    saveData();
                    System.out.println("Logged out.");
                    loggedIn = false;
                    break;
                default: System.out.println("Invalid option."); break;
            }
        }
    }

    private void viewAccounts(User u) {
        System.out.println("\n-- Your Accounts --");
        List<Account> accounts = u.getAccounts();
        if (accounts.isEmpty()) {
            System.out.println("No accounts found.");
        } else {
            for (Account a : accounts) {
                System.out.printf("Account: %s | Balance: %.2f\n", a.getAccountNumber(), a.getBalance());
            }
        }
        pressEnterToContinue();
    }

    private void createAccountForUser(User u) {
        System.out.println("\n-- Create New Account --");
        double initialDeposit = 0.0;
        while (true) {
            System.out.print("Initial deposit amount (>=0): ");
            String s = scanner.nextLine().trim();
            if (s.isEmpty()) { initialDeposit = 0.0; break; }
            try {
                initialDeposit = Double.parseDouble(s);
                if (initialDeposit < 0) { System.out.println("Must be >= 0."); } else break;
            } catch (NumberFormatException e) { System.out.println("Invalid number."); }
        }
        String acct = newAccountNumber();
        Account a = u.createAccount(acct, initialDeposit);
        data.usersByAccountNumber.put(acct, u);
        saveData();
        System.out.println("Created account " + acct + " with balance " + String.format("%.2f", a.getBalance()));
    }

    private void updateUserDetails(User u) {
        System.out.println("\n-- Update Account Details --");
        System.out.println("Current name: " + u.getName());
        System.out.print("New name (leave blank to keep): ");
        String n = scanner.nextLine().trim();
        if (!n.isEmpty()) u.setName(n);

        System.out.println("Current address: " + u.getAddress());
        System.out.print("New address (leave blank to keep): ");
        String a = scanner.nextLine().trim();
        if (!a.isEmpty()) u.setAddress(a);

        System.out.println("Current contact: " + u.getContact());
        System.out.print("New contact (leave blank to keep): ");
        String c = scanner.nextLine().trim();
        if (!c.isEmpty()) u.setContact(c);

        saveData();
        System.out.println("Details updated.");
    }

    private Account promptForOwnAccount(User u, String prompt) {
        System.out.println(prompt);
        System.out.print("Enter your account number: ");
        String acct = scanner.nextLine().trim();
        Account a = u.findAccount(acct);
        if (a == null) System.out.println("You do not own an account with that number.");
        return a;
    }

    private void depositFlow(User u) {
        System.out.println("\n-- Deposit --");
        Account a = promptForOwnAccount(u, "");
        if (a == null) return;
        System.out.print("Amount to deposit: ");
        String s = scanner.nextLine().trim();
        try {
            double amt = Double.parseDouble(s);
            if (amt <= 0) { System.out.println("Amount must be positive."); return; }
            a.deposit(amt);
            saveData();
            System.out.printf("Deposit successful. New balance: %.2f\n", a.getBalance());
        } catch (NumberFormatException e) {
            System.out.println("Invalid amount.");
        }
    }

    private void withdrawFlow(User u) {
        System.out.println("\n-- Withdraw --");
        Account a = promptForOwnAccount(u, "");
        if (a == null) return;
        System.out.print("Amount to withdraw: ");
        String s = scanner.nextLine().trim();
        try {
            double amt = Double.parseDouble(s);
            if (amt <= 0) { System.out.println("Amount must be positive."); return; }
            synchronized (a) {
                if (a.getBalance() < amt) {
                    System.out.println("Insufficient funds.");
                    return;
                }
                a.withdraw(amt);
            }
            saveData();
            System.out.printf("Withdrawal successful. New balance: %.2f\n", a.getBalance());
        } catch (NumberFormatException e) {
            System.out.println("Invalid amount.");
        }
    }

    private void transferFlow(User u) {
        System.out.println("\n-- Fund Transfer --");
        Account from = promptForOwnAccount(u, "Sender account:");
        if (from == null) return;

        System.out.print("Recipient account number: ");
        String toAcct = scanner.nextLine().trim();
        User recipientOwner = data.usersByAccountNumber.get(toAcct);
        if (recipientOwner == null) {
            System.out.println("Recipient account not found.");
            return;
        }
        Account to = recipientOwner.findAccount(toAcct);
        if (to == null) {
            System.out.println("Error locating recipient account.");
            return;
        }

        System.out.print("Amount to transfer: ");
        String s = scanner.nextLine().trim();
        double amt;
        try {
            amt = Double.parseDouble(s);
            if (amt <= 0) { System.out.println("Amount must be positive."); return; }
        } catch (NumberFormatException e) { System.out.println("Invalid amount."); return; }

        synchronized (from) {
            if (from.getBalance() < amt) {
                System.out.println("Insufficient funds in sender account.");
                return;
            }
            // Withdraw from sender
            from.withdraw(amt);
            from.addTransaction(new Transaction(Transaction.Type.TRANSFER_OUT, amt, from.getBalance(), "To: " + toAcct));
        }
        synchronized (to) {
            to.deposit(amt);
            to.addTransaction(new Transaction(Transaction.Type.TRANSFER_IN, amt, to.getBalance(), "From: " + from.getAccountNumber()));
        }

        saveData();
        System.out.println("Transfer successful.");
        System.out.printf("Sender new balance: %.2f\n", from.getBalance());
        System.out.printf("Recipient new balance: %.2f\n", to.getBalance());
    }

    private void statementFlow(User u) {
        System.out.println("\n-- Account Statement --");
        Account a = promptForOwnAccount(u, "");
        if (a == null) return;
        List<Transaction> txs = a.getTransactions();
        System.out.println("Transactions for account " + a.getAccountNumber() + " (most recent first):");
        if (txs.isEmpty()) {
            System.out.println("No transactions.");
        } else {
            ListIterator<Transaction> it = txs.listIterator(txs.size());
            while (it.hasPrevious()) {
                System.out.println(it.previous().toString());
            }
            System.out.printf("\nCurrent balance: %.2f\n", a.getBalance());
        }
        pressEnterToContinue();
    }

    // ---------- main ----------
    public static void main(String[] args) {
        BankingPrototype app = new BankingPrototype();
        app.run();
    }
}
