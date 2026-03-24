package p2p.chat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Handles SQLite persistence for contacts, chat history, and file transfer history.
 *
 * <p>Each running peer instance uses a separate database file keyed by its
 * listening port, which keeps localhost test instances isolated from one another.</p>
 */
public class DatabaseManager {

    private final String dbUrl;
    private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Constructs a DatabaseManager for a specific peer instance.
     * The database URL is created based on the peer's port number.
     * @param port The port the peer's server is running on.
     */
    public DatabaseManager(int port) {
        this.dbUrl = "jdbc:sqlite:" + AppPaths.getDatabasePath(port).toAbsolutePath();
    }

    /**
     * Initializes the database. Creates tables if they do not exist.
     */
    public void initializeDatabase() {
        String createContactsTable = """
            CREATE TABLE IF NOT EXISTS contacts (
             id integer PRIMARY KEY,
             name text NOT NULL UNIQUE,
             ip_address text NOT NULL,
             port integer NOT NULL
            );""";

        String createHistoryTable = """
            CREATE TABLE IF NOT EXISTS chat_history (
             id integer PRIMARY KEY,
             contact_name text NOT NULL,
             timestamp text NOT NULL,
             sender text NOT NULL,
             message text NOT NULL,
             FOREIGN KEY (contact_name) REFERENCES contacts (name) ON DELETE CASCADE
            );""";

        String createFileTransfersTable = """
            CREATE TABLE IF NOT EXISTS file_transfers (
             id integer PRIMARY KEY,
             contact_name text NOT NULL,
             timestamp text NOT NULL,
             direction text NOT NULL,
             file_name text NOT NULL,
             file_path text NOT NULL,
             FOREIGN KEY (contact_name) REFERENCES contacts (name) ON DELETE CASCADE
            );""";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            stmt.execute(createContactsTable);
            stmt.execute(createHistoryTable);
            stmt.execute(createFileTransfersTable);
            ensureContactsSecurityColumns(conn);
        } catch (SQLException e) {
            System.err.println("Database initialization failed: " + e.getMessage());
        }
    }

    private void ensureContactsSecurityColumns(Connection conn) throws SQLException {
        boolean hasPublicKeyColumn = false;
        boolean hasKeyVerifiedColumn = false;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(contacts)")) {
            while (rs.next()) {
                String columnName = rs.getString("name");
                if ("public_key".equalsIgnoreCase(columnName)) {
                    hasPublicKeyColumn = true;
                }
                if ("key_verified".equalsIgnoreCase(columnName)) {
                    hasKeyVerifiedColumn = true;
                }
            }
        }

        if (!hasPublicKeyColumn) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE contacts ADD COLUMN public_key text");
            }
        }

        if (!hasKeyVerifiedColumn) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE contacts ADD COLUMN key_verified integer NOT NULL DEFAULT 0");
            }
        }
    }

    /**
     * Loads all contacts from the database.
     * @return An ObservableList of contacts.
     */
    public ObservableList<Contact> loadContacts() {
        ObservableList<Contact> contacts = FXCollections.observableArrayList();
        String sql = "SELECT name, ip_address, port, public_key, key_verified FROM contacts";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt  = conn.createStatement();
             ResultSet rs    = stmt.executeQuery(sql)){

            while (rs.next()) {
                String name = rs.getString("name");
                String ipAddress = rs.getString("ip_address");
                int port = rs.getInt("port");
                String encodedPublicKey = rs.getString("public_key");
                boolean keyVerified = rs.getInt("key_verified") == 1;
                Contact contact = new Contact(name, ipAddress, port, null);
                if (encodedPublicKey != null && !encodedPublicKey.isBlank()) {
                    try {
                        contact.setPublicKey(SecurityManager.decodePublicKey(Base64.getDecoder().decode(encodedPublicKey)));
                    } catch (Exception e) {
                        System.err.println("Failed to decode public key for contact " + name + ": " + e.getMessage());
                    }
                }
                contact.setPublicKeyVerified(keyVerified);
                contacts.add(contact);
            }
        } catch (SQLException e) {
            System.err.println("Failed to load contacts: " + e.getMessage());
        }
        return contacts;
    }

    /**
     * Saves a new contact to the database.
     * @param contact The contact to save.
     */
    public void saveContact(Contact contact) {
        String sql = "INSERT INTO contacts(name, ip_address, port, public_key, key_verified) VALUES(?,?,?,?,?)";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, contact.getName());
            pstmt.setString(2, contact.getIpAddress());
            pstmt.setInt(3, contact.getPort());
            pstmt.setString(4, encodePublicKey(contact));
            pstmt.setInt(5, contact.isPublicKeyVerified() ? 1 : 0);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to save contact: " + e.getMessage());
        }
    }

    /**
     * Persists the current public-key and trust state for an existing contact.
     *
     * @param contact the contact whose security state should be updated
     */
    public void updateContactSecurity(Contact contact) {
        String sql = "UPDATE contacts SET public_key = ?, key_verified = ? WHERE name = ?";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, encodePublicKey(contact));
            pstmt.setInt(2, contact.isPublicKeyVerified() ? 1 : 0);
            pstmt.setString(3, contact.getName());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to update contact security state: " + e.getMessage());
        }
    }

    /**
     * Encodes a contact's public key for database storage.
     *
     * @param contact the contact whose public key should be encoded
     * @return a Base64 representation of the key, or {@code null} when absent
     */
    private String encodePublicKey(Contact contact) {
        if (contact.getPublicKey() == null) {
            return null;
        }

        return Base64.getEncoder().encodeToString(SecurityManager.encodePublicKey(contact.getPublicKey()));
    }

    /**
     * Deletes a contact and their chat history from the database.
     * @param contact The contact to delete.
     */
    public void deleteContact(Contact contact) {
        String sql = "DELETE FROM contacts WHERE name = ?";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            // By enabling foreign keys and setting ON DELETE CASCADE,
            // deleting a contact will automatically delete their chat history.
            pstmt.execute("PRAGMA foreign_keys = ON;");
            pstmt.setString(1, contact.getName());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to delete contact: " + e.getMessage());
        }
    }

    /**
     * Saves a single chat message to the database.
     * @param contactName The name of the contact with whom the message is exchanged.
     * @param sender      "Me" or the peer's name.
     * @param message     The content of the message.
     */
    public void saveChatMessage(String contactName, String sender, String message) {
        String sql = "INSERT INTO chat_history(contact_name, timestamp, sender, message) VALUES(?,?,?,?)";
        String timestamp = LocalDateTime.now().format(dtf);

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, contactName);
            pstmt.setString(2, timestamp);
            pstmt.setString(3, sender);
            pstmt.setString(4, message);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to save chat message: " + e.getMessage());
        }
    }

    /**
     * Loads the chat history for a specific contact.
     * @param contactName The name of the contact.
     * @return A List of formatted chat messages.
     */
    public List<ChatMessageEntry> loadChatHistory(String contactName) {
        List<ChatMessageEntry> history = new ArrayList<>();
        String sql = "SELECT timestamp, sender, message FROM chat_history WHERE contact_name = ? ORDER BY timestamp ASC";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt  = conn.prepareStatement(sql)){
            
            pstmt.setString(1, contactName);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String timestamp = rs.getString("timestamp");
                String sender = rs.getString("sender");
                String message = rs.getString("message");
                history.add(new ChatMessageEntry(timestamp, sender, message));
            }
        } catch (SQLException e) {
            System.err.println("Failed to load chat history: " + e.getMessage());
        }
        return history;
    }

    /**
     * Saves a file transfer record associated with a contact.
     *
     * @param contactName the contact name
     * @param direction whether the transfer was sent or received
     * @param fileName the visible file name
     * @param filePath the local path where the file can be found
     */
    public void saveFileTransfer(String contactName, String direction, String fileName, String filePath) {
        String sql = "INSERT INTO file_transfers(contact_name, timestamp, direction, file_name, file_path) VALUES(?,?,?,?,?)";
        String timestamp = LocalDateTime.now().format(dtf);

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, contactName);
            pstmt.setString(2, timestamp);
            pstmt.setString(3, direction);
            pstmt.setString(4, fileName);
            pstmt.setString(5, filePath);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to save file transfer: " + e.getMessage());
        }
    }

    /**
     * Loads the persisted file transfer history for a contact.
     *
     * @param contactName the contact name
     * @return file transfer entries ordered by timestamp ascending
     */
    public List<FileTransferEntry> loadFileTransfers(String contactName) {
        List<FileTransferEntry> transfers = new ArrayList<>();
        String sql = "SELECT timestamp, direction, file_name, file_path FROM file_transfers WHERE contact_name = ? ORDER BY timestamp ASC";

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, contactName);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String timestamp = rs.getString("timestamp");
                String direction = rs.getString("direction");
                String fileName = rs.getString("file_name");
                String filePath = rs.getString("file_path");
                transfers.add(new FileTransferEntry(timestamp, direction, fileName, filePath));
            }
        } catch (SQLException e) {
            System.err.println("Failed to load file transfers: " + e.getMessage());
        }
        return transfers;
    }
}
