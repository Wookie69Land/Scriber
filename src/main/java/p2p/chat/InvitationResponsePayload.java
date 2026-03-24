package p2p.chat;

import java.io.Serializable;

public class InvitationResponsePayload implements Serializable {

    private static final long serialVersionUID = -1701167301825470234L;

    private final boolean accepted;
    private final String responderName;
    private final int responderPort;

    public InvitationResponsePayload(boolean accepted, String responderName, int responderPort) {
        this.accepted = accepted;
        this.responderName = responderName;
        this.responderPort = responderPort;
    }

    public boolean isAccepted() {
        return accepted;
    }

    public String getResponderName() {
        return responderName;
    }

    public int getResponderPort() {
        return responderPort;
    }
}