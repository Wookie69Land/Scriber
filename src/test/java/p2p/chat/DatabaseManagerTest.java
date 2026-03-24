package p2p.chat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabaseManagerTest {

    private static final int TEST_PORT = 54321;
    private Path tempDataDirectory;

    @BeforeEach
    void setUpDataDirectory() throws Exception {
        tempDataDirectory = Files.createTempDirectory("safep2p-db-test-");
        System.setProperty("safep2p.dataDir", tempDataDirectory.toString());
    }

    @AfterEach
    void cleanDatabaseFile() throws Exception {
        System.clearProperty("safep2p.dataDir");
        if (tempDataDirectory != null && Files.exists(tempDataDirectory)) {
            Files.walk(tempDataDirectory)
                    .sorted((left, right) -> right.getNameCount() - left.getNameCount())
                    .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void saveAndLoadContactRoundTripWorks() {
        DatabaseManager databaseManager = new DatabaseManager(TEST_PORT);
        databaseManager.initializeDatabase();

        Contact contact = new Contact("Alice", "127.0.0.1", 12346, null);
        databaseManager.saveContact(contact);

        List<Contact> contacts = databaseManager.loadContacts();

        assertEquals(1, contacts.size());
        assertEquals("Alice", contacts.get(0).getName());
        assertEquals("127.0.0.1", contacts.get(0).getIpAddress());
        assertEquals(12346, contacts.get(0).getPort());
        assertFalse(contacts.get(0).isPublicKeyVerified());
    }

    @Test
    void saveAndLoadChatHistoryRoundTripWorks() {
        DatabaseManager databaseManager = new DatabaseManager(TEST_PORT);
        databaseManager.initializeDatabase();
        databaseManager.saveContact(new Contact("Bob", "127.0.0.1", 12347, null));

        databaseManager.saveChatMessage("Bob", "Me", "Hello Bob");

        List<ChatMessageEntry> history = databaseManager.loadChatHistory("Bob");

        assertEquals(1, history.size());
        assertEquals("Me", history.get(0).getSender());
        assertEquals("Hello Bob", history.get(0).getMessage());
        assertNotNull(history.get(0).getTimestamp());
    }

    @Test
    void saveAndLoadFileTransferRoundTripWorks() {
        DatabaseManager databaseManager = new DatabaseManager(TEST_PORT);
        databaseManager.initializeDatabase();
        databaseManager.saveContact(new Contact("Carol", "127.0.0.1", 12348, null));

        databaseManager.saveFileTransfer("Carol", "Sent", "demo.txt", "C:/tmp/demo.txt");

        List<FileTransferEntry> transfers = databaseManager.loadFileTransfers("Carol");

        assertEquals(1, transfers.size());
        assertEquals("Sent", transfers.get(0).getDirection());
        assertEquals("demo.txt", transfers.get(0).getFileName());
        assertEquals("C:/tmp/demo.txt", transfers.get(0).getFilePath());
        assertNotNull(transfers.get(0).getTimestamp());
    }
}