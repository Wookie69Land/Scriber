package p2p.chat;

import java.security.PublicKey;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

public class Contact {
    private String name;
    private String ipAddress;
    private int port;
    private PublicKey publicKey;
    private boolean publicKeyVerified;
    private boolean keyMismatch;
    private final ObjectProperty<Status> status = new SimpleObjectProperty<>();

    public enum Status {
        ONLINE,
        OFFLINE,
        AWAY
    }

    public Contact(String name, String ipAddress, int port, PublicKey publicKey) {
        this.name = name;
        this.ipAddress = ipAddress;
        this.port = port;
        this.publicKey = publicKey;
        this.status.set(Status.OFFLINE); // Default status
    }

    // --- Name ---
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    // --- IP Address ---
    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    // --- Port ---
    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    // --- Public Key ---
    public PublicKey getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(PublicKey publicKey) {
        this.publicKey = publicKey;
    }

    public boolean isPublicKeyVerified() {
        return publicKeyVerified;
    }

    public void setPublicKeyVerified(boolean publicKeyVerified) {
        this.publicKeyVerified = publicKeyVerified;
    }

    public boolean isKeyMismatch() {
        return keyMismatch;
    }

    public void setKeyMismatch(boolean keyMismatch) {
        this.keyMismatch = keyMismatch;
    }

    // --- Status (as JavaFX Property) ---
    public Status getStatus() {
        return status.get();
    }

    public void setStatus(Status status) {
        this.status.set(status);
    }

    public ObjectProperty<Status> statusProperty() {
        return status;
    }

    // --- Overridden methods ---
    @Override
    public String toString() {
        return name;
    }
}
