package p2p.chat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Handles cryptographic operations for the chat application.
 * Manages generation, saving, and loading of RSA key pairs.
 * Provides methods for AES and RSA encryption/decryption.
 */
public class SecurityManager {

    private static final String RSA_ALGORITHM = "RSA/ECB/PKCS1Padding";
    private static final String AES_ALGORITHM = "AES/CBC/PKCS5Padding";
    private static final int RSA_KEY_SIZE = 2048;
    private static final int AES_KEY_SIZE = 256;
    private static final int AES_IV_SIZE = 16; // 128 bits

    /**
     * Generates a new RSA key pair.
     * @return The generated KeyPair.
     * @throws NoSuchAlgorithmException if the RSA algorithm is not available.
     */
    public static KeyPair generateRsaKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(RSA_KEY_SIZE);
        return keyGen.generateKeyPair();
    }

    /**
     * Saves a KeyPair to the specified directory.
     * The public key will be saved to [path]/public.key
     * The private key will be saved to [path]/private.key
     * @param keyPair The KeyPair to save.
     * @param path The directory path to save the keys in.
     * @throws IOException if an I/O error occurs.
     */
    public static void saveKeyPair(KeyPair keyPair, String path) throws IOException {
        File directory = new File(path);
        if (!directory.exists()) {
            directory.mkdirs();
        }

        try (FileOutputStream fos = new FileOutputStream(path + "/private.key")) {
            fos.write(keyPair.getPrivate().getEncoded());
        }

        try (FileOutputStream fos = new FileOutputStream(path + "/public.key")) {
            fos.write(keyPair.getPublic().getEncoded());
        }
    }

    /**
     * Loads a KeyPair from the specified directory.
     * @param path The directory path from which to load the keys.
     * @return The loaded KeyPair.
     * @throws Exception if the keys cannot be loaded or reconstructed.
     */
    public static KeyPair loadKeyPair(String path) throws Exception {
        byte[] publicKeyBytes = Files.readAllBytes(Paths.get(path + "/public.key"));
        byte[] privateKeyBytes = Files.readAllBytes(Paths.get(path + "/private.key"));

        PublicKey publicKey = decodePublicKey(publicKeyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PrivateKey privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));

        return new KeyPair(publicKey, privateKey);
    }

    /**
     * Loads an existing RSA key pair or creates and stores a new one when absent.
     *
     * @param path directory that stores the local key pair files
     * @return the existing or newly generated key pair
     * @throws Exception if key loading or generation fails
     */
    public static KeyPair loadOrCreateKeyPair(String path) throws Exception {
        File publicKeyFile = new File(path, "public.key");
        File privateKeyFile = new File(path, "private.key");
        if (publicKeyFile.exists() && privateKeyFile.exists()) {
            return loadKeyPair(path);
        }

        KeyPair keyPair = generateRsaKeyPair();
        saveKeyPair(keyPair, path);
        return keyPair;
    }
    
    /**
     * Generates a new AES secret key.
     * @return The generated SecretKey.
     * @throws NoSuchAlgorithmException if the AES algorithm is not available.
     */
    public static SecretKey generateAesKey() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(AES_KEY_SIZE);
        return keyGen.generateKey();
    }

    /**
     * Reconstructs an AES key from its encoded byte form.
     *
     * @param encodedKey the raw encoded AES key bytes
     * @return the reconstructed secret key
     */
    public static SecretKey decodeAesKey(byte[] encodedKey) {
        return new SecretKeySpec(encodedKey, "AES");
    }

    /**
     * Returns the encoded representation of a public key.
     *
     * @param publicKey the public key to encode
     * @return the encoded key bytes
     */
    public static byte[] encodePublicKey(PublicKey publicKey) {
        return publicKey.getEncoded();
    }

    /**
     * Compares two public keys by their encoded content.
     *
     * @param firstKey the first key
     * @param secondKey the second key
     * @return true if both keys are present and encode to the same bytes
     */
    public static boolean publicKeysEqual(PublicKey firstKey, PublicKey secondKey) {
        if (firstKey == null || secondKey == null) {
            return false;
        }

        return java.util.Arrays.equals(firstKey.getEncoded(), secondKey.getEncoded());
    }

    /**
     * Creates a SHA-256 fingerprint for a public key in colon-separated hex form.
     *
     * @param publicKey the key to fingerprint
     * @return a human-readable fingerprint string
     * @throws Exception if the digest algorithm is unavailable
     */
    public static String getPublicKeyFingerprint(PublicKey publicKey) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(publicKey.getEncoded());
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < hash.length; index++) {
            if (index > 0) {
                builder.append(':');
            }
            builder.append(String.format("%02X", hash[index]));
        }
        return builder.toString();
    }

    /**
     * Reconstructs a public RSA key from its encoded byte form.
     *
     * @param publicKeyBytes encoded X.509 public key bytes
     * @return the reconstructed public key
     * @throws Exception if decoding fails
     */
    public static PublicKey decodePublicKey(byte[] publicKeyBytes) throws Exception {
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(new X509EncodedKeySpec(publicKeyBytes));
    }

    /**
     * Encrypts data using a public RSA key. Typically used to encrypt an AES key.
     * @param data The data to encrypt.
     * @param publicKey The public key to use for encryption.
     * @return The encrypted data.
     * @throws Exception for any cryptographic errors.
     */
    public static byte[] encryptWithRsa(byte[] data, PublicKey publicKey) throws Exception {
        Cipher cipher = Cipher.getInstance(RSA_ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        return cipher.doFinal(data);
    }

    /**
     * Decrypts data using a private RSA key.
     * @param data The data to decrypt.
     * @param privateKey The private key to use for decryption.
     * @return The decrypted data.
     * @throws Exception for any cryptographic errors.
     */
    public static byte[] decryptWithRsa(byte[] data, PrivateKey privateKey) throws Exception {
        Cipher cipher = Cipher.getInstance(RSA_ALGORITHM);
        cipher.init(Cipher.DECRYPT_MODE, privateKey);
        return cipher.doFinal(data);
    }

    /**
     * Encrypts data using an AES key. This method includes a random IV.
     * The returned byte array is a concatenation of IV and encrypted data.
     * @param data The data to encrypt.
     * @param aesKey The secret AES key to use.
     * @return A byte array containing [IV | encrypted data].
     * @throws Exception for any cryptographic errors.
     */
    public static byte[] encryptWithAes(byte[] data, SecretKey aesKey) throws Exception {
        Cipher cipher = Cipher.getInstance(AES_ALGORITHM);
        byte[] iv = new byte[AES_IV_SIZE];
        new SecureRandom().nextBytes(iv); // Generate random IV
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        cipher.init(Cipher.ENCRYPT_MODE, aesKey, ivSpec);
        byte[] encryptedData = cipher.doFinal(data);

        // Prepend IV to the encrypted data
        byte[] combined = new byte[iv.length + encryptedData.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(encryptedData, 0, combined, iv.length, encryptedData.length);

        return combined;
    }

    /**
     * Decrypts data using an AES key. Assumes the byte array contains the IV.
     * @param dataWithIv The byte array containing [IV | encrypted data].
     * @param aesKey The secret AES key to use.
     * @return The decrypted data.
     * @throws Exception for any cryptographic errors.
     */
    public static byte[] decryptWithAes(byte[] dataWithIv, SecretKey aesKey) throws Exception {
        if (dataWithIv.length <= AES_IV_SIZE) {
            throw new IllegalArgumentException("Invalid data length: does not contain IV and data.");
        }
        
        Cipher cipher = Cipher.getInstance(AES_ALGORITHM);
        
        // Extract IV from the beginning of the data
        byte[] iv = new byte[AES_IV_SIZE];
        System.arraycopy(dataWithIv, 0, iv, 0, iv.length);
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        // Extract the actual encrypted data
        int encryptedDataLength = dataWithIv.length - AES_IV_SIZE;
        byte[] encryptedData = new byte[encryptedDataLength];
        System.arraycopy(dataWithIv, AES_IV_SIZE, encryptedData, 0, encryptedDataLength);

        cipher.init(Cipher.DECRYPT_MODE, aesKey, ivSpec);
        return cipher.doFinal(encryptedData);
    }
}
