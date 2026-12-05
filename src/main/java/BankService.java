import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

class BankService {
    private final Connection db;
    BankService(Connection db) throws SQLException {
        this.db = db;
        try (Statement s = db.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("CREATE TABLE IF NOT EXISTS accounts(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE NOT NULL, salt TEXT NOT NULL, password TEXT NOT NULL, balance INTEGER NOT NULL DEFAULT 0 CHECK(balance>=0))");
            s.execute("CREATE TABLE IF NOT EXISTS transactions(id INTEGER PRIMARY KEY, account INTEGER REFERENCES accounts(id), description TEXT, amount INTEGER, created TEXT DEFAULT CURRENT_TIMESTAMP)");
        }
    }
    static String money(long cents) { return BigDecimal.valueOf(cents,2).toPlainString(); }
    private static byte[] hash(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(),salt,600000,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); } finally { spec.clearPassword(); }
    }
    long create(String username,String password) throws Exception {
        if(username.isBlank() || password.length()<8) throw new IllegalArgumentException("Username required and password must have at least 8 characters.");
        byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
        try(PreparedStatement p=db.prepareStatement("INSERT INTO accounts(username,salt,password) VALUES(?,?,?)")) {
            p.setString(1,username); p.setString(2,Base64.getEncoder().encodeToString(salt)); p.setString(3,Base64.getEncoder().encodeToString(hash(password,salt))); p.executeUpdate();
        }
        try(Statement s=db.createStatement(); ResultSet r=s.executeQuery("SELECT last_insert_rowid()")) { r.next(); return r.getLong(1); }
    }
    long login(String username,String password) throws Exception {
        try(PreparedStatement p=db.prepareStatement("SELECT * FROM accounts WHERE username=?")) {
            p.setString(1,username); try(ResultSet r=p.executeQuery()) {
                if(r.next() && MessageDigest.isEqual(Base64.getDecoder().decode(r.getString("password")),hash(password,Base64.getDecoder().decode(r.getString("salt"))))) return r.getLong("id");
            }
        }
        throw new IllegalArgumentException("Invalid username or password.");
    }
    long balance(long id) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("SELECT balance FROM accounts WHERE id=?")) { p.setLong(1,id); try(ResultSet r=p.executeQuery()) { if(r.next()) return r.getLong(1); } }
        throw new IllegalArgumentException("Account not found.");
    }
    
    private void update(long id,long delta,String description) throws SQLException {

        long next=Math.addExact(balance(id),delta); if(next<0) throw new IllegalArgumentException("Insufficient funds.");
        try(PreparedStatement p=db.prepareStatement("UPDATE accounts SET balance=? WHERE id=?")) { p.setLong(1,next); p.setLong(2,id); p.executeUpdate(); }
        try(PreparedStatement p=db.prepareStatement("INSERT INTO transactions(account,description,amount) VALUES(?,?,?)")) { p.setLong(1,id); p.setString(2,description); p.setLong(3,delta); p.executeUpdate(); }
    }

    void move(long from,long to,long amount) throws SQLException {
        if(amount<=0 || from==to) throw new IllegalArgumentException("Invalid transaction.");
        db.setAutoCommit(false);
        try { if(from!=0) update(from,-amount,to==0?"Withdrawal":"Transfer to "+to); if(to!=0) update(to,amount,from==0?"Deposit":"Transfer from "+from); db.commit(); }
        catch(SQLException | RuntimeException e) { db.rollback(); throw e; } finally { db.setAutoCommit(true); }
    }
    
    void history(long id) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("SELECT created,description,amount FROM transactions WHERE account=? ORDER BY id DESC")) { p.setLong(1,id); try(ResultSet r=p.executeQuery()) { boolean found=false; while(r.next()) { found=true; System.out.println(r.getString(1)+" UTC | "+r.getString(2)+" | INR "+money(r.getLong(3))); } if(!found) System.out.println("No transactions yet."); } }
    }
}
