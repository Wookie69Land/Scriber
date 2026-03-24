package p2p.chat;

/**
 * Immutable local peer endpoint configuration persisted for the installed app.
 */
public class LocalPeerProfile {

    private final String advertisedAddress;
    private final int port;

    public LocalPeerProfile(String advertisedAddress, int port) {
        this.advertisedAddress = advertisedAddress;
        this.port = port;
    }

    public String getAdvertisedAddress() {
        return advertisedAddress;
    }

    public int getPort() {
        return port;
    }

    public String getEndpoint() {
        return advertisedAddress + ":" + port;
    }
}