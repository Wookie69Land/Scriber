package p2p.chat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

class SecurityManagerTest {

    @Test
    void aesEncryptionRoundTripPreservesPayload() throws Exception {
        SecretKey aesKey = SecurityManager.generateAesKey();
        byte[] source = "hello encrypted world".getBytes(StandardCharsets.UTF_8);

        byte[] encrypted = SecurityManager.encryptWithAes(source, aesKey);
        byte[] decrypted = SecurityManager.decryptWithAes(encrypted, aesKey);

        assertArrayEquals(source, decrypted);
    }

    @Test
    void rsaEncryptionRoundTripPreservesPayload() throws Exception {
        KeyPair keyPair = SecurityManager.generateRsaKeyPair();
        byte[] source = "wrapped aes key".getBytes(StandardCharsets.UTF_8);

        byte[] encrypted = SecurityManager.encryptWithRsa(source, keyPair.getPublic());
        byte[] decrypted = SecurityManager.decryptWithRsa(encrypted, keyPair.getPrivate());

        assertArrayEquals(source, decrypted);
    }

    @Test
    void loadOrCreateKeyPairReusesStoredKeys() throws Exception {
        Path tempDir = Files.createTempDirectory("p2p-keys-");
        try {
            KeyPair first = SecurityManager.loadOrCreateKeyPair(tempDir.toString());
            KeyPair second = SecurityManager.loadOrCreateKeyPair(tempDir.toString());

            assertNotNull(first);
            assertNotNull(second);
            assertTrue(SecurityManager.publicKeysEqual(first.getPublic(), second.getPublic()));
            assertArrayEquals(first.getPrivate().getEncoded(), second.getPrivate().getEncoded());
        } finally {
            Files.walk(tempDir)
                    .sorted((left, right) -> right.getNameCount() - left.getNameCount())
                    .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void publicKeyFingerprintIsStableForSameKey() throws Exception {
        KeyPair keyPair = SecurityManager.generateRsaKeyPair();

        String first = SecurityManager.getPublicKeyFingerprint(keyPair.getPublic());
        String second = SecurityManager.getPublicKeyFingerprint(keyPair.getPublic());

        assertEquals(first, second);
    }
}