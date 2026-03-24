package p2p.chat;

import java.io.Serializable;

public class InvitationPayload implements Serializable {

    private static final long serialVersionUID = 6509442642504535268L;

    private final int senderPort;

    public InvitationPayload(int senderPort) {
        this.senderPort = senderPort;
    }

    public int getSenderPort() {
        return senderPort;
    }
}