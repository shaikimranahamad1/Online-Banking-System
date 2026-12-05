import java.sql.*;
import java.util.*;
import java.math.BigDecimal;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class Main {
    static final Scanner input = new Scanner(System.in);
    static String ask(String prompt) { System.out.print(prompt); return input.nextLine().trim(); }
    public static void main(String[] args) throws Exception {
        try (Connection db = DriverManager.getConnection("jdbc:sqlite:bank.db")) {
            BankService bank = new BankService(db);
            while (true) {
                System.out.println("\n=== ONLINE BANKING SYSTEM ===\n1. Create account\n2. Login\n3. Exit");
                try {
                    switch (ask("Choice: ")) {
                        case "1" -> System.out.println("Account number: " + bank.create(ask("Username: "), ask("Password (8+ characters): ")));
                        case "2" -> { long id = bank.login(ask("Username: "), ask("Password: ")); dashboard(bank, id); }
                        case "3" -> { return; }
                        default -> System.out.println("Invalid choice.");
                    }
                } catch (Exception e) { System.out.println("Error: " + e.getMessage()); }
            }
        }
    }
    static long amount() { long n = new BigDecimal(ask("Amount (INR): ")).movePointRight(2).longValueExact(); if(n <= 0 || n > 100000000000L) throw new IllegalArgumentException("Enter a positive amount up to INR 1 billion."); return n; }
    static void dashboard(BankService bank, long id) {
        while (true) {
            System.out.println("\n=== ACCOUNT " + id + " ===\n1. Balance\n2. Deposit\n3. Withdraw\n4. Transfer\n5. History\n6. Logout");
            try {
                switch (ask("Choice: ")) {
                    case "1" -> System.out.println("Balance: INR " + BankService.money(bank.balance(id)));
                    case "2" -> { bank.move(0,id,amount()); System.out.println("Deposit successful."); }
                    case "3" -> { bank.move(id,0,amount()); System.out.println("Withdrawal successful."); }
                    case "4" -> { long target = Long.parseLong(ask("Recipient account number: ")); if(target <= 0 || target == id) throw new IllegalArgumentException("Invalid recipient."); bank.move(id,target,amount()); System.out.println("Transfer successful."); }
                    case "5" -> bank.history(id);
                    case "6" -> { return; }
                    default -> System.out.println("Invalid choice.");
                }
            } catch(Exception e) { System.out.println("Error: " + e.getMessage()); }
        }
    }
}
