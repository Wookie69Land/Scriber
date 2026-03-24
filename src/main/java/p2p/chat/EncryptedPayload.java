package p2p.chat;

import java.io.Serializable;

public class EncryptedPayload implements Serializable {

    private static final long serialVersionUID = 6650489187196381317L;

    private final byte[] senderPublicKey;
    private final byte[] encryptedAesKey;
    private final byte[] encryptedData;
    private final String fileName;
    private final int senderPort;

    public EncryptedPayload(byte[] senderPublicKey, byte[] encryptedAesKey, byte[] encryptedData, String fileName, int senderPort) {
        this.senderPublicKey = senderPublicKey;
        this.encryptedAesKey = encryptedAesKey;
        this.encryptedData = encryptedData;
        this.fileName = fileName;
        this.senderPort = senderPort;
    }

    public byte[] getSenderPublicKey() {
        return senderPublicKey;
    }

    public byte[] getEncryptedAesKey() {
        return encryptedAesKey;
    }

    public byte[] getEncryptedData() {
        return encryptedData;
    }

    public String getFileName() {
        return fileName;
    }

    public int getSenderPort() {
        return senderPort;
    }
}